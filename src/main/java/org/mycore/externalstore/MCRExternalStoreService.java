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

package org.mycore.externalstore;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.mycore.access.MCRAccessException;
import org.mycore.access.MCRAccessManager;
import org.mycore.common.MCRCache;
import org.mycore.common.MCRException;
import org.mycore.common.MCRSession;
import org.mycore.common.MCRSessionMgr;
import org.mycore.common.MCRSystemUserInformation;
import org.mycore.common.MCRUserInformation;
import org.mycore.common.config.MCRConfiguration2;
import org.mycore.crypt.MCRCipher;
import org.mycore.crypt.MCRCipherManager;
import org.mycore.crypt.MCRCryptKeyFileNotFoundException;
import org.mycore.crypt.MCRCryptKeyNoPermissionException;
import org.mycore.datamodel.metadata.MCRDerivate;
import org.mycore.datamodel.metadata.MCRMetaClassification;
import org.mycore.datamodel.metadata.MCRMetaLangText;
import org.mycore.datamodel.metadata.MCRMetadataManager;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.datamodel.niofs.MCRPath;
import org.mycore.externalstore.archive.MCRExternalStoreArchiveResolverFactory;
import org.mycore.externalstore.exception.MCRExternalStoreException;
import org.mycore.externalstore.exception.MCRExternalStoreIntegrityViolationException;
import org.mycore.externalstore.exception.MCRExternalStoreNotExistsException;
import org.mycore.externalstore.exception.MCRExternalStorePermissionException;
import org.mycore.externalstore.exception.MCRExternalStoreUnavailableException;
import org.mycore.externalstore.model.MCRExternalStoreArchiveInfo;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo;
import org.mycore.externalstore.model.MCRExternalStoreIndexStatus;
import org.mycore.externalstore.model.MCRExternalStoreSettingsWrapper;
import org.mycore.services.queuedjob.MCRJob;
import org.mycore.services.queuedjob.MCRJobQueue;
import org.mycore.services.queuedjob.MCRJobQueueManager;

/**
 * This service manages stores and can store and provide info about anyone.
 */
public final class MCRExternalStoreService {

    private static final Logger LOGGER = LogManager.getLogger();

    private static final String PROPERTY_PEFIX = "MCR.ExternalStore.Service.";

    private static final String ENDPOINT_TEST_PATH = "endpoint";

    private static final Duration ENDPOINT_TEST_VALIDITY = Duration.ofMinutes(1);

    /**
     * Store provider settings filename.
     */
    public static final String STORE_PROVIDER_SETTINGS_FILENAME = "provider_settings.json";

    /**
     * File infos filename.
     */
    public static final String FILE_INFOS_FILENAME = "files.json";

    /**
     * Archive infos filename.
     */
    public static final String ARCHIVE_INFOS_FILENAME = "archives.json";

    /**
     * Derivate types classification id.
     */
    public static final String CLASSIFICATION_ID = "derivate_types";

    /**
     * Derivate type category id of a store.
     */
    public static final String CLASSIFICATION_CATEGORY_ID = "external_store";

    /**
     * Prefix of the derivate type category ids of stores, which were created before the store type was part of the
     * settings, e.g. {@code external_store_s3}.
     */
    public static final String LEGACY_CLASSIFICATION_CATEGORY_ID_PREFIX = "external_store_";

    private static final MCRCache<String, MCRExternalStore> STORE_CACHE = new MCRCache<>(100, "MCRExternalStore cache");

    private static final Object STORE_CACHE_LOCK = new Object();

    private static final MCRJobQueue CREATE_STORE_INFO_QUEUE = MCRJobQueueManager.getInstance()
        .getJobQueue(MCRExternalStoreCreateInfoJobAction.class);

    private static final MCRJobQueue RESOLVE_ARCHIVES_QUEUE = MCRJobQueueManager.getInstance()
        .getJobQueue(MCRExternalStoreResolveArchivesJobAction.class);

    private MCRExternalStoreService() {
    }

    /**
     * Returns service instance.
     *
     * @return service
     */
    public static MCRExternalStoreService getInstance() {
        return InstanceHolder.INSTANCE;
    }

    /**
     * Creates a store: the settings are tested, a derivate of the object with the derivate type
     * {@link #CLASSIFICATION_CATEGORY_ID} is created, the settings are saved and a job creates the file infos.
     * <p>
     * Nothing is created if the settings are invalid or the store is not available with them. The derivate is deleted
     * again as {@link MCRSystemUserInformation#JANITOR} if the settings cannot be saved or the job cannot be added, so
     * the user does not need the permission to delete it.
     *
     * @param objectId object id
     * @param storeType store type
     * @param storeProviderSettings map over provider store setting elements, without type and download proxy
     * @param downloadProxy id of a download proxy of {@link MCRExternalStoreDownloadProxies} or null
     * @param title title of the derivate or null
     * @return derivate id of the store
     * @throws IllegalArgumentException if the settings are invalid or the download proxy is not available or bound
     * to another endpoint
     * @throws MCRExternalStoreUnavailableException if the store is not available with the settings
     * @throws MCRExternalStorePermissionException if the current user is not permitted to create the derivate
     * @throws MCRExternalStoreException if an error occurs while creating the store
     */
    public static MCRObjectID createStore(MCRObjectID objectId, String storeType,
        Map<String, String> storeProviderSettings, String downloadProxy, String title) {
        ensureNoInternalSettings(storeProviderSettings);
        ensureDownloadProxyAvailable(downloadProxy);
        final MCRDerivate derivate = newStoreDerivate(objectId, title);
        ensureCreatePermission(objectId, derivate.getId());
        final MCRExternalStoreProvider storeProvider = testStoreProviderSettings(storeType, storeProviderSettings);
        ensureDownloadProxyEndpoint(() -> storeProvider, downloadProxy);
        final MCRObjectID derivateId = createStoreDerivate(derivate);
        final Map<String, String> settings = withDownloadProxy(storeProviderSettings, downloadProxy);
        settings.put(MCRExternalStore.TYPE, storeType);
        try {
            saveSettings(derivateId, settings);
            enqueueCreateStoreJob(derivateId);
        } catch (RuntimeException e) {
            deleteStoreDerivate(derivateId);
            throw e;
        }
        return derivateId;
    }

    /**
     * Checks if a derivate is a store: its derivate type is the one of a store and it has settings.
     *
     * @param derivateId derivate id
     * @return true if the derivate is a store
     */
    public static boolean isStore(MCRObjectID derivateId) {
        return MCRMetadataManager.exists(derivateId)
            && MCRMetadataManager.retrieveMCRDerivate(derivateId).getDerivate().getClassifications().stream()
                .anyMatch(MCRExternalStoreServiceUtils::checkExternalStoreClassification)
            && Files.exists(getSettingsPath(derivateId));
    }

    private static MCRDerivate newStoreDerivate(MCRObjectID objectId, String title) {
        final MCRDerivate derivate = MCRExternalStoreServiceHelper.createDerivate(objectId,
            new MCRMetaClassification("classification", 0, null, CLASSIFICATION_ID, CLASSIFICATION_CATEGORY_ID));
        if (title != null && !title.isBlank()) {
            derivate.getDerivate().getTitles().add(new MCRMetaLangText("title", null, null, 0, null, title));
        }
        return derivate;
    }

    private static void ensureCreatePermission(MCRObjectID objectId, MCRObjectID derivateId) {
        try {
            MCRMetadataManager.checkCreatePrivilege(derivateId);
        } catch (MCRAccessException e) {
            throw new MCRExternalStorePermissionException("No permission to create store", e);
        }
        if (!MCRAccessManager.checkPermission(objectId, MCRAccessManager.PERMISSION_WRITE)) {
            throw new MCRExternalStorePermissionException("No permission to create store");
        }
    }

    private static MCRObjectID createStoreDerivate(MCRDerivate derivate) {
        try {
            MCRMetadataManager.create(derivate);
        } catch (MCRAccessException e) {
            throw new MCRExternalStorePermissionException("No permission to create store", e);
        } catch (MCRException e) {
            throw new MCRExternalStoreException("Error while creating store", e);
        }
        return derivate.getId();
    }

    private static void deleteStoreDerivate(MCRObjectID derivateId) {
        final MCRSession session = MCRSessionMgr.getCurrentSession();
        final MCRUserInformation userInformation = session.getUserInformation();
        session.setUserInformation(MCRSystemUserInformation.GUEST);
        session.setUserInformation(MCRSystemUserInformation.JANITOR);
        try {
            MCRMetadataManager.deleteMCRDerivate(derivateId);
        } catch (MCRAccessException | MCRException e) {
            LOGGER.error("Cannot delete derivate {} of failed store", derivateId, e);
        } finally {
            session.setUserInformation(MCRSystemUserInformation.GUEST);
            session.setUserInformation(userInformation);
        }
        evictStore(derivateId);
    }

    private static MCRPath getSettingsPath(MCRObjectID derivateId) {
        return MCRPath.getPath(derivateId.toString(), STORE_PROVIDER_SETTINGS_FILENAME);
    }

    private static void ensureNoInternalSettings(Map<String, String> storeProviderSettings) {
        storeProviderSettings.keySet().stream().filter(MCRExternalStore::isInternalSetting).findAny()
            .ifPresent(key -> {
                throw new IllegalArgumentException("Setting is managed by the application: " + key);
            });
    }

    private static void ensureDownloadProxyAvailable(String downloadProxy) {
        if (downloadProxy != null && !MCRExternalStoreDownloadProxies.isAvailable(downloadProxy)) {
            throw new IllegalArgumentException("Download proxy is not available: " + downloadProxy);
        }
    }

    private static Map<String, String> withDownloadProxy(Map<String, String> storeProviderSettings,
        String downloadProxy) {
        final Map<String, String> settings = new HashMap<>(storeProviderSettings);
        if (downloadProxy != null) {
            settings.put(MCRExternalStore.DOWNLOAD_PROXY, downloadProxy);
        }
        return settings;
    }

    private static void ensureDownloadProxyEndpoint(Supplier<MCRExternalStoreProvider> storeProvider,
        String downloadProxy) {
        if (MCRExternalStoreDownloadProxies.hasEndpoint(downloadProxy)
            && !MCRExternalStoreDownloadProxies.isAllowedDownloadUrl(downloadProxy,
                storeProvider.get().getDownloadUrl(ENDPOINT_TEST_PATH, ENDPOINT_TEST_VALIDITY))) {
            throw new IllegalArgumentException("Download proxy " + downloadProxy + " is bound to another endpoint");
        }
    }

    private static MCRExternalStoreProvider testStoreProviderSettings(String storeType,
        Map<String, String> storeProviderSettings) {
        final MCRExternalStoreProvider storeProvider = MCRExternalStoreProviderFactory.createStoreProvider(storeType,
            storeProviderSettings);
        storeProvider.ensureReadAccess();
        return storeProvider;
    }

    /**
     * Encrypts and saves a map over store provider setting elements to derivate.
     *
     * @param derivateId the derivate id
     * @param storeProviderSettings map over store provider setting elements
     * @throws IOException if an I/O error occurs
     */
    public static void saveStoreProviderSettings(MCRObjectID derivateId, Map<String, String> storeProviderSettings)
        throws IOException {
        MCRExternalStoreSettingsWrapper wrapper;
        try {
            final String settingsMapString = MCRExternalStoreServiceHelper.getMapString(storeProviderSettings);
            final String encryptedSettings = encryptString(settingsMapString);
            wrapper = new MCRExternalStoreSettingsWrapper(encryptedSettings, true);
        } catch (MCRCryptKeyFileNotFoundException | MCRCryptKeyNoPermissionException | IllegalArgumentException e) {
            throw new IOException("Error while processing settings", e);
        }
        MCRExternalStoreServiceHelper.saveSettingsWrapper(getSettingsPath(derivateId), wrapper);
        evictStore(derivateId);
    }

    /**
     * Replaces the settings of a store. The file infos, the type and the download proxy are kept.
     *
     * @param derivateId derivate id
     * @param storeProviderSettings map over provider store setting elements, without type and download proxy
     * @throws IllegalArgumentException if the settings are invalid or the download proxy of the store is bound to
     * another endpoint
     * @throws MCRExternalStoreUnavailableException if the store is not available with the settings
     * @throws MCRExternalStoreException if an error occurs while saving the settings
     */
    public static void updateStoreSettings(MCRObjectID derivateId, Map<String, String> storeProviderSettings) {
        ensureNoInternalSettings(storeProviderSettings);
        final MCRExternalStore store = getInstance().getStore(derivateId);
        final MCRExternalStoreProvider storeProvider = testStoreProviderSettings(store.getStoreType(),
            storeProviderSettings);
        ensureDownloadProxyEndpoint(() -> storeProvider, store.getDownloadProxy());
        final Map<String, String> settings = new HashMap<>(storeProviderSettings);
        store.getStoreSettings().entrySet().stream()
            .filter(e -> MCRExternalStore.isDownloadProxySetting(e.getKey()))
            .forEach(e -> settings.put(e.getKey(), e.getValue()));
        settings.put(MCRExternalStore.TYPE, store.getStoreType());
        saveSettings(derivateId, settings);
    }

    /**
     * Sets the download proxy of a store. An individual download proxy url of the store is removed.
     *
     * @param derivateId derivate id
     * @param downloadProxy id of a download proxy of {@link MCRExternalStoreDownloadProxies} or null
     * @throws IllegalArgumentException if the download proxy is not available or bound to another endpoint
     * @throws MCRExternalStoreException if an error occurs while saving the settings
     */
    public static void updateDownloadProxy(MCRObjectID derivateId, String downloadProxy) {
        ensureDownloadProxyAvailable(downloadProxy);
        final MCRExternalStore store = getInstance().getStore(derivateId);
        ensureDownloadProxyEndpoint(store::getStoreProvider, downloadProxy);
        final Map<String, String> settings = new HashMap<>(store.getStoreSettings());
        settings.keySet().removeIf(MCRExternalStore::isDownloadProxySetting);
        saveSettings(derivateId, withDownloadProxy(settings, downloadProxy));
    }

    private static void saveSettings(MCRObjectID derivateId, Map<String, String> settings) {
        try {
            saveStoreProviderSettings(derivateId, settings);
        } catch (IOException e) {
            throw new MCRExternalStoreException("Error while saving store provider settings", e);
        }
    }

    /**
     * Returns the status of the file infos of a store.
     * <p>
     * The status is derived from the jobs which create the file infos. A store without jobs, e.g. because finished jobs
     * were cleaned up, is ready.
     *
     * @param derivateId derivate id
     * @return status
     */
    public static MCRExternalStoreIndexStatus getIndexStatus(MCRObjectID derivateId) {
        final List<MCRJob> jobs = MCRJobQueueManager.getInstance().getJobDAO().getJobs(
            MCRExternalStoreCreateInfoJobAction.class, MCRExternalStoreCreateInfoJobAction.getParameters(derivateId),
            null, null, null);
        return MCRExternalStoreCreateInfoJobAction.getIndexStatus(jobs);
    }

    private static void enqueueCreateStoreJob(MCRObjectID derivateId) {
        final MCRJob addJob = MCRExternalStoreCreateInfoJobAction.createJob(derivateId);
        CREATE_STORE_INFO_QUEUE.add(addJob);
    }

    /**
     * Returns the status of the archive entries of a store.
     * <p>
     * The status is derived from the jobs which resolve the archives. A store without such jobs is ready.
     *
     * @param derivateId derivate id
     * @return status
     */
    public static MCRExternalStoreIndexStatus getArchiveIndexStatus(MCRObjectID derivateId) {
        final List<MCRJob> jobs = MCRJobQueueManager.getInstance().getJobDAO().getJobs(
            MCRExternalStoreResolveArchivesJobAction.class,
            MCRExternalStoreResolveArchivesJobAction.getParameters(derivateId), null, null, null);
        return MCRExternalStoreCreateInfoJobAction.getIndexStatus(jobs);
    }

    /**
     * Returns whether archives are resolved.
     *
     * @return true if archives are resolved
     */
    public static boolean isResolveArchivesEnabled() {
        return getResolveArchiveMaxFileSize() > 0;
    }

    /**
     * Enqueues a job which resolves the archives of a store.
     *
     * @param derivateId derivate id
     * @throws MCRExternalStoreException if the job could not be added
     */
    public static void enqueueResolveArchivesJob(MCRObjectID derivateId) {
        if (!RESOLVE_ARCHIVES_QUEUE.offer(MCRExternalStoreResolveArchivesJobAction.createJob(derivateId))) {
            throw new MCRExternalStoreException("Job to resolve the archives of " + derivateId + " was not added");
        }
    }

    /**
     * Creates and saves the file infos of an {@link MCRExternalStore} to derivate. Archives are resolved afterwards by
     * a job of their own.
     *
     * @param derivateId derivate id
     * @throws IOException if an I/O error occurs
     */
    public static void createStoreInfo(MCRObjectID derivateId) throws IOException {
        final MCRExternalStoreProvider storeProvider = loadStoreProvider(derivateId);
        final List<MCRExternalStoreFileInfo> fileInfos = storeProvider.listFileInfosRecursive("");
        saveFileInfos(derivateId, fileInfos);
        if (isResolveArchivesEnabled()) {
            enqueueResolveArchivesJob(derivateId);
        }
    }

    /**
     * Resolves the archives of an {@link MCRExternalStore} and saves their entries to derivate.
     *
     * @param derivateId derivate id
     * @throws IOException if an I/O error occurs
     */
    public static void resolveArchives(MCRObjectID derivateId) throws IOException {
        final MCRExternalStoreProvider storeProvider = loadStoreProvider(derivateId);
        final List<MCRExternalStoreFileInfo> fileInfos;
        try (InputStream inputStream = Files.newInputStream(MCRPath.getPath(derivateId.toString(),
            FILE_INFOS_FILENAME))) {
            fileInfos = MCRExternalStoreServiceHelper.getFileInfos(inputStream);
        }
        final long maxFileSize = getResolveArchiveMaxFileSize();
        final List<MCRExternalStoreArchiveInfo> archives = new ArrayList<>();
        fileInfos.stream().filter(f -> !f.isDirectory()).filter(f -> f.size() <= maxFileSize)
            .filter(f -> MCRExternalStoreArchiveResolverFactory.checkResolvable(f.name())).forEach(f -> {
                try {
                    archives.add(MCRExternalStoreServiceHelper.createArchive(storeProvider, f));
                } catch (MCRExternalStoreException e) {
                    LOGGER.warn(e);
                }
            });
        saveArchiveInfos(derivateId, archives);
    }

    private static MCRExternalStoreProvider loadStoreProvider(MCRObjectID derivateId) {
        return loadStore(derivateId).getStoreProvider();
    }

    private static long getResolveArchiveMaxFileSize() {
        return MCRConfiguration2.getLong(PROPERTY_PEFIX + "ResolveArchives.MaxFileSize").orElseThrow();
    }

    /**
     * Saves a list of {@link MCRExternalStoreFileInfo} elements to derivate.
     *
     * @param derivateId derivate id
     * @param fileInfos list of file info elements
     * @throws IOException if an I/O error occurs
     */
    public static void saveFileInfos(MCRObjectID derivateId, List<MCRExternalStoreFileInfo> fileInfos)
        throws IOException {
        final MCRPath path = MCRPath.getPath(derivateId.toString(), FILE_INFOS_FILENAME);
        MCRExternalStoreServiceHelper.saveFileInfos(path, fileInfos);
    }

    /**
     * Saves a list of {@link MCRExternalStoreArchiveInfo} elements to derivate.
     *
     * @param derivateId derivate id
     * @param archiveInfos list over archive info elements
     * @throws IOException if an I/O error occurs
     */
    public static void saveArchiveInfos(MCRObjectID derivateId, List<MCRExternalStoreArchiveInfo> archiveInfos)
        throws IOException {
        final MCRPath path = MCRPath.getPath(derivateId.toString(), ARCHIVE_INFOS_FILENAME);
        MCRExternalStoreServiceHelper.saveArchiveInfos(path, archiveInfos);
    }

    /**
     * Returns an {@link MCRExternalStore} by derivate id.
     *
     * @param derivateId derivate id
     * @return external store
     * @throws MCRExternalStoreException if an error occurs while loading store
     */
    public MCRExternalStore getStore(MCRObjectID derivateId) {
        final String key = derivateId.toString();
        MCRExternalStore store = STORE_CACHE.get(key);
        if (store != null) {
            return store;
        }
        synchronized (STORE_CACHE_LOCK) {
            store = STORE_CACHE.get(key);
            if (store == null) {
                store = loadStore(derivateId);
                STORE_CACHE.put(key, store);
            }
            return store;
        }
    }

    private static MCRExternalStore loadStore(MCRObjectID derivateId) {
        if (!isStore(derivateId)) {
            throw new MCRExternalStoreNotExistsException("Store does not exist");
        }
        final Map<String, String> storeProviderSettings = loadStoreProviderSettings(derivateId);
        final String storeType = Optional.ofNullable(storeProviderSettings.get(MCRExternalStore.TYPE))
            .orElseGet(() -> MCRExternalStoreServiceUtils
                .getLegacyStoreType(MCRMetadataManager.retrieveMCRDerivate(derivateId)));
        return new MCRExternalStore(storeType, storeProviderSettings);
    }

    private static Map<String, String> loadStoreProviderSettings(MCRObjectID derivateId) {
        final MCRExternalStoreSettingsWrapper settingsWrapper = loadSettingsWrapper(derivateId);
        try {
            final String settingsMapString = decryptString(settingsWrapper.settings());
            return MCRExternalStoreServiceHelper.getMap(settingsMapString);
        } catch (IOException | MCRCryptKeyNoPermissionException | IllegalArgumentException e) {
            throw new MCRExternalStoreException("Error while processing settings wrapper", e);
        }
    }

    private static MCRExternalStoreSettingsWrapper loadSettingsWrapper(MCRObjectID derivateId) {
        try (InputStream inputStream = MCRExternalStoreServiceHelper.readFile(derivateId,
            STORE_PROVIDER_SETTINGS_FILENAME)) {
            return MCRExternalStoreServiceHelper.getSettingsWrapper(inputStream);
        } catch (IOException e) {
            throw new MCRExternalStoreException("Error while reading settings file", e);
        }
    }

    private static String encryptString(String input)
        throws MCRCryptKeyNoPermissionException, MCRCryptKeyFileNotFoundException {
        final MCRCipher chiper = MCRCipherManager.getCipher(getChiperFilePath());
        return chiper.encrypt(input);
    }

    private static String decryptString(String input)
        throws MCRCryptKeyNoPermissionException, MCRCryptKeyFileNotFoundException {
        final MCRCipher cipher = MCRCipherManager.getCipher(getChiperFilePath());
        return cipher.decrypt(input);
    }

    private static String getChiperFilePath() {
        return MCRConfiguration2.getStringOrThrow(PROPERTY_PEFIX + "StoreProviderSettings.Cipher");
    }

    /**
     * Ensures that a file of a store still matches its indexed file info.
     *
     * @param derivateId derivate id of the store
     * @param fileInfo indexed file info
     * @throws MCRExternalStoreIntegrityViolationException if the file is missing in the store or its checksum differs
     * @throws MCRExternalStoreUnavailableException if the store is not available
     */
    public void ensureFileIntegrity(MCRObjectID derivateId, MCRExternalStoreFileInfo fileInfo) {
        final String path = fileInfo.getAbsolutePath();
        final MCRExternalStoreFileInfo storeFileInfo;
        try {
            storeFileInfo = getStore(derivateId).getFileInfo(path);
        } catch (NoSuchFileException e) {
            throw new MCRExternalStoreIntegrityViolationException("File does not exist in store: " + path, e);
        } catch (IOException e) {
            throw new MCRExternalStoreUnavailableException("Error while reading file info: " + path, e);
        }
        if (!Objects.equals(fileInfo.checksum(), storeFileInfo.checksum())) {
            throw new MCRExternalStoreIntegrityViolationException("Checksum does not match: " + path);
        }
    }

    /**
     * Removes a store from the cache, so it is loaded again with current settings on next access.
     *
     * @param derivateId derivate id
     */
    static void evictStore(MCRObjectID derivateId) {
        synchronized (STORE_CACHE_LOCK) {
            STORE_CACHE.remove(derivateId.toString());
        }
    }

    private static final class InstanceHolder {
        private static final MCRExternalStoreService INSTANCE = new MCRExternalStoreService();
    }

}
