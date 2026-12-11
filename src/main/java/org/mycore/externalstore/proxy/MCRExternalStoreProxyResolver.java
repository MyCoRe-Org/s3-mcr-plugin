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

import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.externalstore.MCRExternalStore;
import org.mycore.externalstore.MCRExternalStoreConstants;
import org.mycore.externalstore.MCRExternalStoreDownloadProxies;
import org.mycore.externalstore.MCRExternalStoreService;
import org.mycore.externalstore.exception.MCRExternalStoreNotExistsException;
import org.mycore.externalstore.index.MCRExternalStoreInfoIndexManager;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo.FileFlag;

/**
 * Resolves the requests of the proxy servlet to download urls of the stores.
 * <p>
 * The proxy servlet only forwards downloads, which the REST API hands out: the store has to use the proxy servlet as
 * download proxy, the file has to be downloadable and the request has to carry a valid download token for the file or
 * the query of its download url. So the proxy servlet cannot be used to reach other resources of an endpoint.
 */
public final class MCRExternalStoreProxyResolver {

    private MCRExternalStoreProxyResolver() {
    }

    /**
     * Resolves a request of the proxy servlet to the url the request is forwarded to.
     * <p>
     * With download tokens, the request must carry a valid {@link MCRExternalStoreDownloadToken} for the file, the
     * download url is created here and never leaves the server. Otherwise, the request must carry the query of the
     * download url, which the REST API has handed out, e.g. the signature of a presigned url.
     *
     * @param derivateId derivate id of the store
     * @param path path of the file in the store
     * @param query query of the request
     * @return url to forward the request to or empty if the request must not be forwarded
     */
    public static Optional<URL> resolveDownloadUrl(MCRObjectID derivateId, String path, String query) {
        final Map<String, String> parameters;
        try {
            parameters = getParameters(query);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        if (MCRExternalStoreDownloadProxies.isDownloadTokenEnabled()) {
            if (!MCRExternalStoreDownloadToken.isValid(parameters.get(MCRExternalStoreDownloadToken.PARAMETER),
                derivateId, path)) {
                return Optional.empty();
            }
            return findDownloadUrl(derivateId, path);
        }
        return findDownloadUrl(derivateId, path)
            .filter(downloadUrl -> parameters.keySet().containsAll(getParameters(downloadUrl.getQuery()).keySet()))
            .flatMap(downloadUrl -> withQuery(downloadUrl, query));
    }

    private static Optional<URL> findDownloadUrl(MCRObjectID derivateId, String path) {
        final MCRExternalStore store;
        try {
            store = MCRExternalStoreService.getInstance().getStore(derivateId);
        } catch (MCRExternalStoreNotExistsException e) {
            return Optional.empty();
        }
        if (!MCRExternalStoreDownloadProxies.INTERNAL.equals(store.getDownloadProxy())) {
            return Optional.empty();
        }
        final boolean downloadable = MCRExternalStoreInfoIndexManager.getInfoIndex().findFileInfo(derivateId, path)
            .filter(MCRExternalStoreProxyResolver::isDownloadable).isPresent();
        if (!downloadable) {
            return Optional.empty();
        }
        return Optional.of(store.getStoreProvider().getDownloadUrl(path,
            MCRExternalStoreConstants.DOWNLOAD_URL_VALIDITY));
    }

    private static Optional<URL> withQuery(URL downloadUrl, String query) {
        final String origin = downloadUrl.getProtocol() + "://" + downloadUrl.getAuthority() + downloadUrl.getPath();
        try {
            return Optional.of(URI.create(query == null || query.isEmpty() ? origin : origin + "?" + query).toURL());
        } catch (IllegalArgumentException | MalformedURLException e) {
            return Optional.empty();
        }
    }

    private static boolean isDownloadable(MCRExternalStoreFileInfo fileInfo) {
        return !fileInfo.isDirectory() && !fileInfo.flags().contains(FileFlag.ARCHIVE_ENTRY)
            && fileInfo.size() != null && fileInfo.size() <= MCRExternalStoreConstants.MAX_DOWNLOAD_SIZE;
    }

    private static Map<String, String> getParameters(String query) {
        if (query == null || query.isEmpty()) {
            return Map.of();
        }
        final Map<String, String> parameters = new HashMap<>();
        Arrays.stream(query.split("&"))
            .map(parameter -> parameter.split("=", 2))
            .forEach(pair -> parameters.putIfAbsent(URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                pair.length > 1 ? URLDecoder.decode(pair[1], StandardCharsets.UTF_8) : ""));
        return parameters;
    }
}
