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

import static org.mycore.externalstore.rest.MCRExternalStoreResourceHelper.error;
import static org.mycore.externalstore.rest.MCRExternalStoreResourceHelper.unavailableStoreError;
import static org.mycore.restapi.v2.MCRRestAuthorizationFilter.PARAM_MCRID;

import org.mycore.datamodel.metadata.MCRMetadataManager;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.externalstore.MCRExternalStoreProviderFactory;
import org.mycore.externalstore.MCRExternalStoreService;
import org.mycore.externalstore.exception.MCRExternalStoreException;
import org.mycore.externalstore.exception.MCRExternalStorePermissionException;
import org.mycore.externalstore.exception.MCRExternalStoreUnavailableException;
import org.mycore.externalstore.rest.dto.MCRCreateStoreDto;
import org.mycore.restapi.annotations.MCRRequireTransaction;
import org.mycore.restapi.v2.MCRRestAuthorizationFilter;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

/**
 * Creates the stores of an object. A store is a derivate of the object and is managed by
 * {@link MCRExternalStoreResource}.
 * <p>
 * The path parameter is named like in {@link MCRRestAuthorizationFilter}, so the filter also checks the base
 * permissions on the object. Creating a store also needs the privilege
 * {@link MCRExternalStoreResourceHelper#MANAGE_PRIVILEGE} and the permission to create a derivate.
 */
@Path("objects/{" + PARAM_MCRID + "}/external")
public class MCRExternalStoreObjectResource {

    @PathParam(PARAM_MCRID)
    private MCRObjectID objectId;

    @Context
    private UriInfo uriInfo;

    /**
     * Creates a store as new derivate of the object.
     * <p>
     * Nothing is created if the settings are invalid or the store is not available with them.
     *
     * @param createStore store type, store settings, download proxy and title of the derivate
     * @return response with status 201 and location of the store
     */
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @MCRRequireTransaction
    public Response createStore(MCRCreateStoreDto createStore) {
        if (!MCRMetadataManager.exists(objectId)) {
            throw error(Response.Status.NOT_FOUND.getStatusCode(), objectId + " does not exist");
        }
        if (!MCRExternalStoreResourceHelper.hasManagePrivilege()) {
            throw error(Response.Status.FORBIDDEN.getStatusCode(), "No permission to create stores");
        }
        ensureValidRequest(createStore);
        final MCRObjectID derivateId;
        try {
            derivateId = MCRExternalStoreService.createStore(objectId, createStore.type(),
                MCRExternalStoreSettingsMapper.toSettings(createStore.type(), createStore.settings()),
                createStore.downloadProxy(), createStore.title());
        } catch (IllegalArgumentException e) {
            throw error(Response.Status.BAD_REQUEST.getStatusCode(), "Invalid store settings", e);
        } catch (MCRExternalStoreUnavailableException e) {
            throw unavailableStoreError(e);
        } catch (MCRExternalStorePermissionException e) {
            throw error(Response.Status.FORBIDDEN.getStatusCode(), "No permission to create store", e);
        } catch (MCRExternalStoreException e) {
            throw error(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), "Error while creating store", e);
        }
        return Response.created(uriInfo.getBaseUriBuilder().path(MCRExternalStoreResource.class)
            .build(objectId, derivateId)).build();
    }

    private static void ensureValidRequest(MCRCreateStoreDto createStore) {
        if (createStore == null || createStore.type() == null || createStore.settings() == null) {
            throw error(Response.Status.BAD_REQUEST.getStatusCode(), "Store type and settings are required");
        }
        if (!MCRExternalStoreProviderFactory.isConfigured(createStore.type())
            || !MCRExternalStoreSettingsMapper.isSupported(createStore.type())) {
            throw error(Response.Status.BAD_REQUEST.getStatusCode(),
                "Unsupported store type: " + createStore.type());
        }
    }

}
