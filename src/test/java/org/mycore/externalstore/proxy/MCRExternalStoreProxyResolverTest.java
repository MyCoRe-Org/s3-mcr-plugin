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
package org.mycore.externalstore.proxy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Date;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Before;
import org.junit.Test;
import org.mycore.common.MCRStoreTestCase;
import org.mycore.datamodel.metadata.MCRMetadataManager;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.externalstore.MCRExternalStoreDownloadProxies;
import org.mycore.externalstore.MCRExternalStoreTestUtils;
import org.mycore.externalstore.index.MCRExternalStoreInfoIndexManager;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo.FileFlag;
import org.mycore.externalstore.rest.MCRExternalStoreTestProvider;

public class MCRExternalStoreProxyResolverTest extends MCRStoreTestCase {

    private static final Set<String> SIGNATURE = Set.of("signature");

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
        MCRExternalStoreTestUtils.createStoreTypeCategory();
        objectId = MCRExternalStoreTestUtils.createObject();
        derivateId = createStore(MCRExternalStoreDownloadProxies.INTERNAL);
    }

    @Test
    public void testResolveDownloadUrl() {
        assertEquals(MCRExternalStoreTestProvider.DOWNLOAD_URL + "dir/file.txt"
            + MCRExternalStoreTestProvider.DOWNLOAD_URL_QUERY,
            MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", SIGNATURE).orElseThrow()
                .toString());
    }

    @Test
    public void testResolveDownloadUrl_archive() {
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "data.zip", SIGNATURE).isPresent());
    }

    @Test
    public void testResolveDownloadUrl_withoutSignature() {
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", Set.of()).isEmpty());
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", Set.of("other"))
            .isEmpty());
    }

    @Test
    public void testResolveDownloadUrl_notDownloadable() {
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "missing.txt", SIGNATURE).isEmpty());
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir", SIGNATURE).isEmpty());
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "data.zip/entry.txt", SIGNATURE)
            .isEmpty());
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "large.bin", SIGNATURE).isEmpty());
    }

    @Test
    public void testResolveDownloadUrl_otherDownloadProxy() throws Exception {
        final MCRObjectID storeId = createStore(MCRExternalStoreTestUtils.DOWNLOAD_PROXY);
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(storeId, "dir/file.txt", SIGNATURE).isEmpty());
        final MCRObjectID storeWithoutProxyId = createStore(null);
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(storeWithoutProxyId, "dir/file.txt", SIGNATURE)
            .isEmpty());
    }

    @Test
    public void testResolveDownloadUrl_deletedStore() throws Exception {
        MCRMetadataManager.deleteMCRDerivate(derivateId);
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", SIGNATURE).isEmpty());
    }

    private MCRObjectID createStore(String downloadProxy) throws Exception {
        final MCRObjectID storeId = MCRExternalStoreTestUtils.createStore(objectId, downloadProxy);
        addFiles(storeId);
        return storeId;
    }

    private static void addFiles(MCRObjectID storeId) {
        final MCRExternalStoreFileInfo directory = new MCRExternalStoreFileInfo.Builder("dir", "").directory(true)
            .lastModified(new Date()).build();
        final MCRExternalStoreFileInfo file = new MCRExternalStoreFileInfo.Builder("file.txt", "dir").size(10L)
            .checksum("checksum").lastModified(new Date()).build();
        final MCRExternalStoreFileInfo archive = new MCRExternalStoreFileInfo.Builder("data.zip", "").size(10L)
            .checksum("checksum").lastModified(new Date()).flags(EnumSet.of(FileFlag.ARCHIVE)).build();
        final MCRExternalStoreFileInfo entry = new MCRExternalStoreFileInfo.Builder("entry.txt", "data.zip")
            .size(10L).lastModified(new Date()).flags(EnumSet.of(FileFlag.ARCHIVE_ENTRY)).build();
        final MCRExternalStoreFileInfo large = new MCRExternalStoreFileInfo.Builder("large.bin", "").size(2000000L)
            .checksum("checksum").lastModified(new Date()).build();
        MCRExternalStoreInfoIndexManager.getInfoIndex().addFileInfos(storeId,
            List.of(directory, file, archive, entry, large));
    }

}
