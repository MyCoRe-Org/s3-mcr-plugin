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

import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.mycore.common.config.MCRConfiguration2;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.externalstore.proxy.MCRExternalStoreDownloadToken;

/**
 * Provides the download proxies configured by the application, a store can only use one of them.
 * <p>
 * The proxy servlet of the plugin is available as {@link #INTERNAL} if it is enabled. Further proxies are configured
 * by {@code MCR.ExternalStore.DownloadProxy.<id>.Url}, they have to forward the path and query of a download url to
 * the endpoint of the store. A proxy has to be trusted, because it serves the files.
 */
public final class MCRExternalStoreDownloadProxies {

    /**
     * Id of the proxy servlet of the plugin.
     */
    public static final String INTERNAL = "internal";

    /**
     * Id of an individual proxy url of a store, which was set before the proxies were configured by the application.
     * It is still used, but cannot be set anymore.
     */
    public static final String CUSTOM = "custom";

    private static final String PROPERTY_PREFIX = MCRExternalStoreConstants.PROPERTY_PREFIX + "DownloadProxy.";

    private static final String URL_SUFFIX = ".Url";

    private static final String SERVLET_PREFIX = MCRExternalStoreConstants.PROPERTY_PREFIX + "ProxyServlet.";

    private MCRExternalStoreDownloadProxies() {
    }

    /**
     * Lists the ids of the available download proxies.
     *
     * @return list of ids
     */
    public static List<String> listIds() {
        final List<String> ids = new ArrayList<>();
        if (getServletUrl().isPresent()) {
            ids.add(INTERNAL);
        }
        MCRConfiguration2.getSubPropertiesMap(PROPERTY_PREFIX).keySet().stream()
            .filter(key -> key.endsWith(URL_SUFFIX))
            .map(key -> key.substring(0, key.length() - URL_SUFFIX.length()))
            .filter(id -> !id.isEmpty() && !id.contains(".") && !INTERNAL.equals(id) && !CUSTOM.equals(id))
            .filter(id -> MCRConfiguration2.getString(PROPERTY_PREFIX + id + URL_SUFFIX).isPresent())
            .sorted()
            .forEach(ids::add);
        return ids;
    }

    /**
     * Checks if a download proxy is available.
     *
     * @param id id of the download proxy
     * @return true if the download proxy is available
     */
    public static boolean isAvailable(String id) {
        return listIds().contains(id);
    }

    /**
     * Returns the download url of a file routed through a download proxy.
     * <p>
     * The proxy servlet gets the path of the file in the store and a download token, see
     * {@link #getInternalDownloadUrl(MCRObjectID, String)}, or the query of the download url. Further proxies get the
     * path and query of the download url, which they forward to the endpoint of the store.
     *
     * @param id id of the download proxy
     * @param derivateId derivate id of the store
     * @param path path of the file in the store
     * @param downloadUrl download url of the file
     * @return download url routed through the download proxy or empty if the download proxy is not available
     */
    public static Optional<String> getDownloadUrl(String id, MCRObjectID derivateId, String path, URL downloadUrl) {
        if (!isAvailable(id)) {
            return Optional.empty();
        }
        if (INTERNAL.equals(id)) {
            if (isDownloadTokenEnabled()) {
                return getInternalDownloadUrl(derivateId, path);
            }
            return getServletUrl().map(url -> url + "/" + derivateId + "/" + encodePath(path) + getQuery(downloadUrl));
        }
        return MCRConfiguration2.getString(PROPERTY_PREFIX + id + URL_SUFFIX)
            .map(url -> getProxyDownloadUrl(url, downloadUrl));
    }

    /**
     * Checks if the proxy servlet gets download tokens instead of the query of the download urls.
     *
     * @return true if download tokens are enabled
     */
    public static boolean isDownloadTokenEnabled() {
        return MCRConfiguration2.getBoolean(SERVLET_PREFIX + "DownloadToken").orElse(false);
    }

    /**
     * Returns the download url of a file routed through the proxy servlet with a download token.
     * <p>
     * The url carries a short-lived token for the file instead of the signed download url of the store, so neither
     * the endpoint nor the credentials or signature of the store are handed out.
     *
     * @param derivateId derivate id of the store
     * @param path path of the file in the store
     * @return download url routed through the proxy servlet or empty if the proxy servlet is not available
     */
    public static Optional<String> getInternalDownloadUrl(MCRObjectID derivateId, String path) {
        return getServletUrl().map(url -> url + "/" + derivateId + "/" + encodePath(path) + "?"
            + MCRExternalStoreDownloadToken.PARAMETER + "=" + MCRExternalStoreDownloadToken.create(derivateId, path,
                MCRExternalStoreConstants.DOWNLOAD_URL_VALIDITY));
    }

    /**
     * Returns a download url routed through a proxy, which forwards the path and query of the download url to the
     * endpoint of the store.
     *
     * @param proxyUrl url of the proxy
     * @param downloadUrl download url
     * @return download url routed through the proxy
     */
    public static String getProxyDownloadUrl(String proxyUrl, URL downloadUrl) {
        return proxyUrl + downloadUrl.getPath() + getQuery(downloadUrl);
    }

    private static String getQuery(URL downloadUrl) {
        return downloadUrl.getQuery() == null ? "" : "?" + downloadUrl.getQuery();
    }

    private static String encodePath(String path) {
        return Arrays.stream(path.split("/", -1))
            .map(segment -> URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20"))
            .collect(Collectors.joining("/"));
    }

    private static Optional<String> getServletUrl() {
        if (MCRConfiguration2.getBoolean(SERVLET_PREFIX + "Disabled").orElse(true)) {
            return Optional.empty();
        }
        return MCRConfiguration2.getString(SERVLET_PREFIX + "Url");
    }

}
