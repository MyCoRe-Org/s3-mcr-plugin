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
package org.mycore.externalstore.rest;

import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.NoSuchFileException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.mycore.externalstore.MCRExternalStoreProvider;
import org.mycore.externalstore.exception.MCRExternalStoreUnavailableException;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo;

/**
 * Store provider for tests, which keeps the files of all stores in memory and does not connect to a store.
 */
public class MCRExternalStoreTestProvider implements MCRExternalStoreProvider {

    /**
     * Required setting.
     */
    public static final String BUCKET = "bucket";

    /**
     * Setting to simulate a store which is not available.
     */
    public static final String UNAVAILABLE = "unavailable";

    /**
     * Base of the download urls.
     */
    public static final String DOWNLOAD_URL = "https://download.example/";

    public static final String DOWNLOAD_URL_QUERY = "?signature=test";

    public static final String UNSIGNED_BUCKET = "unsigned";

    private static final Map<String, MCRExternalStoreFileInfo> FILES = new ConcurrentHashMap<>();

    private Map<String, String> settings;

    /**
     * Adds a file to the store content.
     *
     * @param path path of the file
     * @param fileInfo file info as it is in the store
     */
    public static void putFile(String path, MCRExternalStoreFileInfo fileInfo) {
        FILES.put(path, fileInfo);
    }

    /**
     * Removes all files of the store content.
     */
    public static void clearFiles() {
        FILES.clear();
    }

    @Override
    public void init(Map<String, String> settingsMap) {
        if (!settingsMap.containsKey(BUCKET)) {
            throw new IllegalArgumentException("Missing required setting: " + BUCKET);
        }
        settings = settingsMap;
    }

    @Override
    public SeekableByteChannel newByteChannel(String path) {
        throw new UnsupportedOperationException();
    }

    @Override
    public InputStream newInputStream(String path) {
        throw new UnsupportedOperationException();
    }

    @Override
    public MCRExternalStoreFileInfo getFileInfo(String path) throws NoSuchFileException {
        final MCRExternalStoreFileInfo fileInfo = FILES.get(path);
        if (fileInfo == null) {
            throw new NoSuchFileException(path);
        }
        return fileInfo;
    }

    @Override
    public List<MCRExternalStoreFileInfo> listFileInfos(String path) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<MCRExternalStoreFileInfo> listFileInfosRecursive(String path) {
        return new ArrayList<>(FILES.values());
    }

    @Override
    public URL getDownloadUrl(String path, Duration validity) {
        try {
            final URI downloadUrl = URI.create(DOWNLOAD_URL);
            final String query = UNSIGNED_BUCKET.equals(settings.get(BUCKET)) ? null : DOWNLOAD_URL_QUERY.substring(1);
            return new URI(downloadUrl.getScheme(), downloadUrl.getHost(), downloadUrl.getPath() + path, query, null)
                .toURL();
        } catch (MalformedURLException | URISyntaxException e) {
            throw new IllegalArgumentException(e);
        }
    }

    @Override
    public void ensureReadAccess() {
        if (Boolean.parseBoolean(settings.get(UNAVAILABLE))) {
            throw new MCRExternalStoreUnavailableException("Store is not available", null);
        }
    }

}
