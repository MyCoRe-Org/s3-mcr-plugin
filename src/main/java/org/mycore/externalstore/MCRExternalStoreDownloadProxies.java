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

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.mycore.common.config.MCRConfiguration2;
import org.mycore.datamodel.metadata.MCRObjectID;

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
     * Returns the url of a download proxy for a store.
     *
     * @param id id of the download proxy
     * @param derivateId derivate id of the store
     * @return url of the download proxy or empty if the download proxy is not available
     */
    public static Optional<String> getUrl(String id, MCRObjectID derivateId) {
        if (!isAvailable(id)) {
            return Optional.empty();
        }
        if (INTERNAL.equals(id)) {
            return getServletUrl().map(url -> url + "/" + derivateId);
        }
        return MCRConfiguration2.getString(PROPERTY_PREFIX + id + URL_SUFFIX);
    }

    private static Optional<String> getServletUrl() {
        if (MCRConfiguration2.getBoolean(SERVLET_PREFIX + "Disabled").orElse(true)) {
            return Optional.empty();
        }
        return MCRConfiguration2.getString(SERVLET_PREFIX + "Url");
    }

}
