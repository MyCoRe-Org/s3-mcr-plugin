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
import java.security.MessageDigest;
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
 * <p>
 * With {@code MCR.ExternalStore.DownloadProxy.<id>.DownloadToken=true}, a proxy gets the path of the file in the store
 * and a download token instead. It asks the resolve servlet of the plugin for the download url of each
 * request, see {@link org.mycore.externalstore.proxy.MCRExternalStoreResolveServlet}. Such a proxy needs
 * {@code MCR.ExternalStore.DownloadProxy.<id>.Endpoint} and {@code MCR.ExternalStore.DownloadProxy.<id>.ResolveKey},
 * otherwise it is not available. Only with {@code MCR.ExternalStore.DownloadProxy.<id>.ResolveKey.Required=false} it
 * is available without key.
 * <p>
 * {@code MCR.ExternalStore.DownloadProxy.<id>.Endpoint} binds a proxy to the endpoint of its stores: a download url is
 * only routed through the proxy if it starts with the endpoint, e.g. {@code https://s3.example.org}. The resolve
 * servlet hands out no other download url, so the proxy cannot be made to request other urls.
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

    private static final String DOWNLOAD_TOKEN_SUFFIX = ".DownloadToken";

    private static final String ENDPOINT_SUFFIX = ".Endpoint";

    private static final String RESOLVE_KEY_SUFFIX = ".ResolveKey";

    private static final String RESOLVE_KEY_REQUIRED_SUFFIX = ".ResolveKey.Required";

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
            .filter(id -> !isDownloadTokenEnabled(id) || (hasEndpoint(id) && hasResolveKeyOrNoneRequired(id)))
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
     * A proxy with download tokens gets the path of the file in the store and a download token, see
     * {@link #getTokenDownloadUrl(String, MCRObjectID, String)}. Otherwise the proxy servlet gets the path of the file
     * and the query of the download url, further proxies get the path and query of the download url, which they
     * forward to the endpoint of the store.
     *
     * @param id id of the download proxy
     * @param derivateId derivate id of the store
     * @param path path of the file in the store
     * @param downloadUrl download url of the file
     * @return download url routed through the download proxy or empty if the download proxy is not available or the
     * download url does not start with its endpoint
     */
    public static Optional<String> getDownloadUrl(String id, MCRObjectID derivateId, String path, URL downloadUrl) {
        if (!isAvailable(id) || !isAllowedDownloadUrl(id, downloadUrl)) {
            return Optional.empty();
        }
        if (isDownloadTokenEnabled(id)) {
            return getTokenDownloadUrl(id, derivateId, path);
        }
        if (INTERNAL.equals(id)) {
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
     * Checks if a download proxy gets download tokens instead of the query of the download urls.
     *
     * @param id id of the download proxy
     * @return true if download tokens are enabled for the download proxy
     */
    public static boolean isDownloadTokenEnabled(String id) {
        if (INTERNAL.equals(id)) {
            return isDownloadTokenEnabled();
        }
        if (id == null || CUSTOM.equals(id)) {
            return false;
        }
        return MCRConfiguration2.getBoolean(PROPERTY_PREFIX + id + DOWNLOAD_TOKEN_SUFFIX).orElse(false);
    }

    /**
     * Checks if a download proxy asks the resolve servlet for the download urls: it is available, it is not
     * the proxy servlet and it gets download tokens.
     *
     * @param id id of the download proxy
     * @return true if the download proxy uses the resolve servlet
     */
    public static boolean isResolveEnabled(String id) {
        return !INTERNAL.equals(id) && isDownloadTokenEnabled(id) && isAvailable(id);
    }

    /**
     * Checks if a download proxy is bound to an endpoint by {@code MCR.ExternalStore.DownloadProxy.<id>.Endpoint}.
     *
     * @param id id of the download proxy
     * @return true if the download proxy is bound to an endpoint
     */
    public static boolean hasEndpoint(String id) {
        return getEndpoint(id).isPresent();
    }

    /**
     * Checks if a download url may be routed through a download proxy: the download proxy has no endpoint, or the
     * download url starts with it.
     *
     * @param id id of the download proxy
     * @param downloadUrl download url
     * @return true if the download url may be routed through the download proxy
     */
    public static boolean isAllowedDownloadUrl(String id, URL downloadUrl) {
        return getEndpoint(id).map(endpoint -> downloadUrl.toString().startsWith(endpoint + "/")).orElse(true);
    }

    /**
     * Checks the key a download proxy sends to the resolve servlet. It is valid if it is one of the keys of
     * {@code MCR.ExternalStore.DownloadProxy.<id>.ResolveKey}, separated by comma. Without keys, no key is valid,
     * unless {@code MCR.ExternalStore.DownloadProxy.<id>.ResolveKey.Required=false}, then any request is valid.
     *
     * @param id id of the download proxy
     * @param key key sent by the download proxy or null
     * @return true if the key is valid
     */
    public static boolean isValidResolveKey(String id, String key) {
        final List<String> keys = getResolveKeys(id);
        if (keys.isEmpty()) {
            return !isResolveKeyRequired(id);
        }
        if (key == null) {
            return false;
        }
        final byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
        boolean valid = false;
        for (String configuredKey : keys) {
            valid |= MessageDigest.isEqual(configuredKey.getBytes(StandardCharsets.UTF_8), keyBytes);
        }
        return valid;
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
        return getTokenDownloadUrl(INTERNAL, derivateId, path);
    }

    /**
     * Returns the download url of a file routed through a download proxy with a download token.
     * <p>
     * The url carries a short-lived token for the file and the download proxy instead of the signed download url of
     * the store, so neither the endpoint nor the credentials or signature of the store are handed out.
     *
     * @param id id of the download proxy
     * @param derivateId derivate id of the store
     * @param path path of the file in the store
     * @return download url routed through the download proxy or empty if it has no url
     */
    public static Optional<String> getTokenDownloadUrl(String id, MCRObjectID derivateId, String path) {
        final Optional<String> proxyUrl = INTERNAL.equals(id) ? getServletUrl() : getTokenProxyUrl(id);
        return proxyUrl.map(url -> url + "/" + derivateId + "/" + encodePath(path) + "?"
            + MCRExternalStoreDownloadToken.PARAMETER + "=" + MCRExternalStoreDownloadToken.create(derivateId, path,
                id, MCRExternalStoreConstants.DOWNLOAD_URL_VALIDITY));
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

    private static boolean hasResolveKeyOrNoneRequired(String id) {
        return !isResolveKeyRequired(id) || !getResolveKeys(id).isEmpty();
    }

    private static boolean isResolveKeyRequired(String id) {
        return MCRConfiguration2.getBoolean(PROPERTY_PREFIX + id + RESOLVE_KEY_REQUIRED_SUFFIX).orElse(true);
    }

    private static List<String> getResolveKeys(String id) {
        return MCRConfiguration2.getString(PROPERTY_PREFIX + id + RESOLVE_KEY_SUFFIX).stream()
            .flatMap(MCRConfiguration2::splitValue)
            .filter(key -> !key.isEmpty())
            .toList();
    }

    private static Optional<String> getTokenProxyUrl(String id) {
        return MCRConfiguration2.getString(PROPERTY_PREFIX + id + URL_SUFFIX)
            .map(MCRExternalStoreDownloadProxies::stripTrailingSlash);
    }

    private static Optional<String> getEndpoint(String id) {
        if (id == null || INTERNAL.equals(id) || CUSTOM.equals(id)) {
            return Optional.empty();
        }
        return MCRConfiguration2.getString(PROPERTY_PREFIX + id + ENDPOINT_SUFFIX)
            .map(MCRExternalStoreDownloadProxies::stripTrailingSlash)
            .filter(endpoint -> !endpoint.isEmpty());
    }

    private static Optional<String> getServletUrl() {
        if (MCRConfiguration2.getBoolean(SERVLET_PREFIX + "Disabled").orElse(true)) {
            return Optional.empty();
        }
        return MCRConfiguration2.getString(SERVLET_PREFIX + "Url");
    }


    private static String stripTrailingSlash(String url) {
        int end = url.length();
        while (end > 0 && url.charAt(end - 1) == '/') {
            end--;
        }
        return url.substring(0, end);
    }

}
