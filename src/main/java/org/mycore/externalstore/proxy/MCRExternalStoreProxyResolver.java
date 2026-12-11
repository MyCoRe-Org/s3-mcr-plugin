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

import java.net.URL;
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
 * download proxy, the file has to be downloadable and the request has to carry a valid download token for the file.
 * So the proxy servlet cannot be used to reach other resources of an endpoint.
 */
public final class MCRExternalStoreProxyResolver {

    private MCRExternalStoreProxyResolver() {
    }

    /**
     * Resolves a request of the proxy servlet to the download url of a file.
     * <p>
     * The request must carry a valid {@link MCRExternalStoreDownloadToken} for the file, which the REST API has
     * handed out. The download url is created here and never leaves the server.
     *
     * @param derivateId derivate id of the store
     * @param path path of the file in the store
     * @param token download token of the request
     * @return download url of the file or empty if the request must not be forwarded
     */
    public static Optional<URL> resolveDownloadUrl(MCRObjectID derivateId, String path, String token) {
        if (!MCRExternalStoreDownloadToken.isValid(token, derivateId, path)) {
            return Optional.empty();
        }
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

    private static boolean isDownloadable(MCRExternalStoreFileInfo fileInfo) {
        return !fileInfo.isDirectory() && !fileInfo.flags().contains(FileFlag.ARCHIVE_ENTRY)
            && fileInfo.size() != null && fileInfo.size() <= MCRExternalStoreConstants.MAX_DOWNLOAD_SIZE;
    }
}
