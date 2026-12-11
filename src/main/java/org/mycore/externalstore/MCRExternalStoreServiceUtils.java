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

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import org.mycore.datamodel.classifications2.MCRCategoryID;
import org.mycore.datamodel.metadata.MCRDerivate;
import org.mycore.datamodel.metadata.MCRMetaClassification;
import org.mycore.datamodel.niofs.MCRPath;
import org.mycore.externalstore.exception.MCRExternalStoreException;
import org.mycore.externalstore.exception.MCRExternalStoreNotExistsException;

/**
 * This class provides utility methods for {@link MCRExternalStoreService}.
 */
public class MCRExternalStoreServiceUtils {

    /**
     * Checks if {@link MCRMetaClassification} is the derivate type of a store.
     *
     * @param clazz classification
     * @return true if classification is the derivate type of a store
     */
    public static boolean checkExternalStoreClassification(MCRMetaClassification clazz) {
        return Objects.equals(MCRExternalStoreService.CLASSIFICATION_ID, clazz.getClassId())
            && isExternalStoreCategory(clazz.getCategId());
    }

    /**
     * Checks if {@link MCRCategoryID} is the derivate type of a store.
     *
     * @param categoryId category id
     * @return true if category is the derivate type of a store
     */
    public static boolean checkExternalStoreClassification(MCRCategoryID categoryId) {
        return Objects.equals(MCRExternalStoreService.CLASSIFICATION_ID, categoryId.getRootID())
            && isExternalStoreCategory(categoryId.getId());
    }

    private static boolean isExternalStoreCategory(String categoryId) {
        return MCRExternalStoreService.CLASSIFICATION_CATEGORY_ID.equals(categoryId)
            || categoryId.startsWith(MCRExternalStoreService.LEGACY_CLASSIFICATION_CATEGORY_ID_PREFIX);
    }

    /**
     * Returns the store type of a store, which was created before the type was part of the settings. Its derivate
     * type is {@code derivate_types:external_store_<type>}.
     *
     * @param derivate derivate
     * @return store type
     * @throws MCRExternalStoreNotExistsException if the derivate has no such derivate type
     * @throws MCRExternalStoreException if the derivate has more than one such derivate type
     */
    public static String getLegacyStoreType(MCRDerivate derivate) {
        final List<String> types = derivate.getDerivate().getClassifications().stream()
            .filter(c -> Objects.equals(MCRExternalStoreService.CLASSIFICATION_ID, c.getClassId()))
            .map(MCRMetaClassification::getCategId)
            .filter(c -> c.startsWith(MCRExternalStoreService.LEGACY_CLASSIFICATION_CATEGORY_ID_PREFIX))
            .toList();
        if (types.isEmpty()) {
            throw new MCRExternalStoreNotExistsException("Type does not exist");
        } else if (types.size() > 1) {
            throw new MCRExternalStoreException("Type is not unique");
        } else {
            return types.getFirst()
                .substring(MCRExternalStoreService.LEGACY_CLASSIFICATION_CATEGORY_ID_PREFIX.length());
        }
    }

    /**
     * Checks if file is file infos file.
     *
     * @param file the file
     * @return true if file is info file
     */
    public static boolean checkPathIsFileInfosFile(Path file) {
        return checkFileName(file, MCRExternalStoreService.FILE_INFOS_FILENAME);
    }

    /**
     * Checks if file is archives file.
     *
     * @param file the file
     * @return true if file is archives file
     */
    public static boolean checkPathIsArchiveInfoFile(Path file) {
        return checkFileName(file, MCRExternalStoreService.ARCHIVE_INFOS_FILENAME);
    }

    /**
     * Checks if file is store provider settings file.
     *
     * @param file the file
     * @return true if file is store provider settings file
     */
    public static boolean checkPathIsStoreProviderSettingsFile(Path file) {
        return checkFileName(file, MCRExternalStoreService.STORE_PROVIDER_SETTINGS_FILENAME);
    }

    private static boolean checkFileName(Path file, String fileName) {
        return file instanceof MCRPath && Objects.equals(fileName, file.getFileName().toString());
    }
}
