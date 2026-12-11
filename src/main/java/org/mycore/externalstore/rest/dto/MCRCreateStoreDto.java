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

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Dto for creating a store.
 *
 * @param type store type, e.g. s3
 * @param settings store settings as described by the settings dto of the store type
 * @param downloadProxy id of the download proxy, optional
 * @param title title of the derivate, optional
 */
public record MCRCreateStoreDto(@JsonProperty("type") String type,
    @JsonProperty("settings") JsonNode settings,
    @JsonProperty("downloadProxy") String downloadProxy,
    @JsonProperty("title") String title) {
}
