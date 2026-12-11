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

import java.util.List;

import org.mycore.externalstore.MCRExternalStoreDownloadProxies;
import org.mycore.externalstore.rest.dto.MCRDownloadProxyDto;
import org.mycore.restapi.v2.MCRErrorResponse;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Provides the download proxies, which stores can use, as rest resource.
 * <p>
 * The download proxies are configured by the application, so they do not depend on a store. They are needed before
 * a store is created.
 */
@Path("external/download-proxies")
public class MCRExternalStoreDownloadProxiesResource {

    /**
     * Returns the download proxies, which stores can use. They are only listed for users who can manage stores.
     *
     * @return list of download proxy dtos
     */
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public List<MCRDownloadProxyDto> listDownloadProxies() {
        if (!MCRExternalStoreResourceHelper.hasManagePrivilege()) {
            throw MCRErrorResponse.ofStatusCode(Response.Status.FORBIDDEN.getStatusCode())
                .withMessage("No permission to list download proxies").toException();
        }
        return MCRExternalStoreDownloadProxies.listIds().stream().map(MCRDownloadProxyDto::new).toList();
    }

}
