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
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.http.HttpRequest;
import org.apache.http.HttpResponse;
import org.apache.http.HttpVersion;
import org.apache.http.message.BasicHttpRequest;
import org.apache.http.message.BasicHttpResponse;
import org.junit.Test;
import org.mitre.dsmiley.httpproxy.ProxyServlet;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class MCRExternalStoreProxyTest {

    private static final String STATUS = "status";

    private static final Map<String, String> HEADERS = Map.of("Authorization", "Basic dXNlcjpwYXNzd29yZA==",
        "Cookie", "JSESSIONID=secret", "Range", "bytes=0-9");

    @Test
    public void testCopyRequestHeader() {
        final HttpRequest proxyRequest = new BasicHttpRequest("GET", "/bucket/file.txt");
        final MCRExternalStoreProxy proxy = new MCRExternalStoreProxy();
        final HttpServletRequest servletRequest = createRequest();
        HEADERS.keySet().forEach(name -> proxy.copyRequestHeader(servletRequest, proxyRequest, name));
        proxy.copyRequestHeader(servletRequest, proxyRequest, "authorization");
        assertNull(proxyRequest.getFirstHeader("Authorization"));
        assertNull(proxyRequest.getFirstHeader("Cookie"));
        assertEquals("bytes=0-9", proxyRequest.getFirstHeader("Range").getValue());
    }

    @Test
    public void testIpAddressIsNotForwarded() {
        assertEquals("false", new MCRExternalStoreProxy().getConfigParam(ProxyServlet.P_FORWARDEDFOR));
    }

    @Test
    public void testCopyResponseHeaders() {
        final HttpResponse proxyResponse = new BasicHttpResponse(HttpVersion.HTTP_1_1, 200, "OK");
        proxyResponse.addHeader("Content-Type", "text/html");
        proxyResponse.addHeader("Content-Disposition", "inline");
        proxyResponse.addHeader("Content-Security-Policy", "script-src *");
        proxyResponse.addHeader("ETag", "\"etag\"");
        proxyResponse.addHeader("Content-Range", "bytes 0-9/100");
        proxyResponse.addHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
        proxyResponse.addHeader("NEL", "{\"report_to\":\"default\",\"max_age\":31536000}");
        proxyResponse.addHeader("Clear-Site-Data", "\"cookies\"");
        proxyResponse.addHeader("Set-Cookie", "session=store");
        proxyResponse.addHeader("x-amz-request-id", "id");
        final Map<String, String> headers = new HashMap<>();
        new MCRExternalStoreProxy().copyResponseHeaders(proxyResponse, createRequest(), createResponse(headers));
        assertEquals("text/html", headers.get("Content-Type"));
        assertEquals("\"etag\"", headers.get("ETag"));
        assertEquals("bytes 0-9/100", headers.get("Content-Range"));
        assertNull(headers.get("Strict-Transport-Security"));
        assertNull(headers.get("NEL"));
        assertNull(headers.get("Clear-Site-Data"));
        assertNull(headers.get("Set-Cookie"));
        assertNull(headers.get("x-amz-request-id"));
        assertEquals("sandbox; default-src 'none'", headers.get("Content-Security-Policy"));
        assertEquals("nosniff", headers.get("X-Content-Type-Options"));
        assertEquals("attachment; filename*=UTF-8''f%C3%BCr%20alle.html", headers.get("Content-Disposition"));
    }

    @Test
    public void testRedirectIsNotForwarded() {
        final HttpResponse proxyResponse = new BasicHttpResponse(HttpVersion.HTTP_1_1, 302, "Found");
        proxyResponse.addHeader("Location", "https://example.org/login");
        final Map<String, String> headers = new HashMap<>();
        new MCRExternalStoreProxy().copyResponseHeaders(proxyResponse, createRequest(), createResponse(headers));
        assertNull(headers.get("Location"));
        assertEquals("502", headers.get(STATUS));
    }

    @Test
    public void testNotModifiedIsForwarded() {
        final HttpResponse proxyResponse = new BasicHttpResponse(HttpVersion.HTTP_1_1, 304, "Not Modified");
        final Map<String, String> headers = new HashMap<>();
        new MCRExternalStoreProxy().copyResponseHeaders(proxyResponse, createRequest(), createResponse(headers));
        assertNull(headers.get(STATUS));
    }

    private static HttpServletResponse createResponse(Map<String, String> headers) {
        return (HttpServletResponse) Proxy.newProxyInstance(HttpServletResponse.class.getClassLoader(),
            new Class<?>[] { HttpServletResponse.class }, (proxy, method, args) -> {
                if (method.getName().equals("addHeader") || method.getName().equals("setHeader")) {
                    headers.put((String) args[0], (String) args[1]);
                    return null;
                }
                if (method.getName().equals("setStatus")) {
                    headers.put(STATUS, String.valueOf(args[0]));
                    return null;
                }
                throw new UnsupportedOperationException(method.getName());
            });
    }

    private static HttpServletRequest createRequest() {
        return (HttpServletRequest) Proxy.newProxyInstance(HttpServletRequest.class.getClassLoader(),
            new Class<?>[] { HttpServletRequest.class }, (proxy, method, args) -> {
                if (method.getName().equals("getHeaders")) {
                    final String value = HEADERS.entrySet().stream()
                        .filter(e -> e.getKey().equalsIgnoreCase((String) args[0])).map(Map.Entry::getValue)
                        .findFirst().orElse(null);
                    return Collections.enumeration(value == null ? List.of() : List.of(value));
                }
                if (method.getName().equals("getPathInfo")) {
                    return "/mcr_derivate_00000001/dir/für alle.html";
                }
                throw new UnsupportedOperationException(method.getName());
            });
    }

}
