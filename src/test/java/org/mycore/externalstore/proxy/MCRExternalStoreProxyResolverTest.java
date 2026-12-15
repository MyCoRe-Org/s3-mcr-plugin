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

import java.net.URL;
import java.time.Duration;
import java.util.Date;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.Before;
import org.junit.Test;
import org.mycore.common.MCRStoreTestCase;
import org.mycore.common.config.MCRConfiguration2;
import org.mycore.datamodel.metadata.MCRMetadataManager;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.externalstore.MCRExternalStoreDownloadProxies;
import org.mycore.externalstore.MCRExternalStoreService;
import org.mycore.externalstore.MCRExternalStoreTestUtils;
import org.mycore.externalstore.index.MCRExternalStoreInfoIndexManager;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo.FileFlag;
import org.mycore.externalstore.rest.MCRExternalStoreTestProvider;

public class MCRExternalStoreProxyResolverTest extends MCRStoreTestCase {

    private static final Duration VALIDITY = Duration.ofMinutes(5);

    private static final String DOWNLOAD_TOKEN = "MCR.ExternalStore.ProxyServlet.DownloadToken";

    private static final String TOKEN_PROXY = MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY;

    private static final String TOKEN_PROXY_PREFIX = "MCR.ExternalStore.DownloadProxy." + TOKEN_PROXY + ".";

    private MCRObjectID objectId;

    private MCRObjectID derivateId;

    @Override
    protected Map<String, String> getTestProperties() {
        final Map<String, String> testProperties = super.getTestProperties();
        MCRExternalStoreTestUtils.addTestProperties(testProperties);
        testProperties.put(DOWNLOAD_TOKEN, "true");
        return testProperties;
    }

    @Override
    @Before
    public void setUp() throws Exception {
        super.setUp();
        MCRExternalStoreTestUtils.initJWTSecret();
        MCRExternalStoreTestUtils.createStoreTypeCategory();
        objectId = MCRExternalStoreTestUtils.createObject();
        derivateId = createStore(MCRExternalStoreDownloadProxies.INTERNAL);
    }

    @Test
    public void testResolveDownloadUrl() {
        assertEquals(MCRExternalStoreTestProvider.DOWNLOAD_URL + "dir/file.txt"
            + MCRExternalStoreTestProvider.DOWNLOAD_URL_QUERY, resolve(derivateId, "dir/file.txt").orElseThrow()
                .toString());
    }

    @Test
    public void testResolveDownloadUrl_archive() {
        assertTrue(resolve(derivateId, "data.zip").isPresent());
    }

    @Test
    public void testResolveDownloadUrl_invalidToken() {
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", null).isEmpty());
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", "token=invalid").isEmpty());
        final String otherPathToken = MCRExternalStoreDownloadToken.create(derivateId, "data.zip", VALIDITY);
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", "token=" + otherPathToken)
            .isEmpty());
        final String expiredToken = MCRExternalStoreDownloadToken.create(derivateId, "dir/file.txt",
            Duration.ofMinutes(-1));
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", "token=" + expiredToken)
            .isEmpty());
    }

    @Test
    public void testResolveDownloadUrl_tokenOfOtherStore() throws Exception {
        final MCRObjectID otherId = createStore(MCRExternalStoreDownloadProxies.INTERNAL);
        final String token = MCRExternalStoreDownloadToken.create(otherId, "dir/file.txt", VALIDITY);
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", "token=" + token).isEmpty());
    }

    @Test
    public void testResolveDownloadUrl_notDownloadable() {
        assertTrue(resolve(derivateId, "missing.txt").isEmpty());
        assertTrue(resolve(derivateId, "dir").isEmpty());
        assertTrue(resolve(derivateId, "data.zip/entry.txt").isEmpty());
        assertTrue(resolve(derivateId, "large.bin").isEmpty());
    }

    @Test
    public void testResolveDownloadUrl_otherDownloadProxy() throws Exception {
        final MCRObjectID storeId = createStore(MCRExternalStoreTestUtils.DOWNLOAD_PROXY);
        assertTrue(resolve(storeId, "dir/file.txt").isEmpty());
        final MCRObjectID storeWithoutProxyId = createStore(null);
        assertTrue(resolve(storeWithoutProxyId, "dir/file.txt").isEmpty());
    }

    @Test
    public void testResolveDownloadUrl_withoutDownloadToken() {
        MCRConfiguration2.set(DOWNLOAD_TOKEN, "false");
        final String query = MCRExternalStoreTestProvider.DOWNLOAD_URL_QUERY.substring(1);
        assertEquals(MCRExternalStoreTestProvider.DOWNLOAD_URL + "dir/file.txt?" + query,
            MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", query).orElseThrow()
                .toString());
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", null).isEmpty());
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", "other=test")
            .isEmpty());
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "missing.txt", query).isEmpty());
        final String token = MCRExternalStoreDownloadToken.create(derivateId, "dir/file.txt", VALIDITY);
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", "token=" + token)
            .isEmpty());
    }

    @Test
    public void testResolveDownloadUrl_withoutDownloadTokenAndQuery() throws Exception {
        MCRConfiguration2.set(DOWNLOAD_TOKEN, "false");
        final MCRObjectID storeId = MCRExternalStoreService.createStore(objectId, MCRExternalStoreTestUtils.STORE_TYPE,
            Map.of(MCRExternalStoreTestProvider.BUCKET, MCRExternalStoreTestProvider.UNSIGNED_BUCKET),
            MCRExternalStoreDownloadProxies.INTERNAL, null);
        addFiles(storeId);
        assertEquals(MCRExternalStoreTestProvider.DOWNLOAD_URL + "dir/file.txt",
            MCRExternalStoreProxyResolver.resolveDownloadUrl(storeId, "dir/file.txt", null).orElseThrow().toString());
        assertEquals(MCRExternalStoreTestProvider.DOWNLOAD_URL + "dir/file.txt",
            MCRExternalStoreProxyResolver.resolveDownloadUrl(storeId, "dir/file.txt", "").orElseThrow().toString());
    }

    @Test
    public void testResolveDownloadUrl_invalidEncoding() {
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", "token=%").isEmpty());
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", "%zz=1").isEmpty());
        MCRConfiguration2.set(DOWNLOAD_TOKEN, "false");
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", "signature=%")
            .isEmpty());
    }

    @Test
    public void testResolveDownloadUrl_queryOfDownloadUrlWithToken() {
        final String query = MCRExternalStoreTestProvider.DOWNLOAD_URL_QUERY.substring(1);
        assertTrue(MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, "dir/file.txt", query).isEmpty());
    }

    @Test
    public void testResolveDownloadUrl_deletedStore() throws Exception {
        MCRMetadataManager.deleteMCRDerivate(derivateId);
        assertTrue(resolve(derivateId, "dir/file.txt").isEmpty());
    }

    @Test
    public void testResolveProxyDownloadUrl() throws Exception {
        final MCRObjectID storeId = createStore(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY);
        assertEquals(MCRExternalStoreTestProvider.DOWNLOAD_URL + "dir/file.txt"
            + MCRExternalStoreTestProvider.DOWNLOAD_URL_QUERY, resolveForProxy(storeId, "dir/file.txt").orElseThrow()
                .toString());
    }

    @Test
    public void testResolveProxyDownloadUrl_invalidToken() throws Exception {
        final MCRObjectID storeId = createStore(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY);
        assertTrue(MCRExternalStoreProxyResolver.resolveProxyDownloadUrl(TOKEN_PROXY, storeId, "dir/file.txt", null)
            .isEmpty());
        final String internalToken = MCRExternalStoreDownloadToken.create(storeId, "dir/file.txt", VALIDITY);
        assertTrue(MCRExternalStoreProxyResolver.resolveProxyDownloadUrl(TOKEN_PROXY, storeId, "dir/file.txt",
            internalToken).isEmpty());
        final String otherPathToken = MCRExternalStoreDownloadToken.create(storeId, "data.zip", TOKEN_PROXY, VALIDITY);
        assertTrue(MCRExternalStoreProxyResolver.resolveProxyDownloadUrl(TOKEN_PROXY, storeId, "dir/file.txt",
            otherPathToken).isEmpty());
        final String expiredToken = MCRExternalStoreDownloadToken.create(storeId, "dir/file.txt", TOKEN_PROXY,
            Duration.ofMinutes(-1));
        assertTrue(MCRExternalStoreProxyResolver.resolveProxyDownloadUrl(TOKEN_PROXY, storeId, "dir/file.txt",
            expiredToken).isEmpty());
    }

    @Test
    public void testResolveProxyDownloadUrl_otherDownloadProxy() throws Exception {
        assertTrue(resolveForProxy(derivateId, "dir/file.txt").isEmpty());
        final MCRObjectID storeId = createStore(MCRExternalStoreTestUtils.DOWNLOAD_PROXY);
        assertTrue(resolveForProxy(storeId, "dir/file.txt").isEmpty());
        final String token = MCRExternalStoreDownloadToken.create(storeId, "dir/file.txt",
            MCRExternalStoreTestUtils.DOWNLOAD_PROXY, VALIDITY);
        assertTrue(MCRExternalStoreProxyResolver.resolveProxyDownloadUrl(MCRExternalStoreTestUtils.DOWNLOAD_PROXY,
            storeId, "dir/file.txt", token).isEmpty());
    }

    @Test
    public void testResolveProxyDownloadUrl_internalDownloadProxy() {
        final String token = MCRExternalStoreDownloadToken.create(derivateId, "dir/file.txt", VALIDITY);
        assertTrue(MCRExternalStoreProxyResolver.resolveProxyDownloadUrl(MCRExternalStoreDownloadProxies.INTERNAL,
            derivateId, "dir/file.txt", token).isEmpty());
    }

    @Test
    public void testResolveProxyDownloadUrl_otherEndpoint() throws Exception {
        final MCRObjectID storeId = createStore(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY);
        MCRConfiguration2.set(TOKEN_PROXY_PREFIX + "Endpoint", "https://download.example.org");
        assertTrue(resolveForProxy(storeId, "dir/file.txt").isEmpty());
        MCRConfiguration2.set(TOKEN_PROXY_PREFIX + "Endpoint", "https://download.exampl");
        assertTrue(resolveForProxy(storeId, "dir/file.txt").isEmpty());
        MCRConfiguration2.set(TOKEN_PROXY_PREFIX + "Endpoint", MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY_ENDPOINT
            + "/");
        assertTrue(resolveForProxy(storeId, "dir/file.txt").isPresent());
    }

    @Test
    public void testResolveProxyDownloadUrl_withoutDownloadToken() throws Exception {
        final MCRObjectID storeId = createStore(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY);
        MCRConfiguration2.set(TOKEN_PROXY_PREFIX + "DownloadToken", "false");
        assertTrue(resolveForProxy(storeId, "dir/file.txt").isEmpty());
    }

    @Test
    public void testResolveProxyDownloadUrl_notDownloadable() throws Exception {
        final MCRObjectID storeId = createStore(MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY);
        assertTrue(resolveForProxy(storeId, "missing.txt").isEmpty());
        assertTrue(resolveForProxy(storeId, "dir").isEmpty());
        assertTrue(resolveForProxy(storeId, "data.zip/entry.txt").isEmpty());
        assertTrue(resolveForProxy(storeId, "large.bin").isEmpty());
    }

    private static Optional<URL> resolveForProxy(MCRObjectID storeId, String path) {
        return MCRExternalStoreProxyResolver.resolveProxyDownloadUrl(TOKEN_PROXY, storeId, path,
            MCRExternalStoreDownloadToken.create(storeId, path, TOKEN_PROXY, VALIDITY));
    }

    private static Optional<URL> resolve(MCRObjectID storeId, String path) {
        return MCRExternalStoreProxyResolver.resolveDownloadUrl(storeId, path,
            "token=" + MCRExternalStoreDownloadToken.create(storeId, path, VALIDITY));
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
