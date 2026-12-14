/*
 * This file is part of ***  M y C o R e  ***
 * See http://www.mycore.de/ for details.
 *
 * MyCoRe is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * MyCoRe is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with MyCoRe.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.mycore.externalstore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Before;
import org.junit.Test;
import org.mycore.access.MCRAccessManager;
import org.mycore.common.MCRSessionMgr;
import org.mycore.common.MCRStoreTestCase;
import org.mycore.common.MCRUserInformation;
import org.mycore.common.config.MCRConfiguration2;
import org.mycore.common.events.MCREvent;
import org.mycore.common.events.MCREventManager;
import org.mycore.datamodel.metadata.MCRMetaClassification;
import org.mycore.datamodel.metadata.MCRMetaLangText;
import org.mycore.datamodel.metadata.MCRMetaLinkID;
import org.mycore.datamodel.metadata.MCRMetadataManager;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.datamodel.niofs.MCRPath;
import org.mycore.externalstore.exception.MCRExternalStoreNotExistsException;
import org.mycore.externalstore.exception.MCRExternalStoreUnavailableException;
import org.mycore.externalstore.index.MCRExternalStoreInfoIndex;
import org.mycore.externalstore.index.MCRExternalStoreInfoIndexManager;
import org.mycore.externalstore.model.MCRExternalStoreArchiveInfo;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo.FileFlag;
import org.mycore.externalstore.model.MCRExternalStoreIndexStatus;
import org.mycore.externalstore.rest.MCRExternalStoreTestProvider;
import org.mycore.services.queuedjob.MCRJob;
import org.mycore.services.queuedjob.MCRJobQueue;
import org.mycore.services.queuedjob.MCRJobQueueManager;
import org.mycore.services.queuedjob.MCRJobQueueTestAccess;

public class MCRExternalStoreServiceTest extends MCRStoreTestCase {

    private static final Map<String, String> SETTINGS = Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket");

    private MCRObjectID objectId;

    private MCRObjectID derivateId;

    @Override
    protected Map<String, String> getTestProperties() {
        final Map<String, String> testProperties = super.getTestProperties();
        MCRExternalStoreTestUtils.addTestProperties(testProperties);
        return testProperties;
    }

    @Override
    @Before
    public void setUp() throws Exception {
        super.setUp();
        MCRExternalStoreTestProvider.clearFiles();
        MCRExternalStoreTestProvider.putFile("file.txt",
            new MCRExternalStoreFileInfo.Builder("file.txt").size(10L).checksum("checksum").build());
        MCRExternalStoreTestUtils.createStoreTypeCategory();
        objectId = MCRExternalStoreTestUtils.createObject();
        derivateId = MCRExternalStoreTestUtils.createStore(objectId, null);
    }

    @Test
    public void testCreateStore() {
        assertTrue(MCRExternalStoreService.isStore(derivateId));
        assertEquals(List.of(MCRExternalStoreService.CLASSIFICATION_CATEGORY_ID), getDerivateTypes(derivateId));
        assertEquals(objectId, MCRMetadataManager.retrieveMCRDerivate(derivateId).getOwnerID());
        assertEquals(List.of(derivateId), getDerivateIds());
        final MCRExternalStore store = MCRExternalStoreService.getInstance().getStore(derivateId);
        assertEquals(MCRExternalStoreTestUtils.STORE_TYPE, store.getStoreType());
        assertEquals(MCRExternalStoreTestUtils.STORE_TYPE, store.getStoreSettings().get(MCRExternalStore.TYPE));
        assertTrue(MCRMetadataManager.retrieveMCRDerivate(derivateId).getDerivate().getTitles().isEmpty());
    }

    @Test
    public void testCreateStore_title() {
        final MCRObjectID storeId = MCRExternalStoreService.createStore(objectId,
            MCRExternalStoreTestUtils.STORE_TYPE, SETTINGS, null, "Bucket");
        assertEquals(List.of("Bucket"), MCRMetadataManager.retrieveMCRDerivate(storeId).getDerivate().getTitles()
            .stream().map(MCRMetaLangText::getText).toList());
    }

    @Test
    public void testCreateStore_unavailable() {
        final Map<String, String> settings = Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket",
            MCRExternalStoreTestProvider.UNAVAILABLE, "true");
        assertThrows(MCRExternalStoreUnavailableException.class, () -> MCRExternalStoreService
            .createStore(objectId, MCRExternalStoreTestUtils.STORE_TYPE, settings, null, null));
        assertEquals(List.of(derivateId), getDerivateIds());
    }

    @Test
    public void testCreateStore_typeInSettings() {
        final Map<String, String> settings = Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket",
            MCRExternalStore.TYPE, "other");
        assertThrows(IllegalArgumentException.class, () -> MCRExternalStoreService
            .createStore(objectId, MCRExternalStoreTestUtils.STORE_TYPE, settings, null, null));
        assertEquals(List.of(derivateId), getDerivateIds());
    }

    @Test
    public void testCreateStore_unavailableDownloadProxy() {
        assertThrows(IllegalArgumentException.class, () -> MCRExternalStoreService
            .createStore(objectId, MCRExternalStoreTestUtils.STORE_TYPE, SETTINGS, "unknown", null));
        assertEquals(List.of(derivateId), getDerivateIds());
    }

    @Test
    public void testCreateStore_emptyDownloadProxy() {
        assertThrows(IllegalArgumentException.class, () -> MCRExternalStoreService.createStore(objectId,
            MCRExternalStoreTestUtils.STORE_TYPE, SETTINGS, MCRExternalStoreTestUtils.EMPTY_DOWNLOAD_PROXY, null));
        assertEquals(List.of(derivateId), getDerivateIds());
    }

    @Test
    public void testCreateStore_jobNotAdded() {
        final MCRJobQueue queue = MCRJobQueueManager.getInstance()
            .getJobQueue(MCRExternalStoreCreateInfoJobAction.class);
        final boolean running = queue.isRunning();
        MCRJobQueueTestAccess.setRunning(queue, false);
        try {
            assertThrows(IllegalStateException.class, () -> MCRExternalStoreService
                .createStore(objectId, MCRExternalStoreTestUtils.STORE_TYPE, SETTINGS, null, null));
        } finally {
            MCRJobQueueTestAccess.setRunning(queue, running);
        }
        assertEquals(List.of(derivateId), getDerivateIds());
    }

    @Test
    public void testCreateStore_settingsNotSaved() {
        final String property = "MCR.ExternalStore.Service.StoreProviderSettings.Cipher";
        final String cipher = MCRConfiguration2.getStringOrThrow(property);
        MCRConfiguration2.set(property, "unknown");
        try {
            assertThrows(RuntimeException.class, () -> MCRExternalStoreService
                .createStore(objectId, MCRExternalStoreTestUtils.STORE_TYPE, SETTINGS, null, null));
        } finally {
            MCRConfiguration2.set(property, cipher);
        }
        assertEquals(List.of(derivateId), getDerivateIds());
    }

    @Test
    public void testCreateStore_settingsNotSavedWithoutDeletePermission() {
        final String property = "MCR.ExternalStore.Service.StoreProviderSettings.Cipher";
        final String cipher = MCRConfiguration2.getStringOrThrow(property);
        final MCRUserInformation userInformation = MCRSessionMgr.getCurrentSession().getUserInformation();
        MCRConfiguration2.set(property, "unknown");
        MCRExternalStoreTestAccess.deny(MCRAccessManager.PERMISSION_DELETE);
        try {
            assertThrows(RuntimeException.class, () -> MCRExternalStoreService
                .createStore(objectId, MCRExternalStoreTestUtils.STORE_TYPE, SETTINGS, null, null));
        } finally {
            MCRExternalStoreTestAccess.reset();
            MCRConfiguration2.set(property, cipher);
        }
        assertEquals(List.of(derivateId), getDerivateIds());
        assertEquals(userInformation, MCRSessionMgr.getCurrentSession().getUserInformation());
    }

    @Test
    public void testIsStore_derivateTypeWithoutSettings() throws Exception {
        final MCRObjectID otherId = MCRExternalStoreTestUtils.createDerivate(objectId,
            MCRExternalStoreService.CLASSIFICATION_CATEGORY_ID);
        assertFalse(MCRExternalStoreService.isStore(otherId));
        assertThrows(MCRExternalStoreNotExistsException.class,
            () -> MCRExternalStoreService.getInstance().getStore(otherId));
    }

    @Test
    public void testGetStore_legacy() throws Exception {
        final MCRObjectID legacyId = MCRExternalStoreTestUtils.createLegacyStore(objectId, SETTINGS);
        assertTrue(MCRExternalStoreService.isStore(legacyId));
        assertEquals(MCRExternalStoreTestUtils.STORE_TYPE,
            MCRExternalStoreService.getInstance().getStore(legacyId).getStoreType());
    }

    @Test
    public void testGetStore_legacyWithOtherDerivateType() throws Exception {
        final MCRObjectID legacyId = MCRExternalStoreTestUtils.createDerivate(objectId,
            MCRExternalStoreService.LEGACY_CLASSIFICATION_CATEGORY_ID_PREFIX + MCRExternalStoreTestUtils.STORE_TYPE,
            MCRExternalStoreTestUtils.CONTENT_CATEGORY_ID);
        MCRExternalStoreService.saveStoreProviderSettings(legacyId, SETTINGS);
        assertEquals(MCRExternalStoreTestUtils.STORE_TYPE,
            MCRExternalStoreService.getInstance().getStore(legacyId).getStoreType());
    }

    @Test
    public void testUpdateStoreSettings_legacyGetsType() throws Exception {
        final MCRObjectID legacyId = MCRExternalStoreTestUtils.createLegacyStore(objectId, SETTINGS);
        MCRExternalStoreService.updateStoreSettings(legacyId, Map.of(MCRExternalStoreTestProvider.BUCKET, "other"));
        assertEquals(MCRExternalStoreTestUtils.STORE_TYPE, MCRExternalStoreService.getInstance().getStore(legacyId)
            .getStoreSettings().get(MCRExternalStore.TYPE));
    }

    @Test
    public void testCreateStoreInfo() throws Exception {
        MCRExternalStoreService.createStoreInfo(derivateId);
        assertTrue(Files.exists(getPath(MCRExternalStoreService.FILE_INFOS_FILENAME)));
        assertFalse(Files.exists(getPath(MCRExternalStoreService.ARCHIVE_INFOS_FILENAME)));
        assertEquals(MCRExternalStoreIndexStatus.PENDING, MCRExternalStoreService.getArchiveIndexStatus(derivateId));
        MCRExternalStoreService.resolveArchives(derivateId);
        assertTrue(Files.exists(getPath(MCRExternalStoreService.ARCHIVE_INFOS_FILENAME)));
    }

    @Test
    public void testSaveArchiveInfos_replacesIndexedEntries() throws Exception {
        final MCRExternalStoreEventHandler eventHandler = new MCRExternalStoreEventHandler();
        MCREventManager.getInstance().addEventHandler(MCREvent.ObjectType.PATH, eventHandler);
        try {
            MCRExternalStoreService.createStoreInfo(derivateId);
            MCRExternalStoreService.saveArchiveInfos(derivateId,
                List.of(new MCRExternalStoreArchiveInfo("file.txt", List.of(entry("a.txt")))));
            assertEquals(Set.of(FileFlag.ARCHIVE), getIndex().findFileInfo(derivateId, "file.txt").get().flags());
            assertEquals(List.of("a.txt"), listEntries());
            MCRExternalStoreService.saveArchiveInfos(derivateId,
                List.of(new MCRExternalStoreArchiveInfo("file.txt", List.of(entry("b.txt")))));
            assertEquals(List.of("b.txt"), listEntries());
        } finally {
            MCREventManager.getInstance().removeEventHandler(MCREvent.ObjectType.PATH, eventHandler);
        }
    }

    @Test
    public void testResolveArchivesJob_olderJobPending() throws Exception {
        MCRExternalStoreService.createStoreInfo(derivateId);
        MCRExternalStoreService.enqueueResolveArchivesJob(derivateId);
        final List<MCRJob> jobs = MCRJobQueueManager.getInstance().getJobDAO().getJobs(
            MCRExternalStoreResolveArchivesJobAction.class,
            MCRExternalStoreResolveArchivesJobAction.getParameters(derivateId), null, null, null);
        assertEquals(2, jobs.size());
        new MCRExternalStoreResolveArchivesJobAction(jobs.get(1)).execute();
        assertFalse(Files.exists(getPath(MCRExternalStoreService.ARCHIVE_INFOS_FILENAME)));
        new MCRExternalStoreResolveArchivesJobAction(jobs.get(0)).execute();
        assertTrue(Files.exists(getPath(MCRExternalStoreService.ARCHIVE_INFOS_FILENAME)));
    }

    @Test
    public void testResolveArchivesJob_deletedStore() throws Exception {
        MCRMetadataManager.deleteMCRDerivate(derivateId);
        new MCRExternalStoreResolveArchivesJobAction(MCRExternalStoreResolveArchivesJobAction.createJob(derivateId))
            .execute();
        assertFalse(MCRMetadataManager.exists(derivateId));
    }

    @Test
    public void testCreateInfoJob_deletedStore() throws Exception {
        MCRMetadataManager.deleteMCRDerivate(derivateId);
        new MCRExternalStoreCreateInfoJobAction(MCRExternalStoreCreateInfoJobAction.createJob(derivateId)).execute();
        assertFalse(MCRMetadataManager.exists(derivateId));
    }

    private static MCRExternalStoreInfoIndex getIndex() {
        return MCRExternalStoreInfoIndexManager.getInfoIndex();
    }

    private List<String> listEntries() {
        return getIndex().listFileInfos(derivateId, "file.txt").stream().map(MCRExternalStoreFileInfo::name).toList();
    }

    private static MCRExternalStoreFileInfo entry(String name) {
        return new MCRExternalStoreFileInfo.Builder(name, "file.txt").size(1L)
            .flags(EnumSet.of(FileFlag.ARCHIVE_ENTRY)).build();
    }

    private MCRPath getPath(String fileName) {
        return MCRPath.getPath(derivateId.toString(), fileName);
    }

    private List<MCRObjectID> getDerivateIds() {
        return MCRMetadataManager.retrieveMCRObject(objectId).getStructure().getDerivates().stream()
            .map(MCRMetaLinkID::getXLinkHrefID).toList();
    }

    private static List<String> getDerivateTypes(MCRObjectID id) {
        return MCRMetadataManager.retrieveMCRDerivate(id).getDerivate().getClassifications().stream()
            .filter(c -> MCRExternalStoreService.CLASSIFICATION_ID.equals(c.getClassId()))
            .map(MCRMetaClassification::getCategId).toList();
    }

}
