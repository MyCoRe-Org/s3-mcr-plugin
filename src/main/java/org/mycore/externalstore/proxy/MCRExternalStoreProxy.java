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

import java.io.IOException;
import java.io.Serial;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.apache.http.Header;
import org.apache.http.HttpRequest;
import org.apache.http.HttpResponse;
import org.apache.http.HttpStatus;
import org.apache.http.client.utils.URIUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.mitre.dsmiley.httpproxy.ProxyServlet;
import org.mycore.common.MCRSession;
import org.mycore.common.MCRSessionMgr;
import org.mycore.common.MCRTransactionManager;
import org.mycore.common.config.MCRConfiguration2;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.externalstore.exception.MCRExternalStoreException;

import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.UnavailableException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Proxy servlet for external store.
 * <p>
 * A request {@code /{derivateId}/{path}?{query}} is forwarded to the download url of the file, if
 * {@link MCRExternalStoreProxyResolver} accepts it. Only {@code GET} is forwarded, because download urls are signed
 * for it. Credentials of the client for the application and the ip address of the client are not forwarded.
 * <p>
 * The response is served from the origin of the application, so it is always a sandboxed attachment and its content
 * type is not sniffed. Content of a store cannot run scripts in the context of the application. Only response
 * headers describing the content are forwarded, a store cannot set headers like {@code Strict-Transport-Security}
 * or {@code Set-Cookie} for the application. Redirects of the store are not forwarded, the application must not
 * redirect to targets chosen by a store.
 */
public class MCRExternalStoreProxy extends ProxyServlet {

    @Serial
    private static final long serialVersionUID = 1L;

    private static final Logger LOGGER = LogManager.getLogger();

    private static final String ATTR_TARGET_PATH = MCRExternalStoreProxy.class.getSimpleName() + ".targetPath";

    private static final Set<String> BLOCKED_REQUEST_HEADERS = Set.of("authorization", "cookie");

    private static final Set<String> ALLOWED_RESPONSE_HEADERS = Set.of("accept-ranges", "cache-control",
        "content-encoding", "content-length", "content-range", "content-type", "etag", "expires", "last-modified");

    private static final String CONTENT_SECURITY_POLICY = "sandbox; default-src 'none'";

    @Override
    public String getServletInfo() {
        return "Proxy servlet for external store";
    }

    @Override
    public void init(ServletConfig config) throws ServletException {
        final boolean disabled
            = MCRConfiguration2.getBoolean("MCR.ExternalStore.ProxyServlet.Disabled").orElseThrow();
        if (disabled) {
            throw new UnavailableException("ProxyServlet is disabled in configuration");
        }
        super.init(config);
    }

    @Override
    protected String getConfigParam(String key) {
        if (P_FORWARDEDFOR.equals(key)) {
            return Boolean.FALSE.toString();
        }
        return super.getConfigParam(key);
    }

    @Override
    protected void initTarget() throws ServletException {
        // Nothing to do
    }

    @Override
    protected void service(HttpServletRequest servletRequest, HttpServletResponse servletResponse)
        throws ServletException, IOException {
        if (!"GET".equals(servletRequest.getMethod())) {
            servletResponse.setHeader("Allow", "GET");
            servletResponse.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            return;
        }
        final String pathInfo = Optional.ofNullable(servletRequest.getPathInfo()).orElse("");
        final String[] pathSplit = pathInfo.split("/", 3);
        if (pathSplit.length < 3 || !MCRObjectID.isValid(pathSplit[1]) || pathSplit[2].isEmpty()) {
            servletResponse.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }
        final Optional<URL> downloadUrl;
        try {
            downloadUrl = resolveDownloadUrl(MCRObjectID.getInstance(pathSplit[1]), pathSplit[2],
                servletRequest.getParameterMap().keySet());
        } catch (MCRExternalStoreException e) {
            LOGGER.error("Cannot resolve download url of {}", pathInfo, e);
            servletResponse.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            return;
        }
        if (downloadUrl.isEmpty()) {
            servletResponse.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        final String target = downloadUrl.get().getProtocol() + "://" + downloadUrl.get().getAuthority();
        servletRequest.setAttribute(ATTR_TARGET_URI, target);
        servletRequest.setAttribute(ATTR_TARGET_HOST, URIUtils.extractHost(URI.create(target)));
        servletRequest.setAttribute(ATTR_TARGET_PATH, downloadUrl.get().getPath());
        super.service(servletRequest, servletResponse);
    }

    private static Optional<URL> resolveDownloadUrl(MCRObjectID derivateId, String path, Set<String> parameterNames) {
        MCRSessionMgr.unlock();
        final MCRSession session = MCRSessionMgr.getCurrentSession();
        try {
            MCRTransactionManager.beginTransactions();
            try {
                return MCRExternalStoreProxyResolver.resolveDownloadUrl(derivateId, path, parameterNames);
            } finally {
                MCRTransactionManager.rollbackTransactions();
            }
        } finally {
            MCRSessionMgr.releaseCurrentSession();
            session.close();
        }
    }

    @Override
    protected String rewriteUrlFromRequest(HttpServletRequest servletRequest) {
        final String query = servletRequest.getQueryString();
        return getTargetUri(servletRequest) + servletRequest.getAttribute(ATTR_TARGET_PATH)
            + (query == null ? "" : "?" + query);
    }

    @Override
    protected void copyRequestHeader(HttpServletRequest servletRequest, HttpRequest proxyRequest,
        String headerName) {
        if (BLOCKED_REQUEST_HEADERS.contains(headerName.toLowerCase(Locale.ROOT))) {
            return;
        }
        super.copyRequestHeader(servletRequest, proxyRequest, headerName);
    }

    @Override
    protected void copyResponseHeaders(HttpResponse proxyResponse, HttpServletRequest servletRequest,
        HttpServletResponse servletResponse) {
        if (isRedirect(proxyResponse.getStatusLine().getStatusCode())) {
            LOGGER.warn("Store redirected download of {}", servletRequest::getPathInfo);
            servletResponse.setStatus(HttpServletResponse.SC_BAD_GATEWAY);
        }
        super.copyResponseHeaders(proxyResponse, servletRequest, servletResponse);
        servletResponse.setHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY);
        servletResponse.setHeader("X-Content-Type-Options", "nosniff");
        servletResponse.setHeader("Content-Disposition", getContentDisposition(servletRequest.getPathInfo()));
    }

    @Override
    protected void copyResponseHeader(HttpServletRequest servletRequest, HttpServletResponse servletResponse,
        Header header) {
        if (!ALLOWED_RESPONSE_HEADERS.contains(header.getName().toLowerCase(Locale.ROOT))) {
            return;
        }
        super.copyResponseHeader(servletRequest, servletResponse, header);
    }

    private static boolean isRedirect(int statusCode) {
        return statusCode >= HttpStatus.SC_MULTIPLE_CHOICES && statusCode < HttpStatus.SC_BAD_REQUEST
            && statusCode != HttpStatus.SC_NOT_MODIFIED;
    }

    private static String getContentDisposition(String pathInfo) {
        final String fileName = pathInfo.substring(pathInfo.lastIndexOf('/') + 1);
        return "attachment; filename*=UTF-8''" + URLEncoder.encode(fileName, StandardCharsets.UTF_8)
            .replace("+", "%20");
    }
}
