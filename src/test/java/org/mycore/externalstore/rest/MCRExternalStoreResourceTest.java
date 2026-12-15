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
package org.mycore.externalstore.rest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.nio.file.Files;
import java.util.Date;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.junit.Before;
import org.junit.Test;
import org.mycore.common.MCRStoreTestCase;
import org.mycore.common.config.MCRConfiguration2;
import org.mycore.datamodel.metadata.MCRMetaLinkID;
import org.mycore.datamodel.metadata.MCRMetadataManager;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.datamodel.niofs.MCRPath;
import org.mycore.externalstore.MCRExternalStore;
import org.mycore.externalstore.MCRExternalStoreCreateInfoJobAction;
import org.mycore.externalstore.MCRExternalStoreDownloadProxies;
import org.mycore.externalstore.MCRExternalStoreService;
import org.mycore.externalstore.MCRExternalStoreTestAccess;
import org.mycore.externalstore.MCRExternalStoreTestUtils;
import org.mycore.externalstore.index.MCRExternalStoreInfoIndexManager;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo.FileFlag;
import org.mycore.externalstore.model.MCRExternalStoreIndexStatus;
import org.mycore.externalstore.proxy.MCRExternalStoreDownloadToken;
import org.mycore.externalstore.rest.dto.MCRCreateStoreDto;
import org.mycore.externalstore.rest.dto.MCRDownloadProxyDto;
import org.mycore.externalstore.rest.dto.MCRExternalStoreFileInfoDto;
import org.mycore.externalstore.rest.dto.MCRStoreDto;
import org.mycore.restapi.v2.MCRErrorResponse;
import org.mycore.services.queuedjob.MCRJobDAO;
import org.mycore.services.queuedjob.MCRJobQueueManager;
import org.mycore.services.queuedjob.MCRJobStatus;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriBuilder;
import jakarta.ws.rs.core.UriInfo;

public class MCRExternalStoreResourceTest extends MCRStoreTestCase {

    private static final String TOKEN_PROXY_PREFIX = "MCR.ExternalStore.DownloadProxy."
        + MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY + ".";

    private static final String DOWNLOAD_TOKEN = "MCR.ExternalStore.ProxyServlet.DownloadToken";

    private static final String STORE_TYPE = MCRExternalStoreTestUtils.STORE_TYPE;

    private static final String BASE_URI = "http://localhost/api/v2/objects/";

    private static final String FILE_PATH = "/dir/file.txt";

    private static final String ARCHIVE_PATH = "/data.zip";

    private static final String CHECKSUM = "checksum";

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
        MCRExternalStoreTestAccess.reset();
        MCRExternalStoreTestUtils.initJWTSecret();
        MCRExternalStoreTestUtils.createStoreTypeCategory();
        objectId = MCRExternalStoreTestUtils.createObject();
        derivateId = createStore(null);
    }

    @Test
    public void testListDownloadProxies() {
        assertEquals(List.of(new MCRDownloadProxyDto(MCRExternalStoreDownloadProxies.INTERNAL),
            new MCRDownloadProxyDto(MCRExternalStoreTestUtils.DOWNLOAD_PROXY),
            new MCRDownloadProxyDto(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY)),
            new MCRExternalStoreDownloadProxiesResource().listDownloadProxies());
    }

    @Test
    public void testCreateStore() {
        final MCRStoreDto store = createResource(derivateId).getStore();
        assertEquals(new MCRStoreDto(STORE_TYPE, MCRExternalStoreIndexStatus.PENDING, MCRExternalStoreIndexStatus.READY,
            true, null), store);
    }

    @Test
    public void testGetStore_resolveArchivesDisabled() {
        MCRConfiguration2.set("MCR.ExternalStore.Service.ResolveArchives.MaxFileSize", "0");
        assertFalse(createResource(derivateId).getStore().resolveArchivesEnabled());
    }

    @Test
    public void testCreateStore_location() throws Exception {
        final Response response = createObjectResource(objectId)
            .createStore(new MCRCreateStoreDto(STORE_TYPE, json(getSettings()), null, null));
        assertEquals(201, response.getStatus());
        final MCRObjectID storeId = getDerivateIds().getLast();
        assertEquals(URI.create(getStoreUri(storeId)), response.getLocation());
        assertEquals(STORE_TYPE, createResource(storeId).getStore().type());
    }

    @Test
    public void testCreateStore_title() {
        final Response response = createObjectResource(objectId)
            .createStore(new MCRCreateStoreDto(STORE_TYPE, json(getSettings()), null, "Bucket"));
        final MCRObjectID storeId = getDerivateIds().getLast();
        assertEquals(URI.create(getStoreUri(storeId)), response.getLocation());
        assertEquals("Bucket",
            MCRMetadataManager.retrieveMCRDerivate(storeId).getDerivate().getTitles().getFirst().getText());
    }

    @Test
    public void testCreateStore_objectNotExists() {
        final MCRObjectID otherObjectId = MCRObjectID.getInstance("mycore_test_00009999");
        assertStatus(404, () -> createObjectResource(otherObjectId)
            .createStore(new MCRCreateStoreDto(STORE_TYPE, json(getSettings()), null, null)));
    }

    @Test
    public void testCreateStore_withoutPrivilege() {
        MCRExternalStoreTestAccess.deny(MCRExternalStoreResourceHelper.MANAGE_PRIVILEGE);
        assertStatus(403, () -> createObjectResource(objectId)
            .createStore(new MCRCreateStoreDto(STORE_TYPE, json(getSettings()), null, null)));
        assertEquals(List.of(derivateId), getDerivateIds());
    }

    @Test
    public void testCreateStore_withoutCreateDerivatePermission() {
        MCRExternalStoreTestAccess.deny("create-derivate");
        MCRExternalStoreTestAccess.deny("create-" + objectId.getProjectId() + "_derivate");
        final Map<String, String> unavailableSettings = Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket",
            MCRExternalStoreTestProvider.UNAVAILABLE, "true");
        assertStatus(403, () -> createObjectResource(objectId)
            .createStore(new MCRCreateStoreDto(STORE_TYPE, json(unavailableSettings), null, null)));
        assertEquals(List.of(derivateId), getDerivateIds());
    }

    @Test
    public void testManageStore_withoutPrivilege() {
        MCRExternalStoreTestAccess.deny(MCRExternalStoreResourceHelper.MANAGE_PRIVILEGE);
        assertNull(createResource(derivateId).getStore().downloadProxy());
        assertStatus(403, () -> createResource(derivateId).getStoreSettings());
        assertStatus(403, () -> createResource(derivateId).updateStoreSettings(json(getSettings())));
        assertStatus(403, () -> createResource(derivateId).getDownloadProxy());
        assertStatus(403, () -> createResource(derivateId)
            .updateDownloadProxy(new MCRDownloadProxyDto(MCRExternalStoreDownloadProxies.INTERNAL)));
        assertStatus(403, () -> new MCRExternalStoreDownloadProxiesResource().listDownloadProxies());
        assertStatus(403, () -> createResource(derivateId).resolveArchives());
        addFiles(derivateId);
        assertEquals(200, createResource(derivateId).getContents("", 0, Integer.MAX_VALUE).getStatus());
    }

    @Test
    public void testCreateStore_unsupportedType() throws Exception {
        assertStatus(400, () -> createObjectResource(objectId)
            .createStore(new MCRCreateStoreDto("unknown", json(getSettings()), null, null)));
    }

    @Test
    public void testCreateStore_invalidSettings() throws Exception {
        assertStatus(400, () -> createObjectResource(objectId)
            .createStore(new MCRCreateStoreDto(STORE_TYPE, json(Map.of()), null, null)));
    }

    @Test
    public void testCreateStore_unknownSetting() throws Exception {
        final Map<String, String> settings = Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket", "other", "value");
        assertStatus(400, () -> createObjectResource(objectId)
            .createStore(new MCRCreateStoreDto(STORE_TYPE, json(settings), null, null)));
    }

    @Test
    public void testCreateStore_settingsNoObject() throws Exception {
        assertStatus(400, () -> createObjectResource(objectId)
            .createStore(new MCRCreateStoreDto(STORE_TYPE, new ObjectMapper().valueToTree(List.of()), null, null)));
    }

    @Test
    public void testCreateStore_unavailable() throws Exception {
        final Map<String, String> settings = Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket",
            MCRExternalStoreTestProvider.UNAVAILABLE, "true");
        final WebApplicationException exception = assertThrows(WebApplicationException.class,
            () -> createObjectResource(objectId)
                .createStore(new MCRCreateStoreDto(STORE_TYPE, json(settings), null, null)));
        assertEquals(400, exception.getResponse().getStatus());
        assertNull(((MCRErrorResponse) exception.getResponse().getEntity()).getDetail());
        assertEquals(List.of(derivateId), getDerivateIds());
    }

    @Test
    public void testCreateStore_downloadProxy() throws Exception {
        final MCRObjectID storeId = createStore(MCRExternalStoreTestUtils.DOWNLOAD_PROXY);
        assertEquals(MCRExternalStoreTestUtils.DOWNLOAD_PROXY, createResource(storeId).getStore().downloadProxy());
        addFiles(storeId);
        assertEquals(MCRExternalStoreTestUtils.DOWNLOAD_PROXY_URL + "/dir/file.txt",
            getDownloadUrlWithoutQuery(storeId));
    }

    @Test
    public void testCreateStore_unavailableDownloadProxy() throws Exception {
        assertStatus(400, () -> createObjectResource(objectId)
            .createStore(new MCRCreateStoreDto(STORE_TYPE, json(getSettings()), "unknown", null)));
    }

    @Test
    public void testCreateStore_downloadProxyInSettings() throws Exception {
        final Map<String, String> settings = Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket",
            MCRExternalStore.USE_DOWNLOAD_PROXY, "true");
        assertStatus(400, () -> createObjectResource(objectId)
            .createStore(new MCRCreateStoreDto(STORE_TYPE, json(settings), null, null)));
    }

    @Test
    public void testGetStoreSettings() throws Exception {
        saveSettings(Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket", MCRExternalStoreTestProvider.UNAVAILABLE,
            "false", MCRExternalStore.DOWNLOAD_PROXY, MCRExternalStoreTestUtils.DOWNLOAD_PROXY));
        assertEquals(new MCRExternalStoreTestSettingsDto("bucket", false),
            createResource(derivateId).getStoreSettings());
    }

    @Test
    public void testGetStoreSettings_notMatchingDto() throws Exception {
        saveSettings(Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket", MCRExternalStoreTestProvider.UNAVAILABLE,
            "yes"));
        assertEquals(STORE_TYPE, createResource(derivateId).getStore().type());
        assertStatus(500, () -> createResource(derivateId).getStoreSettings());
    }

    @Test
    public void testGetDownloadProxy() {
        assertNull(createResource(derivateId).getDownloadProxy().id());
        createResource(derivateId)
            .updateDownloadProxy(new MCRDownloadProxyDto(MCRExternalStoreTestUtils.DOWNLOAD_PROXY));
        assertEquals(MCRExternalStoreTestUtils.DOWNLOAD_PROXY, createResource(derivateId).getDownloadProxy().id());
    }

    @Test
    public void testGetDownloadUrl_internalDownloadProxy() throws Exception {
        final MCRObjectID storeId = createStore(MCRExternalStoreDownloadProxies.INTERNAL);
        addFiles(storeId);
        assertEquals(MCRExternalStoreTestUtils.PROXY_SERVLET_URL + "/" + storeId + "/dir/file.txt"
            + MCRExternalStoreTestProvider.DOWNLOAD_URL_QUERY, createResource(storeId).getDownloadUrl(FILE_PATH).url());
    }

    @Test
    public void testGetDownloadUrl_internalDownloadProxyWithDownloadToken() throws Exception {
        MCRConfiguration2.set(DOWNLOAD_TOKEN, "true");
        final MCRObjectID storeId = createStore(MCRExternalStoreDownloadProxies.INTERNAL);
        addFiles(storeId);
        final String url = createResource(storeId).getDownloadUrl(FILE_PATH).url();
        final String prefix = MCRExternalStoreTestUtils.PROXY_SERVLET_URL + "/" + storeId + "/dir/file.txt?token=";
        assertTrue(url.startsWith(prefix));
        final String token = url.substring(prefix.length());
        assertTrue(MCRExternalStoreDownloadToken.isValid(token, storeId, "dir/file.txt"));
        assertFalse(url.contains(MCRExternalStoreTestProvider.DOWNLOAD_URL_QUERY.substring(1)));
    }

    @Test
    public void testGetDownloadUrl_tokenDownloadProxy() throws Exception {
        final MCRObjectID storeId = createStore(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY);
        addFiles(storeId);
        final String url = createResource(storeId).getDownloadUrl(FILE_PATH).url();
        final String prefix = MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY_URL + "/" + storeId
            + "/dir/file.txt?token=";
        assertTrue(url.startsWith(prefix));
        final String token = url.substring(prefix.length());
        assertTrue(MCRExternalStoreDownloadToken.isValid(token, storeId, "dir/file.txt",
            MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY));
        assertFalse(MCRExternalStoreDownloadToken.isValid(token, storeId, "dir/file.txt"));
        assertFalse(url.contains(MCRExternalStoreTestProvider.DOWNLOAD_URL_QUERY.substring(1)));
    }

    @Test
    public void testGetDownloadUrl_tokenDownloadProxyOfOtherEndpoint() throws Exception {
        final MCRObjectID storeId = createStore(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY);
        addFiles(storeId);
        MCRConfiguration2.set(TOKEN_PROXY_PREFIX + "Endpoint", "https://download.example.org");
        assertStatus(503, () -> createResource(storeId).getDownloadUrl(FILE_PATH));
    }

    @Test
    public void testGetDownloadUrl_downloadProxyUrlWithTrailingSlash() throws Exception {
        final MCRObjectID storeId = createStore(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY);
        addFiles(storeId);
        MCRConfiguration2.set(TOKEN_PROXY_PREFIX + "Url", MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY_URL + "/");
        assertTrue(createResource(storeId).getDownloadUrl(FILE_PATH).url()
            .startsWith(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY_URL + "/" + storeId + "/dir/file.txt?token="));
    }

    @Test
    public void testCreateStore_downloadProxyOfOtherEndpoint() {
        MCRConfiguration2.set(TOKEN_PROXY_PREFIX + "Endpoint", "https://download.example.org");
        assertStatus(400, () -> createStore(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY));
    }

    @Test
    public void testUpdateDownloadProxy_otherEndpoint() {
        MCRConfiguration2.set(TOKEN_PROXY_PREFIX + "Endpoint", "https://download.example.org");
        assertStatus(400, () -> createResource(derivateId).updateDownloadProxy(
            new MCRDownloadProxyDto(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY)));
        MCRConfiguration2.set(TOKEN_PROXY_PREFIX + "Endpoint", MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY_ENDPOINT);
        assertEquals(204, createResource(derivateId).updateDownloadProxy(
            new MCRDownloadProxyDto(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY)).getStatus());
    }

    @Test
    public void testUpdateDownloadProxy_brokenSettings() throws Exception {
        saveSettings(Map.of(MCRExternalStore.DOWNLOAD_PROXY, MCRExternalStoreTestUtils.DOWNLOAD_PROXY));
        assertEquals(204, createResource(derivateId).updateDownloadProxy(
            new MCRDownloadProxyDto(MCRExternalStoreDownloadProxies.INTERNAL)).getStatus());
        assertEquals(204, createResource(derivateId).updateDownloadProxy(new MCRDownloadProxyDto(null)).getStatus());
        assertStatus(400, () -> createResource(derivateId).updateDownloadProxy(
            new MCRDownloadProxyDto(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY)));
    }

    @Test
    public void testGetDownloadUrl_downloadProxyUrlWithoutTokenKeepsTrailingSlash() throws Exception {
        final MCRObjectID storeId = createStore(MCRExternalStoreTestUtils.DOWNLOAD_PROXY);
        addFiles(storeId);
        MCRConfiguration2.set("MCR.ExternalStore.DownloadProxy." + MCRExternalStoreTestUtils.DOWNLOAD_PROXY + ".Url",
            MCRExternalStoreTestUtils.DOWNLOAD_PROXY_URL + "/");
        assertTrue(createResource(storeId).getDownloadUrl(FILE_PATH).url()
            .startsWith(MCRExternalStoreTestUtils.DOWNLOAD_PROXY_URL + "//"));
    }

    @Test
    public void testUpdateStoreSettings_downloadProxyOfOtherEndpoint() throws Exception {
        saveSettings(Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket", MCRExternalStore.DOWNLOAD_PROXY,
            MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY));
        setJobStatus(MCRJobStatus.FINISHED);
        MCRConfiguration2.set(TOKEN_PROXY_PREFIX + "Endpoint", "https://download.example.org");
        assertStatus(400, () -> createResource(derivateId)
            .updateStoreSettings(json(Map.of(MCRExternalStoreTestProvider.BUCKET, "other"))));
    }

    @Test
    public void testListDownloadProxies_withoutResolveKey() {
        MCRConfiguration2.set(TOKEN_PROXY_PREFIX + "ResolveKey", "");
        assertEquals(List.of(new MCRDownloadProxyDto(MCRExternalStoreDownloadProxies.INTERNAL),
            new MCRDownloadProxyDto(MCRExternalStoreTestUtils.DOWNLOAD_PROXY)),
            new MCRExternalStoreDownloadProxiesResource().listDownloadProxies());
        assertStatus(400, () -> createStore(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY));
        MCRConfiguration2.set(TOKEN_PROXY_PREFIX + "ResolveKey.Required", "false");
        assertEquals(201, createObjectResource(objectId).createStore(new MCRCreateStoreDto(STORE_TYPE,
            json(getSettings()), MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY, null)).getStatus());
    }

    @Test
    public void testCreateStore_unboundDownloadProxy() {
        assertStatus(400, () -> createStore(MCRExternalStoreTestUtils.UNBOUND_DOWNLOAD_PROXY));
    }

    @Test
    public void testGetDownloadUrl_internalDownloadProxyEncodesPath() throws Exception {
        final MCRObjectID storeId = createStore(MCRExternalStoreDownloadProxies.INTERNAL);
        final MCRExternalStoreFileInfo file = new MCRExternalStoreFileInfo.Builder("a b?.txt", "dir").size(10L)
            .checksum(CHECKSUM).lastModified(new Date()).build();
        MCRExternalStoreInfoIndexManager.getInfoIndex().addFileInfos(storeId, List.of(file));
        MCRExternalStoreTestProvider.putFile("dir/a b?.txt", file);
        assertEquals(MCRExternalStoreTestUtils.PROXY_SERVLET_URL + "/" + storeId + "/dir/a%20b%3F.txt"
            + MCRExternalStoreTestProvider.DOWNLOAD_URL_QUERY,
            createResource(storeId).getDownloadUrl("/dir/a b?.txt").url());
        MCRConfiguration2.set(DOWNLOAD_TOKEN, "true");
        final String url = createResource(storeId).getDownloadUrl("/dir/a b?.txt").url();
        final String prefix = MCRExternalStoreTestUtils.PROXY_SERVLET_URL + "/" + storeId + "/dir/a%20b%3F.txt?token=";
        assertTrue(url.startsWith(prefix));
        assertTrue(MCRExternalStoreDownloadToken.isValid(url.substring(prefix.length()), storeId, "dir/a b?.txt"));
    }

    @Test
    public void testGetStore_legacy() throws Exception {
        final MCRObjectID legacyId = MCRExternalStoreTestUtils.createLegacyStore(objectId, getSettings());
        assertEquals(STORE_TYPE, createResource(legacyId).getStore().type());
    }

    @Test
    public void testGetDownloadUrl_legacyCustomDownloadProxy() throws Exception {
        final MCRObjectID legacyId = MCRExternalStoreTestUtils.createLegacyStore(objectId,
            Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket", MCRExternalStore.USE_DOWNLOAD_PROXY, "true",
                MCRExternalStore.CUSTOM_DOWNLOAD_PROXY_URL, "https://custom.example"));
        assertEquals(MCRExternalStoreDownloadProxies.CUSTOM, createResource(legacyId).getStore().downloadProxy());
        addFiles(legacyId);
        assertEquals("https://custom.example/dir/file.txt", getDownloadUrlWithoutQuery(legacyId));
    }

    @Test
    public void testGetDownloadUrl_legacyInternalDownloadProxy() throws Exception {
        final MCRObjectID legacyId = MCRExternalStoreTestUtils.createLegacyStore(objectId,
            Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket", MCRExternalStore.USE_DOWNLOAD_PROXY, "true"));
        assertEquals(MCRExternalStoreDownloadProxies.INTERNAL, createResource(legacyId).getStore().downloadProxy());
    }

    @Test
    public void testGetDownloadUrl_removedDownloadProxy() throws Exception {
        saveSettings(Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket", MCRExternalStore.DOWNLOAD_PROXY,
            "removed"));
        addFiles(derivateId);
        assertStatus(503, () -> createResource(derivateId).getDownloadUrl("/dir/file.txt"));
    }

    @Test
    public void testGetStore_noStoreDerivate() throws Exception {
        final MCRObjectID otherId = MCRExternalStoreTestUtils.createDerivate(objectId,
            MCRExternalStoreTestUtils.CONTENT_CATEGORY_ID);
        assertStatus(404, () -> createResource(otherId).getStore());
    }

    @Test
    public void testGetStore_otherObject() throws Exception {
        final MCRObjectID otherObjectId = MCRExternalStoreTestUtils.createObject();
        assertStatus(404, () -> createResource(otherObjectId, derivateId).getStore());
    }

    @Test
    public void testGetStore_failed() {
        setJobStatus(MCRJobStatus.MAX_TRIES);
        assertEquals(MCRExternalStoreIndexStatus.FAILED, createResource(derivateId).getStore().indexStatus());
    }

    @Test
    public void testUpdateStoreSettings() {
        setJobStatus(MCRJobStatus.FINISHED);
        final Map<String, String> settings = Map.of(MCRExternalStoreTestProvider.BUCKET, "other");
        assertEquals(204, createResource(derivateId).updateStoreSettings(json(settings)).getStatus());
        assertEquals(Map.of(MCRExternalStoreTestProvider.BUCKET, "other", MCRExternalStore.TYPE, STORE_TYPE),
            MCRExternalStoreService.getInstance().getStore(derivateId).getStoreSettings());
        assertEquals(MCRExternalStoreIndexStatus.READY, createResource(derivateId).getStore().indexStatus());
    }

    @Test
    public void testUpdateStoreSettings_keepsDownloadProxy() throws Exception {
        saveSettings(Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket", MCRExternalStore.DOWNLOAD_PROXY,
            MCRExternalStoreTestUtils.DOWNLOAD_PROXY));
        setJobStatus(MCRJobStatus.FINISHED);
        createResource(derivateId).updateStoreSettings(json(Map.of(MCRExternalStoreTestProvider.BUCKET, "other")));
        assertEquals(MCRExternalStoreTestUtils.DOWNLOAD_PROXY, createResource(derivateId).getStore().downloadProxy());
    }

    @Test
    public void testUpdateStoreSettings_downloadProxyInSettings() {
        setJobStatus(MCRJobStatus.FINISHED);
        final Map<String, String> settings = Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket",
            MCRExternalStore.DOWNLOAD_PROXY, MCRExternalStoreTestUtils.DOWNLOAD_PROXY);
        assertStatus(400, () -> createResource(derivateId).updateStoreSettings(json(settings)));
    }

    @Test
    public void testUpdateDownloadProxy() {
        assertEquals(204, createResource(derivateId).updateDownloadProxy(
            new MCRDownloadProxyDto(MCRExternalStoreTestUtils.DOWNLOAD_PROXY)).getStatus());
        assertEquals(MCRExternalStoreTestUtils.DOWNLOAD_PROXY, createResource(derivateId).getStore().downloadProxy());
        assertEquals(getSettings(), getStoreSettingsWithoutInternalSettings());
        createResource(derivateId).updateDownloadProxy(new MCRDownloadProxyDto(null));
        assertNull(createResource(derivateId).getStore().downloadProxy());
    }

    @Test
    public void testUpdateDownloadProxy_replacesLegacyCustomDownloadProxy() throws Exception {
        final MCRObjectID legacyId = MCRExternalStoreTestUtils.createLegacyStore(objectId,
            Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket", MCRExternalStore.USE_DOWNLOAD_PROXY, "true",
                MCRExternalStore.CUSTOM_DOWNLOAD_PROXY_URL, "https://custom.example"));
        createResource(legacyId).updateDownloadProxy(new MCRDownloadProxyDto(MCRExternalStoreDownloadProxies.INTERNAL));
        assertEquals(Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket", MCRExternalStore.DOWNLOAD_PROXY,
            MCRExternalStoreDownloadProxies.INTERNAL),
            MCRExternalStoreService.getInstance().getStore(legacyId).getStoreSettings());
    }

    @Test
    public void testUpdateDownloadProxy_unavailable() {
        assertStatus(400, () -> createResource(derivateId).updateDownloadProxy(
            new MCRDownloadProxyDto(MCRExternalStoreDownloadProxies.CUSTOM)));
        assertStatus(400, () -> createResource(derivateId).updateDownloadProxy(new MCRDownloadProxyDto("unknown")));
        assertStatus(400, () -> createResource(derivateId).updateDownloadProxy(null));
    }

    @Test
    public void testUpdateStoreSettings_invalidSettings() {
        setJobStatus(MCRJobStatus.FINISHED);
        assertStatus(400, () -> createResource(derivateId).updateStoreSettings(json(Map.of())));
    }

    @Test
    public void testUpdateStoreSettings_pending() {
        assertStatus(409, () -> createResource(derivateId).updateStoreSettings(json(getSettings())));
    }

    @Test
    public void testUpdateStoreSettings_failed() {
        setJobStatus(MCRJobStatus.MAX_TRIES);
        assertStatus(409, () -> createResource(derivateId).updateStoreSettings(json(getSettings())));
    }

    @Test
    public void testGetContents_directory() {
        addFiles(derivateId);
        final Response response = createResource(objectId, derivateId, MediaType.WILDCARD_TYPE)
            .getContents("", 0, 1);
        assertEquals(200, response.getStatus());
        assertEquals("2", response.getHeaderString("X-Total-Count"));
        assertEquals(1, getFileInfos(response).size());
    }

    @Test
    public void testGetContents_page() {
        addFiles(derivateId);
        final Response response = createResource(objectId, derivateId, MediaType.WILDCARD_TYPE)
            .getContents("", 1, 1);
        assertEquals("2", response.getHeaderString("X-Total-Count"));
        assertEquals(List.of("dir"), getFileInfos(response).stream().map(MCRExternalStoreFileInfoDto::name).toList());
    }

    @Test
    public void testResolveArchives() {
        setJobStatus(MCRJobStatus.FINISHED);
        assertEquals(202, createResource(derivateId).resolveArchives().getStatus());
        assertEquals(MCRExternalStoreIndexStatus.PENDING, createResource(derivateId).getStore().archiveIndexStatus());
        assertStatus(409, () -> createResource(derivateId).resolveArchives());
        assertStatus(409, () -> createResource(derivateId).updateStoreSettings(json(getSettings())));
    }

    @Test
    public void testResolveArchives_storePending() {
        assertStatus(409, () -> createResource(derivateId).resolveArchives());
    }

    @Test
    public void testGetContents_file() {
        addFiles(derivateId);
        final Response response = createResource(derivateId).getContents(FILE_PATH, 0, Integer.MAX_VALUE);
        assertEquals(303, response.getStatus());
        assertEquals(URI.create(MCRExternalStoreTestProvider.DOWNLOAD_URL + "dir/file.txt"
            + MCRExternalStoreTestProvider.DOWNLOAD_URL_QUERY), response.getLocation());
        assertTrue(response.getHeaderString(HttpHeaders.CACHE_CONTROL).contains("no-store"));
        assertEquals(HttpHeaders.ACCEPT, response.getHeaderString(HttpHeaders.VARY));
    }

    @Test
    public void testGetContents_archive() {
        addFiles(derivateId);
        final Response listing = createResource(derivateId).getContents(ARCHIVE_PATH, 0, Integer.MAX_VALUE);
        assertEquals(200, listing.getStatus());
        final List<MCRExternalStoreFileInfoDto> entries = getFileInfos(listing);
        assertEquals(1, entries.size());
        assertTrue(entries.getFirst().capabilities().isEmpty());
        final Response download = createResource(objectId, derivateId, MediaType.WILDCARD_TYPE)
            .getContents(ARCHIVE_PATH, 0, Integer.MAX_VALUE);
        assertEquals(303, download.getStatus());
    }

    @Test
    public void testGetContents_archiveWithWildcardSubtype() {
        addFiles(derivateId);
        final Response download = createResource(objectId, derivateId,
            new MediaType("application", MediaType.MEDIA_TYPE_WILDCARD))
            .getContents(ARCHIVE_PATH, 0, Integer.MAX_VALUE);
        assertEquals(303, download.getStatus());
    }

    @Test
    public void testGetContents_archiveEntry() {
        addFiles(derivateId);
        assertStatus(400, () -> createResource(objectId, derivateId, MediaType.WILDCARD_TYPE)
            .getContents(ARCHIVE_PATH + "/entry.txt", 0, Integer.MAX_VALUE));
    }

    @Test
    public void testGetContents_notFound() {
        addFiles(derivateId);
        assertStatus(404, () -> createResource(objectId, derivateId, MediaType.WILDCARD_TYPE)
            .getContents("/missing.txt", 0, Integer.MAX_VALUE));
    }

    @Test
    public void testGetContents_integrityViolation() {
        addFiles(derivateId);
        MCRExternalStoreTestProvider.putFile("dir/file.txt",
            new MCRExternalStoreFileInfo.Builder("file.txt", "dir").size(10L).checksum("other").build());
        assertStatus(409, () -> createResource(objectId, derivateId, MediaType.WILDCARD_TYPE)
            .getContents(FILE_PATH, 0, Integer.MAX_VALUE));
    }

    @Test
    public void testGetDownloadUrl() {
        addFiles(derivateId);
        assertEquals(MCRExternalStoreTestProvider.DOWNLOAD_URL + "dir/file.txt"
            + MCRExternalStoreTestProvider.DOWNLOAD_URL_QUERY,
            createResource(derivateId).getDownloadUrl(FILE_PATH).url());
    }

    @Test
    public void testGetDownloadUrl_tooLarge() {
        final MCRExternalStoreFileInfo file = new MCRExternalStoreFileInfo.Builder("large.bin", "").size(2000000L)
            .checksum(CHECKSUM).lastModified(new Date()).build();
        MCRExternalStoreInfoIndexManager.getInfoIndex().addFileInfos(derivateId, List.of(file));
        MCRExternalStoreTestProvider.putFile("large.bin", file);
        assertStatus(403, () -> createResource(derivateId).getDownloadUrl("/large.bin"));
    }

    private static void addFiles(MCRObjectID storeId) {
        final MCRExternalStoreFileInfo directory = new MCRExternalStoreFileInfo.Builder("dir", "").directory(true)
            .lastModified(new Date()).build();
        final MCRExternalStoreFileInfo file = new MCRExternalStoreFileInfo.Builder("file.txt", "dir").size(10L)
            .checksum(CHECKSUM).lastModified(new Date()).build();
        final MCRExternalStoreFileInfo archive = new MCRExternalStoreFileInfo.Builder("data.zip", "").size(10L)
            .checksum(CHECKSUM).lastModified(new Date()).flags(EnumSet.of(FileFlag.ARCHIVE)).build();
        final MCRExternalStoreFileInfo entry = new MCRExternalStoreFileInfo.Builder("entry.txt", "data.zip")
            .size(10L).lastModified(new Date()).flags(EnumSet.of(FileFlag.ARCHIVE_ENTRY)).build();
        MCRExternalStoreInfoIndexManager.getInfoIndex().addFileInfos(storeId,
            List.of(directory, file, archive, entry));
        MCRExternalStoreTestProvider.putFile("dir/file.txt", file);
        MCRExternalStoreTestProvider.putFile("data.zip", archive);
    }

    private void setJobStatus(MCRJobStatus status) {
        final MCRJobDAO dao = MCRJobQueueManager.getInstance().getJobDAO();
        dao.getJobs(MCRExternalStoreCreateInfoJobAction.class,
            MCRExternalStoreCreateInfoJobAction.getParameters(derivateId), null, null, null).forEach(job -> {
                job.setStatus(status);
                dao.updateJob(job);
            });
    }

    private static JsonNode json(Map<String, String> settings) {
        return new ObjectMapper().valueToTree(settings);
    }

    private static Map<String, String> getSettings() {
        return Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket");
    }

    @SuppressWarnings("unchecked")
    private static List<MCRExternalStoreFileInfoDto> getFileInfos(Response response) {
        return (List<MCRExternalStoreFileInfoDto>) response.getEntity();
    }

    private static void assertStatus(int status, Runnable call) {
        final WebApplicationException exception = assertThrows(WebApplicationException.class, call::run);
        assertEquals(status, exception.getResponse().getStatus());
    }

    private void saveSettings(Map<String, String> settings) throws Exception {
        final Map<String, String> settingsWithType = new HashMap<>(settings);
        settingsWithType.put(MCRExternalStore.TYPE, STORE_TYPE);
        MCRExternalStoreService.saveStoreProviderSettings(derivateId, settingsWithType);
    }

    private Map<String, String> getStoreSettingsWithoutInternalSettings() {
        final Map<String, String> settings
            = new HashMap<>(MCRExternalStoreService.getInstance().getStore(derivateId).getStoreSettings());
        settings.keySet().removeIf(MCRExternalStore::isInternalSetting);
        return settings;
    }

    private String getDownloadUrlWithoutQuery(MCRObjectID storeId) {
        final String url = createResource(storeId).getDownloadUrl(FILE_PATH).url();
        return url.substring(0, url.indexOf('?'));
    }

    private MCRObjectID createStore(String downloadProxy) {
        final Response response = createObjectResource(objectId).createStore(new MCRCreateStoreDto(STORE_TYPE,
            json(getSettings()), downloadProxy, null));
        assertEquals(201, response.getStatus());
        return getDerivateIds().getLast();
    }

    private List<MCRObjectID> getDerivateIds() {
        return MCRMetadataManager.retrieveMCRObject(objectId).getStructure().getDerivates().stream()
            .map(MCRMetaLinkID::getXLinkHrefID).toList();
    }

    private static MCRExternalStoreObjectResource createObjectResource(MCRObjectID objectId) {
        final UriInfo uriInfo = stub(UriInfo.class, "getBaseUriBuilder",
            () -> UriBuilder.fromUri("http://localhost/api/v2/"));
        final MCRExternalStoreObjectResource resource = new MCRExternalStoreObjectResource();
        setField(resource, "objectId", objectId);
        setField(resource, "uriInfo", uriInfo);
        return resource;
    }

    private String getStoreUri(MCRObjectID storeId) {
        return BASE_URI + objectId + "/derivates/" + storeId + "/external";
    }

    private MCRExternalStoreResource createResource(MCRObjectID storeId) {
        return createResource(objectId, storeId, MediaType.APPLICATION_JSON_TYPE);
    }

    private MCRExternalStoreResource createResource(MCRObjectID objectId, MCRObjectID storeId) {
        return createResource(objectId, storeId, MediaType.APPLICATION_JSON_TYPE);
    }

    private static MCRExternalStoreResource createResource(MCRObjectID objectId, MCRObjectID storeId,
        MediaType accept) {
        final HttpHeaders httpHeaders = stub(HttpHeaders.class, "getAcceptableMediaTypes", () -> List.of(accept));
        final MCRExternalStoreResource resource = new MCRExternalStoreResource();
        setField(resource, "objectId", objectId);
        setField(resource, "derivateId", storeId);
        setField(resource, "httpHeaders", httpHeaders);
        return resource;
    }

    private static <T> T stub(Class<T> type, String methodName, Supplier<Object> result) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
            (proxy, method, args) -> {
                if (method.getName().equals(methodName)) {
                    return result.get();
                }
                throw new UnsupportedOperationException(method.getName());
            }));
    }

    private static void setField(Object target, String name, Object value) {
        try {
            final Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

}
