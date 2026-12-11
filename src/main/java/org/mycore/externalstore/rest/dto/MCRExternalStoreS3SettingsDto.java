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

import java.util.LinkedHashMap;
import java.util.Map;

import org.mycore.externalstore.s3.MCRExternalStoreS3Settings;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Dto for S3 store settings, the secret key can only be written.
 *
 * @param protocol protocol
 * @param endpoint endpoint
 * @param bucket bucket
 * @param accessKey access key
 * @param secretKey secret key, only written
 * @param signingRegion signing region
 * @param pathStyleAccess path style access
 * @param directory directory
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MCRExternalStoreS3SettingsDto(@JsonProperty("protocol") String protocol,
    @JsonProperty("endpoint") String endpoint, @JsonProperty("bucket") String bucket,
    @JsonProperty("accessKey") String accessKey,
    @JsonProperty(value = "secretKey", access = JsonProperty.Access.WRITE_ONLY) String secretKey,
    @JsonProperty("signingRegion") String signingRegion,
    @JsonProperty("pathStyleAccess") Boolean pathStyleAccess,
    @JsonProperty("directory") String directory) implements MCRExternalStoreSettingsDto {

    @Override
    public Map<String, String> toSettings() {
        final Map<String, String> settings = new LinkedHashMap<>();
        put(settings, MCRExternalStoreS3Settings.PROTOCOL, protocol);
        put(settings, MCRExternalStoreS3Settings.ENDPOINT, endpoint);
        put(settings, MCRExternalStoreS3Settings.BUCKET, bucket);
        put(settings, MCRExternalStoreS3Settings.ACCESS_KEY, accessKey);
        put(settings, MCRExternalStoreS3Settings.SECRET_KEY, secretKey);
        put(settings, MCRExternalStoreS3Settings.SIGNING_REGION, signingRegion);
        put(settings, MCRExternalStoreS3Settings.PATH_STYLE_ACCESS, pathStyleAccess);
        put(settings, MCRExternalStoreS3Settings.DIRECTORY, directory);
        return settings;
    }

    private static void put(Map<String, String> settings, String key, Object value) {
        if (value != null) {
            settings.put(key, value.toString());
        }
    }
}
