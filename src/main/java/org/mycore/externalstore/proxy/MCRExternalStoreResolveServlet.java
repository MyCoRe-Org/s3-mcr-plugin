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

import java.io.Serial;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.Optional;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.externalstore.MCRExternalStoreDownloadProxies;
import org.mycore.externalstore.exception.MCRExternalStoreException;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Resolves the requests of download proxies with download tokens to download urls, the servlet is mapped to
 * {@code /external-store-resolve/*}.
 * <p>
 * A download proxy, e.g. nginx with {@code auth_request}, sends a subrequest
 * {@code /{downloadProxy}/{derivateId}/{path}?token={token}} for each download request and streams the file from the
 * download url it gets. The servlet answers {@code 204} with the download url in {@value #DOWNLOAD_URL_HEADER} and
 * the content disposition in {@value #CONTENT_DISPOSITION_HEADER}, if {@link MCRExternalStoreProxyResolver} accepts
 * the request, and {@code 403} otherwise. The download url is signed only for a short time, the download proxy
 * requests it right away.
 * <p>
 * The request has to carry one of the keys of the download proxy in {@value #RESOLVE_KEY_HEADER}, because the servlet
 * hands out download urls, unless the download proxy is configured without key. An id of the request in {@code X-Request-Id} is logged for rejected and failed requests.
 */
public class MCRExternalStoreResolveServlet extends HttpServlet {

    /**
     * Header of the response with the download url.
     */
    public static final String DOWNLOAD_URL_HEADER = "X-Download-Url";

    /**
     * Header of the response with the content disposition the download proxy sets.
     */
    public static final String CONTENT_DISPOSITION_HEADER = "X-Content-Disposition";

    /**
     * Header of the request with the key of the download proxy.
     */
    public static final String RESOLVE_KEY_HEADER = "X-ExternalStore-Resolve-Key";

    private static final String REQUEST_ID_HEADER = "X-Request-Id";

    private static final Pattern REQUEST_ID_PATTERN = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    @Serial
    private static final long serialVersionUID = 1L;

    private static final Logger LOGGER = LogManager.getLogger();

    @Override
    public String getServletInfo() {
        return "Resolve servlet for external store";
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        resp.setHeader("Cache-Control", "no-store");
        final String requestId = Optional.ofNullable(req.getHeader(REQUEST_ID_HEADER))
            .filter(id -> REQUEST_ID_PATTERN.matcher(id).matches())
            .orElse(null);
        final String pathInfo = Optional.ofNullable(req.getPathInfo()).orElse("");
        final String[] pathSplit = pathInfo.split("/", 4);
        if (pathSplit.length < 4 || pathSplit[1].isEmpty() || !MCRObjectID.isValid(pathSplit[2])
            || pathSplit[3].isEmpty()) {
            reject(resp, requestId, "invalid path");
            return;
        }
        final String downloadProxy = pathSplit[1];
        if (!MCRExternalStoreDownloadProxies.isValidResolveKey(downloadProxy, req.getHeader(RESOLVE_KEY_HEADER))) {
            reject(resp, requestId, "invalid key of download proxy " + downloadProxy);
            return;
        }
        final MCRObjectID derivateId = MCRObjectID.getInstance(pathSplit[2]);
        final String path = pathSplit[3];
        final String token = req.getParameter(MCRExternalStoreDownloadToken.PARAMETER);
        final Optional<String> downloadUrl;
        try {
            downloadUrl = MCRExternalStoreProxy.inSession(
                () -> MCRExternalStoreProxyResolver.resolveProxyDownloadUrl(downloadProxy, derivateId, path, token))
                .map(MCRExternalStoreResolveServlet::toAsciiString);
        } catch (MCRExternalStoreException | IllegalArgumentException e) {
            LOGGER.error("Cannot resolve download url of {} for request {}", pathInfo, requestId, e);
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            return;
        }
        if (downloadUrl.isEmpty()) {
            reject(resp, requestId, "download of " + derivateId + "/" + path + " through " + downloadProxy);
            return;
        }
        resp.setHeader(DOWNLOAD_URL_HEADER, downloadUrl.get());
        resp.setHeader(CONTENT_DISPOSITION_HEADER, MCRExternalStoreProxy.getContentDisposition(path));
        resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    private static String toAsciiString(URL url) {
        try {
            return url.toURI().toASCIIString();
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid download url", e);
        }
    }

    private static void reject(HttpServletResponse resp, String requestId, String reason) {
        LOGGER.debug("Rejected {} for request {}", reason, requestId);
        resp.setStatus(HttpServletResponse.SC_FORBIDDEN);
    }

}
