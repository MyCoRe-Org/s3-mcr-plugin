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

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.SeekableByteChannel;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.mycore.externalstore.model.MCRExternalStoreFileInfo;

/**
 * An external store offers functionalities for reading content or providing files.
 */
public class MCRExternalStore {

    /**
     * Store type settings key, the value is the type of the store provider. Stores, which were created before the
     * type was part of the settings, have the type in the category of their derivate type.
     */
    public static final String TYPE = "type";

    /**
     * Download proxy settings key, the value is the id of a download proxy of
     * {@link MCRExternalStoreDownloadProxies}.
     */
    public static final String DOWNLOAD_PROXY = "downloadProxy";

    /**
     * Use download proxy settings key of stores, which were created before the download proxies were configured by
     * the application.
     */
    public static final String USE_DOWNLOAD_PROXY = "useDownloadProxy";

    /**
     * Custom download proxy url settings key of stores, which were created before the download proxies were
     * configured by the application.
     */
    public static final String CUSTOM_DOWNLOAD_PROXY_URL = "customDownloadProxyUrl";

    private static final Set<String> DOWNLOAD_PROXY_SETTINGS
        = Set.of(DOWNLOAD_PROXY, USE_DOWNLOAD_PROXY, CUSTOM_DOWNLOAD_PROXY_URL);

    private final String storeType;

    private final Map<String, String> storeSettings;

    private volatile MCRExternalStoreProvider storeProvider;

    /**
     * Constructs external store with store type and store settings.
     *
     * @param storeType store type
     * @param storeSettings store settings including provider settings
     */
    public MCRExternalStore(String storeType, Map<String, String> storeSettings) {
        this.storeType = storeType;
        this.storeSettings = storeSettings;
    }

    /**
     * Returns the store type.
     *
     * @return store type
     */
    public String getStoreType() {
        return storeType;
    }

    /**
     * Returns the store settings.
     *
     * @return store settings
     */
    public Map<String, String> getStoreSettings() {
        return storeSettings;
    }

    /**
     * Returns the {@link MCRExternalStoreProvider}.
     *
     * @return store provider
     */
    public MCRExternalStoreProvider getStoreProvider() {
        if (storeProvider == null) {
            synchronized (this) {
                if (storeProvider == null) {
                    storeProvider = MCRExternalStoreProviderFactory.createStoreProvider(storeType, storeSettings);
                }
            }
        }
        return storeProvider;
    }

    /**
     * Returns a list over {@link MCRExternalStoreFileInfo} elements for given path.
     *
     * @param path path
     * @return list over file info elements
     * @throws IOException if an I/O error occurs
     */
    public List<MCRExternalStoreFileInfo> listFileInfos(String path) throws IOException {
        return getStoreProvider().listFileInfos(path);
    }

    /**
     * Returns {@link MCRExternalStoreFileInfo} for given path.
     *
     * @param path path
     * @return file info
     * @throws IOException if an I/O error occurs
     */
    public MCRExternalStoreFileInfo getFileInfo(String path) throws IOException {
        return getStoreProvider().getFileInfo(path);
    }

    /**
     * Opens and returns {@link InputStream} for given path.
     *
     * @param path path
     * @return input stream
     * @throws IOException if an I/O error occurs
     */
    public InputStream newInputStream(String path) throws IOException {
        ensureFileIsNoDirectory(path);
        return getStoreProvider().newInputStream(path);
    }

    /**
     * Opens and returns {@link SeekableByteChannel} for given path.
     *
     * @param path path
     * @return input stream
     * @throws IOException if an I/O error occurs
     */
    public SeekableByteChannel newByteChannel(String path) throws IOException {
        ensureFileIsNoDirectory(path);
        return getStoreProvider().newByteChannel(path);
    }

    /**
     * Returns the id of the download proxy of the store.
     * <p>
     * A store which was created before the download proxies were configured by the application uses
     * {@link MCRExternalStoreDownloadProxies#INTERNAL} or, with an individual url,
     * {@link MCRExternalStoreDownloadProxies#CUSTOM}.
     *
     * @return id of the download proxy or null if downloads are not proxied
     */
    public String getDownloadProxy() {
        if (storeSettings.containsKey(DOWNLOAD_PROXY)) {
            return storeSettings.get(DOWNLOAD_PROXY);
        }
        if (!Boolean.parseBoolean(storeSettings.get(USE_DOWNLOAD_PROXY))) {
            return null;
        }
        final String customUrl = getCustomDownloadProxyUrl();
        return customUrl == null || customUrl.isBlank() ? MCRExternalStoreDownloadProxies.INTERNAL
            : MCRExternalStoreDownloadProxies.CUSTOM;
    }

    /**
     * Returns the individual download proxy url of a store, which was created before the download proxies were
     * configured by the application.
     *
     * @return individual download proxy url or null
     */
    public String getCustomDownloadProxyUrl() {
        return storeSettings.get(CUSTOM_DOWNLOAD_PROXY_URL);
    }

    /**
     * Checks if a settings key belongs to the download proxy, which is not part of the connection to the store.
     *
     * @param key settings key
     * @return true if the key belongs to the download proxy
     */
    public static boolean isDownloadProxySetting(String key) {
        return DOWNLOAD_PROXY_SETTINGS.contains(key);
    }

    /**
     * Checks if a settings key is managed by the application and is not part of the connection to the store.
     *
     * @param key settings key
     * @return true if the key is managed by the application
     */
    public static boolean isInternalSetting(String key) {
        return TYPE.equals(key) || isDownloadProxySetting(key);
    }

    private void ensureFileIsNoDirectory(String path) throws IOException {
        final MCRExternalStoreFileInfo fileInfo = getStoreProvider().getFileInfo(path);
        if (fileInfo.isDirectory()) {
            throw new IOException("Object is a directory");
        }
    }
}
