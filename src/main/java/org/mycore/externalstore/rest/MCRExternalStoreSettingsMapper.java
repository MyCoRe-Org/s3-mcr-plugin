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

import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.mycore.common.config.MCRConfiguration2;
import org.mycore.externalstore.MCRExternalStoreConstants;
import org.mycore.externalstore.rest.dto.MCRExternalStoreSettingsDto;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;

/**
 * Maps the settings of a store between the REST API and the store provider.
 * <p>
 * The settings of a store type are described by an {@link MCRExternalStoreSettingsDto}, which is configured by
 * {@code MCR.ExternalStore.<type>.Settings.Class}. So the settings are read and written in the same form.
 */
public final class MCRExternalStoreSettingsMapper {

    private static final Logger LOGGER = LogManager.getLogger();

    private static final String SETTINGS_CLASS_SUFFIX = ".Settings.Class";

    private static final ObjectMapper INPUT_MAPPER = new ObjectMapper()
        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    private static final ObjectMapper STORED_MAPPER = new ObjectMapper()
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    private MCRExternalStoreSettingsMapper() {
    }

    /**
     * Checks if the settings of a store type are described by a dto.
     *
     * @param storeType store type
     * @return true if the settings are described by a dto
     */
    public static boolean isSupported(String storeType) {
        return getSettingsDtoClass(storeType).isPresent();
    }

    /**
     * Maps settings of the REST API to settings for the store provider.
     *
     * @param storeType store type
     * @param settings settings of the REST API
     * @return settings for the store provider
     * @throws IllegalArgumentException if the store type is not supported or the settings are invalid
     */
    public static Map<String, String> toSettings(String storeType, JsonNode settings) {
        final Class<? extends MCRExternalStoreSettingsDto> dtoClass = getSettingsDtoClass(storeType)
            .orElseThrow(() -> new IllegalArgumentException("Unsupported store type: " + storeType));
        if (settings == null || !settings.isObject()) {
            throw new IllegalArgumentException("Settings have to be an object");
        }
        try {
            return INPUT_MAPPER.treeToValue(settings, dtoClass).toSettings();
        } catch (UnrecognizedPropertyException e) {
            throw new IllegalArgumentException("Unknown setting: " + e.getPropertyName(), e);
        } catch (JsonMappingException e) {
            throw new IllegalArgumentException("Invalid setting: " + getPath(e), e);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Invalid settings", e);
        }
    }

    /**
     * Maps the settings of a store provider to the dto of the REST API, which does not contain secrets.
     * <p>
     * Settings, which were saved before they were described by a dto, may not match it, e.g. a boolean value which
     * the store provider parses leniently. They are logged instead of breaking the REST API.
     *
     * @param storeType store type
     * @param settings settings of the store provider
     * @return settings dto or empty if the store type is not supported or the settings do not match the dto
     */
    public static Optional<MCRExternalStoreSettingsDto> toSettingsDto(String storeType, Map<String, String> settings) {
        return getSettingsDtoClass(storeType).flatMap(dtoClass -> {
            try {
                return Optional.of(STORED_MAPPER.convertValue(settings, dtoClass));
            } catch (IllegalArgumentException e) {
                LOGGER.warn(() -> "Settings of store type " + storeType + " do not match " + dtoClass.getName(), e);
                return Optional.empty();
            }
        });
    }

    private static Optional<Class<? extends MCRExternalStoreSettingsDto>> getSettingsDtoClass(String storeType) {
        return MCRConfiguration2.getClass(MCRExternalStoreConstants.PROPERTY_PREFIX + storeType
            + SETTINGS_CLASS_SUFFIX);
    }

    private static String getPath(JsonMappingException e) {
        return e.getPath().stream().map(JsonMappingException.Reference::getFieldName)
            .collect(Collectors.joining("."));
    }
}
