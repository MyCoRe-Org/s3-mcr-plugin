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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.Test;
import org.mycore.externalstore.MCRExternalStore;
import org.mycore.externalstore.s3.MCRExternalStoreS3Settings;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class MCRExternalStoreS3SettingsDtoTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Map<String, String> SETTINGS = Map.of(
        MCRExternalStoreS3Settings.PROTOCOL, "http",
        MCRExternalStoreS3Settings.ENDPOINT, "localhost:9000",
        MCRExternalStoreS3Settings.BUCKET, "test",
        MCRExternalStoreS3Settings.ACCESS_KEY, "access",
        MCRExternalStoreS3Settings.SECRET_KEY, "secret",
        MCRExternalStoreS3Settings.PATH_STYLE_ACCESS, "true");

    @Test
    public void testSecretKeyIsNotExposed() throws JsonProcessingException {
        final Map<String, String> settings = new HashMap<>(SETTINGS);
        settings.put(MCRExternalStore.DOWNLOAD_PROXY, "internal");
        settings.put(MCRExternalStore.TYPE, "s3");
        final MCRExternalStoreS3SettingsDto dto = MAPPER.copy()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .convertValue(settings, MCRExternalStoreS3SettingsDto.class);

        final String json = MAPPER.writeValueAsString(dto);
        final JsonNode settingsNode = MAPPER.readTree(json);

        assertFalse(json.contains("secret"));
        assertFalse(settingsNode.has(MCRExternalStoreS3Settings.SECRET_KEY));
        assertEquals("access", settingsNode.get(MCRExternalStoreS3Settings.ACCESS_KEY).asText());
        assertTrue(settingsNode.get(MCRExternalStoreS3Settings.PATH_STYLE_ACCESS).isBoolean());
        assertFalse(settingsNode.has(MCRExternalStore.DOWNLOAD_PROXY));
        assertFalse(settingsNode.has(MCRExternalStore.TYPE));
        assertFalse(settingsNode.has(MCRExternalStoreS3Settings.DIRECTORY));
        assertTrue(settingsNode.has(MCRExternalStoreS3Settings.ENDPOINT));
    }

    @Test
    public void testToSettings() throws JsonProcessingException {
        final JsonNode json = MAPPER.readTree("""
            {"protocol": "http", "endpoint": "localhost:9000", "bucket": "test", "accessKey": "access",
             "secretKey": "secret", "pathStyleAccess": true}
            """);
        assertEquals(SETTINGS, MAPPER.treeToValue(json, MCRExternalStoreS3SettingsDto.class).toSettings());
    }
}
