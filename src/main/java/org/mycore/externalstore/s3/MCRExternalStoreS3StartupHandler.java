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
package org.mycore.externalstore.s3;

import org.mycore.common.config.MCRConfiguration2;
import org.mycore.common.config.MCRConfigurationException;
import org.mycore.common.events.MCRStartupHandler;
import org.mycore.externalstore.MCRExternalStoreConstants;

import jakarta.servlet.ServletContext;

/**
 * Checks the configuration of S3 stores at startup, so a misconfiguration is not noticed at the first download.
 */
public class MCRExternalStoreS3StartupHandler implements MCRStartupHandler.AutoExecutable {

    private static final String PROVIDER_CLASS_SUFFIX = ".Provider.Class";

    @Override
    public String getName() {
        return "External Store S3 Configuration Check";
    }

    @Override
    public int getPriority() {
        return 0;
    }

    @Override
    public void startUp(ServletContext servletContext) {
        if (isS3ProviderConfigured()) {
            try {
                MCRExternalStoreS3Provider.ensureValidDownloadUrlValidity(
                    MCRExternalStoreConstants.DOWNLOAD_URL_VALIDITY);
            } catch (IllegalArgumentException e) {
                throw new MCRConfigurationException(e.getMessage(), e);
            }
        }
    }

    private static boolean isS3ProviderConfigured() {
        return MCRConfiguration2.getSubPropertiesMap(MCRExternalStoreConstants.PROPERTY_PREFIX).entrySet().stream()
            .anyMatch(e -> e.getKey().endsWith(PROVIDER_CLASS_SUFFIX)
                && MCRExternalStoreS3Provider.class.getName().equals(e.getValue()));
    }

}
