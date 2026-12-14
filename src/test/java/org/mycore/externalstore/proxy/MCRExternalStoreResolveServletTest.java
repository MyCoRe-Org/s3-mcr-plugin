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
import static org.junit.Assert.assertNull;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;
import org.mycore.common.MCRStoreTestCase;
import org.mycore.common.config.MCRConfiguration2;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.externalstore.MCRExternalStoreTestUtils;
import org.mycore.externalstore.index.MCRExternalStoreInfoIndexManager;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo;
import org.mycore.externalstore.rest.MCRExternalStoreTestProvider;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class MCRExternalStoreResolveServletTest extends MCRStoreTestCase {

    private static final String STATUS = "status";

    private static final String TOKEN_PROXY = MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY;

    private static final String KEY_PROPERTY = "MCR.ExternalStore.DownloadProxy." + TOKEN_PROXY + ".ResolveKey";

    private static final String PATH = "dir/für alle.txt";

    private MCRObjectID storeId;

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
        MCRExternalStoreTestUtils.initJWTSecret();
        MCRExternalStoreTestUtils.createStoreTypeCategory();
        final MCRObjectID objectId = MCRExternalStoreTestUtils.createObject();
        storeId = MCRExternalStoreTestUtils.createStore(objectId, TOKEN_PROXY);
        final MCRExternalStoreFileInfo file = new MCRExternalStoreFileInfo.Builder("für alle.txt", "dir").size(10L)
            .checksum("checksum").lastModified(new Date()).build();
        MCRExternalStoreInfoIndexManager.getInfoIndex().addFileInfos(storeId, List.of(file));
    }

    @Test
    public void testDoGet() throws Exception {
        final Map<String, String> headers = resolve("/" + TOKEN_PROXY + "/" + storeId + "/" + PATH, createToken(),
            MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY_KEY);
        assertEquals("204", headers.get(STATUS));
        assertEquals(MCRExternalStoreTestProvider.DOWNLOAD_URL + "dir/f%C3%BCr%20alle.txt"
            + MCRExternalStoreTestProvider.DOWNLOAD_URL_QUERY,
            headers.get(MCRExternalStoreResolveServlet.DOWNLOAD_URL_HEADER));
        assertEquals("attachment; filename*=UTF-8''f%C3%BCr%20alle.txt",
            headers.get(MCRExternalStoreResolveServlet.CONTENT_DISPOSITION_HEADER));
        assertEquals("no-store", headers.get("Cache-Control"));
    }

    @Test
    public void testDoGet_withoutConfiguredKey() throws Exception {
        MCRConfiguration2.set(KEY_PROPERTY, "");
        assertRejected(resolve("/" + TOKEN_PROXY + "/" + storeId + "/" + PATH, createToken(), null));
        assertRejected(resolve("/" + TOKEN_PROXY + "/" + storeId + "/" + PATH, createToken(), ""));
        MCRConfiguration2.set(KEY_PROPERTY + ".Required", "false");
        assertEquals("204", resolve("/" + TOKEN_PROXY + "/" + storeId + "/" + PATH, createToken(), null).get(STATUS));
    }

    @Test
    public void testDoGet_otherKey() throws Exception {
        assertEquals("204", resolve("/" + TOKEN_PROXY + "/" + storeId + "/" + PATH, createToken(), "old-key").get(STATUS));
        assertRejected(resolve("/" + TOKEN_PROXY + "/" + storeId + "/" + PATH, createToken(), "wrong-key"));
        assertRejected(resolve("/" + TOKEN_PROXY + "/" + storeId + "/" + PATH, createToken(), null));
    }

    @Test
    public void testDoGet_invalidToken() throws Exception {
        assertRejected(resolve("/" + TOKEN_PROXY + "/" + storeId + "/" + PATH, null,
            MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY_KEY));
        assertRejected(resolve("/" + TOKEN_PROXY + "/" + storeId + "/" + PATH,
            MCRExternalStoreDownloadToken.create(storeId, PATH, Duration.ofMinutes(5)),
            MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY_KEY));
    }

    @Test
    public void testDoGet_invalidPath() throws Exception {
        assertRejected(resolve("/" + TOKEN_PROXY + "/" + storeId, createToken(),
            MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY_KEY));
        assertRejected(resolve("/" + TOKEN_PROXY + "/invalid/" + PATH, createToken(),
            MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY_KEY));
        assertRejected(resolve("//" + storeId + "/" + PATH, createToken(),
            MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY_KEY));
        assertRejected(resolve(null, createToken(), MCRExternalStoreTestUtils.TOKEN_DOWNLOAD_PROXY_KEY));
    }

    @Test
    public void testDoGet_otherDownloadProxy() throws Exception {
        final String token = MCRExternalStoreDownloadToken.create(storeId, PATH,
            MCRExternalStoreTestUtils.DOWNLOAD_PROXY, Duration.ofMinutes(5));
        assertRejected(resolve("/" + MCRExternalStoreTestUtils.DOWNLOAD_PROXY + "/" + storeId + "/" + PATH, token,
            null));
    }

    private String createToken() {
        return MCRExternalStoreDownloadToken.create(storeId, PATH, TOKEN_PROXY, Duration.ofMinutes(5));
    }

    private static void assertRejected(Map<String, String> headers) {
        assertEquals("403", headers.get(STATUS));
        assertNull(headers.get(MCRExternalStoreResolveServlet.DOWNLOAD_URL_HEADER));
    }

    private Map<String, String> resolve(String pathInfo, String token, String key) throws Exception {
        final Map<String, String> headers = new HashMap<>();
        endTransaction();
        try {
            new MCRExternalStoreResolveServlet().doGet(createRequest(pathInfo, token, key), createResponse(headers));
        } finally {
            beginTransaction();
        }
        return headers;
    }

    private static HttpServletRequest createRequest(String pathInfo, String token, String key) {
        return (HttpServletRequest) Proxy.newProxyInstance(HttpServletRequest.class.getClassLoader(),
            new Class<?>[] { HttpServletRequest.class }, (proxy, method, args) -> switch (method.getName()) {
                case "getPathInfo" -> pathInfo;
                case "getParameter" -> MCRExternalStoreDownloadToken.PARAMETER.equals(args[0]) ? token : null;
                case "getHeader" -> MCRExternalStoreResolveServlet.RESOLVE_KEY_HEADER.equals(args[0]) ? key : null;
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }

    private static HttpServletResponse createResponse(Map<String, String> headers) {
        return (HttpServletResponse) Proxy.newProxyInstance(HttpServletResponse.class.getClassLoader(),
            new Class<?>[] { HttpServletResponse.class }, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "setHeader" -> headers.put((String) args[0], (String) args[1]);
                    case "setStatus" -> headers.put(STATUS, String.valueOf(args[0]));
                    default -> throw new UnsupportedOperationException(method.getName());
                }
                return null;
            });
    }

}
