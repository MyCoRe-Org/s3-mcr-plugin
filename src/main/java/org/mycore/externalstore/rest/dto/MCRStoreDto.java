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

package org.mycore.externalstore.rest.dto;

import org.mycore.externalstore.model.MCRExternalStoreIndexStatus;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Dto for the store of a derivate.
 *
 * @param type store type
 * @param indexStatus status of the file infos and the index of the store
 * @param archiveIndexStatus status of the archive entries of the store
 * @param resolveArchivesEnabled whether archives are resolved
 * @param downloadProxy id of the download proxy or null, only for users with write permission
 */
public record MCRStoreDto(@JsonProperty("type") String type,
    @JsonProperty("indexStatus") MCRExternalStoreIndexStatus indexStatus,
    @JsonProperty("archiveIndexStatus") MCRExternalStoreIndexStatus archiveIndexStatus,
    @JsonProperty("resolveArchivesEnabled") boolean resolveArchivesEnabled,
    @JsonProperty("downloadProxy") String downloadProxy) {
}
