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

package org.mycore.externalstore.index.db;

import java.util.List;
import java.util.Optional;

import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.externalstore.index.db.model.MCRExternalStoreFileInfoData;
import org.mycore.externalstore.index.db.model.MCRExternalStoreInfoData;

/**
 * Abstract {@link MCRExternalStoreInfoData} repository.
 */
public abstract class MCRExternalStoreInfoRepository extends MCRBaseRepository<MCRExternalStoreInfoData> {

    /**
     * Returns {@code Optional} with {@link MCRExternalStoreInfoData} for derivate id.
     *
     * @param derivateId id
     * @return optional with store info data
     */
    public abstract Optional<MCRExternalStoreInfoData> findByDerivateId(MCRObjectID derivateId);

    /**
     * Cleans all data for derivate id.
     *
     * @param derivateId the derivate id
     */
    public abstract void cleanByDerivateId(MCRObjectID derivateId);

    /**
     * Returns {@code Optional} with {@link MCRExternalStoreFileInfoData} for derivate id and path.
     *
     * @param derivateId derivate id
     * @param name name
     * @param parentPath parent path
     * @return optional with file info data
     */
    public abstract Optional<MCRExternalStoreFileInfoData> findFileInfo(MCRObjectID derivateId, String name,
        String parentPath);

    /**
     * Returns a page of the file infos of a directory ordered by name.
     *
     * @param derivateId derivate id
     * @param parentPath path of the directory
     * @param offset offset
     * @param limit limit
     * @return file infos
     */
    public abstract List<MCRExternalStoreFileInfoData> findFileInfos(MCRObjectID derivateId, String parentPath,
        int offset, int limit);

    /**
     * Returns the number of file infos of a directory.
     *
     * @param derivateId derivate id
     * @param parentPath path of the directory
     * @return number of file infos
     */
    public abstract long countFileInfos(MCRObjectID derivateId, String parentPath);

    /**
     * Returns the paths of all file infos of a store.
     *
     * @param derivateId derivate id
     * @return paths
     */
    public abstract List<String> findFilePaths(MCRObjectID derivateId);

    /**
     * Returns all file infos of a store with the flag.
     *
     * @param storeInfo store info
     * @param flag flag
     * @return file infos
     */
    public abstract List<MCRExternalStoreFileInfoData> findFileInfosByFlag(MCRExternalStoreInfoData storeInfo,
        String flag);

    /**
     * Deletes all file infos of a store with the flag.
     *
     * @param storeInfo store info
     * @param flag flag
     */
    public abstract void deleteFileInfosByFlag(MCRExternalStoreInfoData storeInfo, String flag);

    /**
     * Inserts file infos into a store. The file infos are written in batches and detached afterwards, so that a large
     * number of file infos does not slow down the persistence context.
     *
     * @param storeInfo store info
     * @param fileInfos file infos
     */
    public abstract void insertFileInfos(MCRExternalStoreInfoData storeInfo,
        List<MCRExternalStoreFileInfoData> fileInfos);

}
