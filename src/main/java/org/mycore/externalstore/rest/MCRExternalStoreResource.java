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

import static org.mycore.restapi.v2.MCRRestAuthorizationFilter.PARAM_DERID;
import static org.mycore.restapi.v2.MCRRestAuthorizationFilter.PARAM_DER_PATH;
import static org.mycore.externalstore.rest.MCRExternalStoreResourceHelper.error;
import static org.mycore.externalstore.rest.MCRExternalStoreResourceHelper.unavailableStoreError;
import static org.mycore.restapi.v2.MCRRestAuthorizationFilter.PARAM_MCRID;

import java.net.URI;
import java.net.URL;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.mycore.access.MCRAccessManager;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.externalstore.MCRExternalStore;
import org.mycore.externalstore.MCRExternalStoreConstants;
import org.mycore.externalstore.MCRExternalStoreDownloadProxies;
import org.mycore.externalstore.MCRExternalStoreService;
import org.mycore.externalstore.exception.MCRExternalStoreException;
import org.mycore.externalstore.exception.MCRExternalStoreIntegrityViolationException;
import org.mycore.externalstore.exception.MCRExternalStoreUnavailableException;
import org.mycore.externalstore.index.MCRExternalStoreInfoIndex;
import org.mycore.externalstore.index.MCRExternalStoreInfoIndexManager;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo.FileFlag;
import org.mycore.externalstore.model.MCRExternalStoreIndexStatus;
import org.mycore.externalstore.rest.dto.MCRDownloadProxyDto;
import org.mycore.externalstore.rest.dto.MCRDownloadUrlDto;
import org.mycore.externalstore.rest.dto.MCRExternalStoreFileInfoDto;
import org.mycore.externalstore.rest.dto.MCRExternalStoreSettingsDto;
import org.mycore.externalstore.rest.dto.MCRStoreDto;
import org.mycore.frontend.jersey.MCRCacheControl;
import org.mycore.restapi.annotations.MCRRequireTransaction;
import org.mycore.restapi.v2.MCRRestAuthorizationFilter;
import org.mycore.restapi.v2.MCRRestDerivates;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.CacheControl;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Provides the external store of a derivate as rest resource.
 * <p>
 * The content of a store derivate is in an external store, e.g. an S3 bucket. The path parameters are named like in
 * {@link MCRRestAuthorizationFilter}, so the filter also checks the base permissions on the derivate.
 */
@Path("objects/{" + PARAM_MCRID + "}/derivates/{" + PARAM_DERID + "}/external")
public class MCRExternalStoreResource {

    private static final Logger LOGGER = LogManager.getLogger();

    private static final String PATH_PARAM_PATH = "{" + PARAM_DER_PATH + ":(/[^/]+)*}";

    private static final String PATH_PARAM_FILE_PATH = "{" + PARAM_DER_PATH + ":(/[^/]+)+}";

    private static final String HEADER_TOTAL_COUNT = "X-Total-Count";

    private static final MCRExternalStoreInfoIndex INDEX = MCRExternalStoreInfoIndexManager.getInfoIndex();

    @PathParam(PARAM_MCRID)
    private MCRObjectID objectId;

    @PathParam(PARAM_DERID)
    private MCRObjectID derivateId;

    @Context
    private HttpHeaders httpHeaders;

    /**
     * Returns the store of the derivate.
     *
     * @return store dto
     */
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public MCRStoreDto getStore() {
        ensureStoreExists();
        ensureDerivateReadPermission();
        final MCRExternalStore store = loadStore();
        final String downloadProxy = canManageStore() ? store.getDownloadProxy() : null;
        return new MCRStoreDto(store.getStoreType(), MCRExternalStoreService.getIndexStatus(derivateId),
            MCRExternalStoreService.getArchiveIndexStatus(derivateId),
            MCRExternalStoreService.isResolveArchivesEnabled(), downloadProxy);
    }

    /**
     * Resolves the archives of a store again by a job. Their entries are replaced when the job has finished.
     *
     * @return response with status 202
     */
    @POST
    @Path("archives")
    @MCRRequireTransaction
    public Response resolveArchives() {
        ensureStoreExists();
        ensureManagePermission();
        ensureStoreReady();
        if (!MCRExternalStoreService.isResolveArchivesEnabled()) {
            throw error(Response.Status.CONFLICT.getStatusCode(), "Resolving archives is disabled");
        }
        try {
            MCRExternalStoreService.enqueueResolveArchivesJob(derivateId);
        } catch (MCRExternalStoreException e) {
            throw error(Response.Status.SERVICE_UNAVAILABLE.getStatusCode(), "Archives cannot be resolved now", e);
        }
        return Response.accepted().build();
    }

    /**
     * Returns the settings of a store without secrets.
     *
     * @return settings dto
     */
    @GET
    @Path("settings")
    @Produces(MediaType.APPLICATION_JSON)
    public MCRExternalStoreSettingsDto getStoreSettings() {
        ensureStoreExists();
        ensureManagePermission();
        final MCRExternalStore store = loadStore();
        final String storeType = store.getStoreType();
        if (!MCRExternalStoreSettingsMapper.isSupported(storeType)) {
            throw error(Response.Status.NOT_FOUND.getStatusCode(),
                "Settings of store type " + storeType + " are not available");
        }
        return MCRExternalStoreSettingsMapper.toSettingsDto(storeType, store.getStoreSettings())
            .orElseThrow(() -> error(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(),
                "Settings of " + derivateId + " cannot be read, they have to be replaced"));
    }

    /**
     * Replaces the settings of a store, e.g. after the store has moved. The file infos are kept, so a download is
     * only possible if the file in the store is unchanged.
     * <p>
     * The settings are replaced completely, so secrets have to be sent again. Otherwise, the stored secrets could be
     * used for another store, e.g. another bucket, by a user who does not know them.
     *
     * @param settings store settings
     * @return response with status 204
     */
    @PUT
    @Path("settings")
    @Consumes(MediaType.APPLICATION_JSON)
    @MCRRequireTransaction
    public Response updateStoreSettings(JsonNode settings) {
        ensureStoreExists();
        ensureManagePermission();
        if (settings == null) {
            throw error(Response.Status.BAD_REQUEST.getStatusCode(), "Settings are required");
        }
        ensureStoreReady();
        try {
            MCRExternalStoreService.updateStoreSettings(derivateId, MCRExternalStoreSettingsMapper
                .toSettings(loadStore().getStoreType(), settings));
        } catch (IllegalArgumentException e) {
            throw error(Response.Status.BAD_REQUEST.getStatusCode(), "Invalid store settings", e);
        } catch (MCRExternalStoreUnavailableException e) {
            throw unavailableStoreError(e);
        } catch (MCRExternalStoreException e) {
            throw error(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), "Error while updating store settings",
                e);
        }
        return Response.noContent().build();
    }

    /**
     * Returns the download proxy of a store.
     *
     * @return download proxy, with id null if downloads are not proxied
     */
    @GET
    @Path("download-proxy")
    @Produces(MediaType.APPLICATION_JSON)
    public MCRDownloadProxyDto getDownloadProxy() {
        ensureStoreExists();
        ensureManagePermission();
        return new MCRDownloadProxyDto(loadStore().getDownloadProxy());
    }

    /**
     * Sets the download proxy of a store to one of the download proxies configured by the application.
     * <p>
     * The download proxy is not part of the connection to the store, so the settings are not needed.
     *
     * @param downloadProxy download proxy, with id null if downloads are not proxied
     * @return response with status 204
     */
    @PUT
    @Path("download-proxy")
    @Consumes(MediaType.APPLICATION_JSON)
    @MCRRequireTransaction
    public Response updateDownloadProxy(MCRDownloadProxyDto downloadProxy) {
        ensureStoreExists();
        ensureManagePermission();
        if (downloadProxy == null) {
            throw error(Response.Status.BAD_REQUEST.getStatusCode(), "Download proxy is required");
        }
        try {
            MCRExternalStoreService.updateDownloadProxy(derivateId, downloadProxy.id());
        } catch (IllegalArgumentException e) {
            throw error(Response.Status.BAD_REQUEST.getStatusCode(), "Invalid download proxy", e);
        } catch (MCRExternalStoreException e) {
            throw error(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), "Error while updating download proxy",
                e);
        }
        return Response.noContent().build();
    }

    /**
     * Returns the content of a path of a store.
     * <p>
     * Like the derivate contents of the REST API, a directory is listed and a file is served, here by redirecting the
     * client to the download url. An archive is listed if JSON is requested, otherwise it is served like a file.
     *
     * @param path path, empty for the root directory
     * @param offset offset of a listing
     * @param limit limit of a listing
     * @return response with list over file info dtos or with redirect to the download url
     */
    @GET
    @Path("contents" + PATH_PARAM_PATH)
    @Produces({ MediaType.APPLICATION_JSON, MediaType.WILDCARD })
    public Response getContents(@PathParam(PARAM_DER_PATH) String path,
        @DefaultValue("0") @QueryParam("offset") int offset,
        @DefaultValue("" + Integer.MAX_VALUE) @QueryParam("limit") int limit) {
        ensureValidPaging(offset, limit);
        ensureStoreExists();
        ensureDerivateReadPermission();
        final String relativePath = toRelativePath(path);
        final MCRExternalStoreFileInfo fileInfo = relativePath.isEmpty()
            ? new MCRExternalStoreFileInfo.Builder("", "").directory(true).build()
            : findFileInfo(relativePath);
        if (fileInfo.isDirectory() || (fileInfo.flags().contains(FileFlag.ARCHIVE) && isJsonRequested())) {
            final List<MCRExternalStoreFileInfoDto> result = listFileInfos(relativePath, fileInfo, offset, limit);
            final long totalCount = offset == 0 && result.size() < limit ? result.size()
                : INDEX.countFileInfos(derivateId, relativePath);
            return Response.ok(result, MediaType.APPLICATION_JSON_TYPE)
                .header(HEADER_TOTAL_COUNT, totalCount)
                .header(HttpHeaders.VARY, HttpHeaders.ACCEPT).build();
        }
        return Response.seeOther(URI.create(getCheckedDownloadUrl(relativePath, fileInfo)))
            .cacheControl(noStore()).header(HttpHeaders.VARY, HttpHeaders.ACCEPT).build();
    }

    private List<MCRExternalStoreFileInfoDto> listFileInfos(String path, MCRExternalStoreFileInfo fileInfo, int offset,
        int limit) {
        final boolean downloadable = !fileInfo.flags().contains(FileFlag.ARCHIVE)
            && !fileInfo.flags().contains(FileFlag.ARCHIVE_ENTRY);
        return INDEX.listFileInfos(derivateId, path, offset, limit).stream()
            .map(i -> MCRExternalStoreResourceHelper.toDto(i, downloadable)).toList();
    }

    /**
     * Returns a download url for a file of a store.
     *
     * @param path path of the file
     * @return download url dto
     */
    @GET
    @Path("download-url" + PATH_PARAM_FILE_PATH)
    @Produces(MediaType.APPLICATION_JSON)
    @MCRCacheControl(noStore = true)
    public MCRDownloadUrlDto getDownloadUrl(@PathParam(PARAM_DER_PATH) String path) {
        ensureStoreExists();
        ensureDerivateReadPermission();
        final String relativePath = toRelativePath(path);
        final MCRExternalStoreFileInfo fileInfo = findFileInfo(relativePath);
        return new MCRDownloadUrlDto(getCheckedDownloadUrl(relativePath, fileInfo));
    }

    /**
     * Download urls are short-lived bearer tokens and must not be cached.
     * <p>
     * Set by hand because {@link MCRCacheControl} is not applied to redirects.
     *
     * @return no-store cache control
     */
    private static CacheControl noStore() {
        final CacheControl cacheControl = new CacheControl();
        cacheControl.setNoStore(true);
        return cacheControl;
    }

    private String getCheckedDownloadUrl(String path, MCRExternalStoreFileInfo fileInfo) {
        ensureFileIsDownloadable(fileInfo);
        ensureAllowedFileSize(fileInfo);
        ensureFileIntegrity(fileInfo);
        return createDownloadUrl(path);
    }

    private static String toRelativePath(String path) {
        return path.startsWith("/") ? path.substring(1) : path;
    }

    /**
     * Checks if the client prefers JSON over other media types, e.g. a browser or {@code curl} does not.
     * A wildcard like {@code application/*} is not an explicit request for JSON.
     *
     * @return true if JSON is the most acceptable media type
     */
    private boolean isJsonRequested() {
        final MediaType preferred = httpHeaders.getAcceptableMediaTypes().get(0);
        return !preferred.isWildcardType() && !preferred.isWildcardSubtype()
            && preferred.isCompatible(MediaType.APPLICATION_JSON_TYPE);
    }

    private MCRExternalStoreFileInfo findFileInfo(String path) {
        return INDEX.findFileInfo(derivateId, path)
            .orElseThrow(() -> error(Response.Status.NOT_FOUND.getStatusCode(), "Path does not exist: " + path));
    }

    private void ensureFileIsDownloadable(MCRExternalStoreFileInfo fileInfo) {
        if (fileInfo.isDirectory()) {
            throw error(Response.Status.BAD_REQUEST.getStatusCode(), "File is a directory");
        }
        if (fileInfo.flags().contains(MCRExternalStoreFileInfo.FileFlag.ARCHIVE_ENTRY)) {
            throw error(Response.Status.BAD_REQUEST.getStatusCode(), "File is part of an archive");
        }
    }

    private void ensureFileIntegrity(MCRExternalStoreFileInfo fileInfo) {
        try {
            MCRExternalStoreService.getInstance().ensureFileIntegrity(derivateId, fileInfo);
        } catch (MCRExternalStoreIntegrityViolationException e) {
            throw error(Response.Status.CONFLICT.getStatusCode(), "File in store differs from indexed file", e);
        } catch (MCRExternalStoreUnavailableException e) {
            throw error(Response.Status.BAD_GATEWAY.getStatusCode(), "Store is not available", e);
        }
    }

    private String createDownloadUrl(String path) {
        final MCRExternalStore store = MCRExternalStoreService.getInstance().getStore(derivateId);
        final String downloadProxy = store.getDownloadProxy();
        if (MCRExternalStoreDownloadProxies.INTERNAL.equals(downloadProxy)
            && MCRExternalStoreDownloadProxies.isDownloadTokenEnabled()) {
            return MCRExternalStoreDownloadProxies.getInternalDownloadUrl(derivateId, path)
                .orElseThrow(() -> unavailableDownloadProxy(downloadProxy));
        }
        final URL downloadUrl = store.getStoreProvider()
            .getDownloadUrl(path, MCRExternalStoreConstants.DOWNLOAD_URL_VALIDITY);
        if (downloadProxy == null) {
            return downloadUrl.toString();
        }
        if (MCRExternalStoreDownloadProxies.CUSTOM.equals(downloadProxy)) {
            return MCRExternalStoreDownloadProxies.getProxyDownloadUrl(store.getCustomDownloadProxyUrl(),
                downloadUrl);
        }
        return MCRExternalStoreDownloadProxies.getDownloadUrl(downloadProxy, derivateId, path, downloadUrl)
            .orElseThrow(() -> unavailableDownloadProxy(downloadProxy));
    }

    private WebApplicationException unavailableDownloadProxy(String downloadProxy) {
        LOGGER.warn("Download proxy {} of store {} is not configured", downloadProxy, derivateId);
        return error(Response.Status.SERVICE_UNAVAILABLE.getStatusCode(), "Download proxy is not available");
    }

    private void ensureAllowedFileSize(MCRExternalStoreFileInfo fileInfo) {
        if (fileInfo.size() > MCRExternalStoreConstants.MAX_DOWNLOAD_SIZE) {
            throw error(Response.Status.FORBIDDEN.getStatusCode(), "File size exceeds the maximum download size");
        }
    }

    private static void ensureValidPaging(int offset, int limit) {
        if (offset < 0 || limit < 0) {
            throw error(Response.Status.BAD_REQUEST.getStatusCode(), "Offset and limit must not be negative");
        }
    }

    /**
     * Ensures that the derivate belongs to the object and is a store.
     * <p>
     * The relation is checked via the link table, so the object does not have to be loaded.
     *
     * @throws WebApplicationException with status 404 if the derivate is not a store of the object
     */
    private void ensureStoreExists() {
        MCRRestDerivates.validateDerivateRelation(objectId, derivateId);
        if (!MCRExternalStoreService.isStore(derivateId)) {
            throw error(Response.Status.NOT_FOUND.getStatusCode(), derivateId + " is not a store");
        }
    }

    /**
     * Ensures that the current user may access the content of a derivate.
     * <p>
     * Only {@link MCRAccessManager#PERMISSION_READ} is accepted here. {@code PERMISSION_VIEW} would be the natural
     * permission for browsing the file structure without downloading, but MIR applies its embargo check in
     * {@code MIRStrategy} to {@code read} only, while granting {@code view} to everyone through the
     * {@code default_mods} default rule. Accepting {@code view} would therefore bypass the embargo as well as the
     * {@code mir_access:intern} and {@code state:blocked}/{@code state:deleted} restrictions. Once MIR applies those
     * restrictions to {@code view} too, this check can be relaxed again.
     *
     * @throws WebApplicationException with status 403 if the current user has no read permission
     */
    private void ensureDerivateReadPermission() {
        if (!MCRAccessManager.checkPermission(derivateId, MCRAccessManager.PERMISSION_READ)) {
            throw error(Response.Status.FORBIDDEN.getStatusCode(), "No permission to read " + derivateId);
        }
    }

    /**
     * Ensures that the current user may manage the store: the derivate has to be writable and the user needs the
     * privilege {@link MCRExternalStoreResourceHelper#MANAGE_PRIVILEGE}.
     *
     * @throws WebApplicationException with status 403 if the current user may not manage the store
     */
    private void ensureManagePermission() {
        if (!canManageStore()) {
            throw error(Response.Status.FORBIDDEN.getStatusCode(), "No permission to manage " + derivateId);
        }
    }

    private boolean canManageStore() {
        return MCRAccessManager.checkPermission(derivateId, MCRAccessManager.PERMISSION_WRITE)
            && MCRExternalStoreResourceHelper.hasManagePrivilege();
    }

    /**
     * Ensures that the file infos of the store have been created. While they are created, the job would use the
     * settings while they are replaced. If creating them has failed, the store has to be created again. The same applies
     * while its archives are resolved.
     *
     * @throws WebApplicationException with status 409 if the store is not ready
     */
    private void ensureStoreReady() {
        final MCRExternalStoreIndexStatus status = MCRExternalStoreService.getIndexStatus(derivateId);
        if (status == MCRExternalStoreIndexStatus.PENDING) {
            throw error(Response.Status.CONFLICT.getStatusCode(), "File infos of " + derivateId + " are pending");
        }
        if (status == MCRExternalStoreIndexStatus.FAILED) {
            throw error(Response.Status.CONFLICT.getStatusCode(),
                "File infos of " + derivateId + " could not be created, the store has to be created again");
        }
        if (MCRExternalStoreService.getArchiveIndexStatus(derivateId) == MCRExternalStoreIndexStatus.PENDING) {
            throw error(Response.Status.CONFLICT.getStatusCode(), "Archives of " + derivateId + " are pending");
        }
    }

    private MCRExternalStore loadStore() {
        try {
            return MCRExternalStoreService.getInstance().getStore(derivateId);
        } catch (MCRExternalStoreException e) {
            throw error(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), "Error while loading store", e);
        }
    }

}
