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

import java.util.Date;
import java.util.EnumSet;

import org.junit.Test;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo.FileFlag;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class MCRExternalStoreFileInfoDtoTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    public void testLastModifiedIsIsoDate() throws JsonProcessingException {
        assertEquals("2023-11-14T22:13:20Z", toJson(createFileInfo()).get("lastModified").asText());
    }

    @Test
    public void testETagIsNotNamedChecksum() throws JsonProcessingException {
        final JsonNode json = toJson(createFileInfo());
        assertEquals("abc-2", json.get("etag").asText());
        assertFalse(json.has("checksum"));
    }

    private static MCRExternalStoreFileInfoDto createFileInfo() {
        return new MCRExternalStoreFileInfoDto("file.txt", "dir", false, 10L, "abc-2",
            new Date(1_700_000_000_000L), EnumSet.noneOf(FileFlag.class),
            EnumSet.noneOf(MCRExternalStoreFileInfoDto.MCRFileCapability.class));
    }

    private static JsonNode toJson(MCRExternalStoreFileInfoDto fileInfo) throws JsonProcessingException {
        return MAPPER.readTree(MAPPER.writeValueAsString(fileInfo));
    }

}
