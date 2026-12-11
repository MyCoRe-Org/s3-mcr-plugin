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

import java.util.LinkedHashMap;
import java.util.Map;

import org.mycore.externalstore.rest.dto.MCRExternalStoreSettingsDto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Settings dto of {@link MCRExternalStoreTestProvider}.
 *
 * @param bucket bucket
 * @param unavailable if the store is not available
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MCRExternalStoreTestSettingsDto(@JsonProperty(MCRExternalStoreTestProvider.BUCKET) String bucket,
    @JsonProperty(MCRExternalStoreTestProvider.UNAVAILABLE) Boolean unavailable)
    implements MCRExternalStoreSettingsDto {

    @Override
    public Map<String, String> toSettings() {
        final Map<String, String> settings = new LinkedHashMap<>();
        if (bucket != null) {
            settings.put(MCRExternalStoreTestProvider.BUCKET, bucket);
        }
        if (unavailable != null) {
            settings.put(MCRExternalStoreTestProvider.UNAVAILABLE, unavailable.toString());
        }
        return settings;
    }
}
