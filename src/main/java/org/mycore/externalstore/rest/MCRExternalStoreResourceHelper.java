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

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.EnumSet;
import java.util.Set;

import org.mycore.access.MCRAccessManager;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.externalstore.MCRExternalStoreConstants;
import org.mycore.externalstore.MCRExternalStoreService;
import org.mycore.externalstore.exception.MCRExternalStoreUnavailableException;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo;
import org.mycore.externalstore.rest.dto.MCRExternalStoreFileInfoDto;
import org.mycore.externalstore.util.MCRExternalStoreUtils;
import org.mycore.restapi.v2.MCRErrorResponse;

import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.StreamingOutput;

/**
 * Provides helper methods for external store resource.
 */
public class MCRExternalStoreResourceHelper {

    /**
     * Privilege to create stores and to manage their settings and download proxies.
     */
    public static final String MANAGE_PRIVILEGE = "manage-external-stores";

    /**
     * Checks if the current user has the privilege to manage stores.
     *
     * @return true if the current user has the privilege
     */
    protected static boolean hasManagePrivilege() {
        return MCRAccessManager.checkPermission(MANAGE_PRIVILEGE);
    }

    /**
     * Returns an input stream response with file specified by path.
     *
     * @param derivateId derivate id
     * @param path path
     * @return response
     */
    protected static Response getFile(MCRObjectID derivateId, String path) {
        final String fileName = MCRExternalStoreUtils.getFileName(path);
        return Response.ok(new StreamingOutput() {
            @Override
            public void write(OutputStream outputStream) throws IOException, WebApplicationException {
                try (InputStream inputStream = MCRExternalStoreService.getInstance().getStore(derivateId)
                    .newInputStream(path)) {
                    inputStream.transferTo(outputStream);
                }
            }
        })
            .header("Content-Disposition", "attachment; filename=" + fileName).build();
    }

    /**
     * Returns {@link MCRExternalStoreFileInfoDto} from file info.
     *
     * @param fileInfo file info
     * @param downloadable if file is downloadable
     * @return file info dto
     */
    protected static MCRExternalStoreFileInfoDto toDto(MCRExternalStoreFileInfo fileInfo, boolean downloadable) {
        final Set<MCRExternalStoreFileInfoDto.MCRFileCapability> capabilities
            = EnumSet.noneOf(MCRExternalStoreFileInfoDto.MCRFileCapability.class);
        if (downloadable && !fileInfo.isDirectory() && fileInfo.size() != null
            && fileInfo.size() <= MCRExternalStoreConstants.MAX_DOWNLOAD_SIZE) {
            capabilities.add(MCRExternalStoreFileInfoDto.MCRFileCapability.DOWNLOAD);
        }
        return new MCRExternalStoreFileInfoDto(fileInfo.name(), fileInfo.parentPath(),
            fileInfo.isDirectory(), fileInfo.size(), fileInfo.checksum(), fileInfo.lastModified(), fileInfo.flags(),
            capabilities);
    }

    /**
     * Returns the error for a store which is not available with given settings.
     * <p>
     * The reason is not returned, otherwise the connection test could be used to probe hosts, e.g. in the internal
     * network. The store provider logs it.
     *
     * @param cause cause
     * @return error with status 400
     */
    protected static WebApplicationException unavailableStoreError(MCRExternalStoreUnavailableException cause) {
        return MCRErrorResponse.ofStatusCode(Response.Status.BAD_REQUEST.getStatusCode())
            .withMessage("Store is not available with given settings").withCause(cause).toException();
    }

    /**
     * Returns an error with a status and a message.
     *
     * @param status status
     * @param message message
     * @return error
     */
    protected static WebApplicationException error(int status, String message) {
        return MCRErrorResponse.ofStatusCode(status).withMessage(message).toException();
    }

    /**
     * Returns an error with a status, a message and a cause. The message of the cause is only returned for client
     * errors, server errors are logged.
     *
     * @param status status
     * @param message message
     * @param cause cause
     * @return error
     */
    protected static WebApplicationException error(int status, String message, Throwable cause) {
        final MCRErrorResponse response = MCRErrorResponse.ofStatusCode(status).withMessage(message).withCause(cause);
        if (status < Response.Status.INTERNAL_SERVER_ERROR.getStatusCode()) {
            response.withDetail(cause.getMessage());
        }
        return response.toException();
    }

}
