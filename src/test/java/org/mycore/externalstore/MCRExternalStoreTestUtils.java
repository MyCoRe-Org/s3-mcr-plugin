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

import java.lang.reflect.Field;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.util.Map;

import org.mycore.datamodel.classifications2.MCRCategoryDAOFactory;
import org.mycore.datamodel.classifications2.MCRCategoryID;
import org.mycore.datamodel.classifications2.MCRLabel;
import org.mycore.datamodel.classifications2.impl.MCRCategoryImpl;
import org.mycore.datamodel.metadata.MCRDerivate;
import org.mycore.datamodel.metadata.MCRMetaClassification;
import org.mycore.datamodel.metadata.MCRMetaIFS;
import org.mycore.datamodel.metadata.MCRMetaLinkID;
import org.mycore.datamodel.metadata.MCRMetadataManager;
import org.mycore.datamodel.metadata.MCRObject;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.externalstore.rest.MCRExternalStoreTestProvider;
import org.mycore.externalstore.rest.MCRExternalStoreTestSettingsDto;
import org.mycore.frontend.jersey.MCRJWTUtil;

import com.auth0.jwt.algorithms.Algorithm;

/**
 * Sets up stores with {@link MCRExternalStoreTestProvider} for tests based on a store test case.
 */
public final class MCRExternalStoreTestUtils {

    /**
     * Store type of {@link MCRExternalStoreTestProvider}.
     */
    public static final String STORE_TYPE = "test";

    /**
     * Id of a download proxy configured by the application.
     */
    /**
     * Id of a download proxy, whose url is empty.
     */
    public static final String EMPTY_DOWNLOAD_PROXY = "empty";

    public static final String DOWNLOAD_PROXY = "campus";

    /**
     * Url of {@link #DOWNLOAD_PROXY}.
     */
    public static final String DOWNLOAD_PROXY_URL = "https://proxy.example/s3";

    /**
     * Id of a download proxy with download tokens, which asks the resolve servlet.
     */
    public static final String TOKEN_DOWNLOAD_PROXY = "gateway";

    /**
     * Url of {@link #TOKEN_DOWNLOAD_PROXY}.
     */
    public static final String TOKEN_DOWNLOAD_PROXY_URL = "https://gateway.example";

    /**
     * Endpoint of {@link #TOKEN_DOWNLOAD_PROXY}, the one of the download urls of the test provider.
     */
    public static final String TOKEN_DOWNLOAD_PROXY_ENDPOINT = "https://download.example";

    /**
     * Key of {@link #TOKEN_DOWNLOAD_PROXY} for the resolve servlet.
     */
    public static final String TOKEN_DOWNLOAD_PROXY_KEY = "resolve-key";

    /**
     * Id of a download proxy with download tokens, but without endpoint.
     */
    public static final String UNBOUND_DOWNLOAD_PROXY = "unbound";

    /**
     * Url of the proxy servlet.
     */
    public static final String PROXY_SERVLET_URL = "https://repository.example/esp";

    /**
     * Category id of an ordinary derivate type.
     */
    public static final String CONTENT_CATEGORY_ID = "content";

    private MCRExternalStoreTestUtils() {
    }

    /**
     * Adds the properties for stores to the test properties.
     *
     * @param testProperties test properties
     */
    public static void addTestProperties(Map<String, String> testProperties) {
        testProperties.put("MCR.datadir", "%MCR.basedir%/data");
        testProperties.put("MCR.Persistence.LinkTable.Store.Class",
            "org.mycore.backend.hibernate.MCRHIBLinkTableStore");
        testProperties.put("MCR.Access.Class", MCRExternalStoreTestAccess.class.getName());
        testProperties.put("MCR.Access.AddDerivateDefaultRule", "false");
        testProperties.put("MCR.Metadata.Type.object", "true");
        testProperties.put("MCR.Metadata.Type.derivate", "true");
        testProperties.put("MCR.IFS.ContentStore.IFS2.BaseDir", "%MCR.datadir%/content");
        testProperties.put("MCR.Crypt.Cipher.external-store-settings.class", "org.mycore.crypt.MCRAESCipher");
        testProperties.put("MCR.Crypt.Cipher.external-store-settings.KeyFile", getKeyFile());
        testProperties.put("MCR.Crypt.Cipher.external-store-settings.EnableACL", "false");
        testProperties.put("MCR.ExternalStore.Service.StoreProviderSettings.Cipher", "external-store-settings");
        testProperties.put("MCR.ExternalStore.Service.ResolveArchives.MaxFileSize", "1000000");
        testProperties.put("MCR.ExternalStore.InfoIndex.Class",
            "org.mycore.externalstore.index.db.MCRExternalStoreDbStoreInfoIndex");
        testProperties.put("MCR.ExternalStore.MaxDownloadSize", "1000000");
        testProperties.put("MCR.ExternalStore.DownloadUrl.Validity", "PT1H");
        testProperties.put("MCR.ExternalStore." + STORE_TYPE + ".Provider.Class",
            MCRExternalStoreTestProvider.class.getName());
        testProperties.put("MCR.ExternalStore." + STORE_TYPE + ".Settings.Class",
            MCRExternalStoreTestSettingsDto.class.getName());
        testProperties.put("MCR.ExternalStore.ProxyServlet.Disabled", "false");
        testProperties.put("MCR.ExternalStore.ProxyServlet.Url", PROXY_SERVLET_URL);
        testProperties.put("MCR.ExternalStore.DownloadProxy." + DOWNLOAD_PROXY + ".Url", DOWNLOAD_PROXY_URL);
        testProperties.put("MCR.ExternalStore.DownloadProxy." + EMPTY_DOWNLOAD_PROXY + ".Url", "");
        testProperties.put("MCR.ExternalStore.DownloadProxy." + TOKEN_DOWNLOAD_PROXY + ".Url",
            TOKEN_DOWNLOAD_PROXY_URL);
        testProperties.put("MCR.ExternalStore.DownloadProxy." + TOKEN_DOWNLOAD_PROXY + ".Endpoint",
            TOKEN_DOWNLOAD_PROXY_ENDPOINT);
        testProperties.put("MCR.ExternalStore.DownloadProxy." + TOKEN_DOWNLOAD_PROXY + ".DownloadToken", "true");
        testProperties.put("MCR.ExternalStore.DownloadProxy." + TOKEN_DOWNLOAD_PROXY + ".ResolveKey",
            "old-key, " + TOKEN_DOWNLOAD_PROXY_KEY);
        testProperties.put("MCR.ExternalStore.DownloadProxy." + UNBOUND_DOWNLOAD_PROXY + ".Url",
            "https://unbound.example");
        testProperties.put("MCR.ExternalStore.DownloadProxy." + UNBOUND_DOWNLOAD_PROXY + ".DownloadToken", "true");
        // jobs are added, but not processed
        testProperties.put("MCR.QueuedJob.activated", "false");
    }

    /**
     * Creates the derivate types: the one of stores, the one of stores of the test store type which were created
     * before the store type was part of the settings, and {@link #CONTENT_CATEGORY_ID}.
     */
    /**
     * Initializes the JSON Web Token secret, which is otherwise initialized at the startup of the application.
     *
     * @throws ReflectiveOperationException if the secret cannot be set
     */
    public static void initJWTSecret() throws ReflectiveOperationException {
        final byte[] secret = new byte[64];
        new SecureRandom().nextBytes(secret);
        final Field field = MCRJWTUtil.class.getDeclaredField("sharedSecret");
        field.setAccessible(true);
        field.set(null, Algorithm.HMAC512(secret));
    }

    public static void createStoreTypeCategory() {
        final MCRCategoryImpl root = createCategory(MCRCategoryID.rootID(MCRExternalStoreService.CLASSIFICATION_ID));
        root.getChildren().add(createCategory(new MCRCategoryID(MCRExternalStoreService.CLASSIFICATION_ID,
            MCRExternalStoreService.CLASSIFICATION_CATEGORY_ID)));
        root.getChildren().add(createCategory(new MCRCategoryID(MCRExternalStoreService.CLASSIFICATION_ID,
            MCRExternalStoreService.LEGACY_CLASSIFICATION_CATEGORY_ID_PREFIX + STORE_TYPE)));
        root.getChildren().add(createCategory(new MCRCategoryID(MCRExternalStoreService.CLASSIFICATION_ID,
            CONTENT_CATEGORY_ID)));
        MCRCategoryDAOFactory.getInstance().addCategory(null, root);
    }

    /**
     * Creates a derivate of an object.
     *
     * @param objectId object id
     * @param derivateTypes category ids of the derivate types
     * @return derivate id
     * @throws Exception if the derivate cannot be created
     */
    public static MCRObjectID createDerivate(MCRObjectID objectId, String... derivateTypes) throws Exception {
        final MCRDerivate derivate = new MCRDerivate();
        derivate.setId(MCRMetadataManager.getMCRObjectIDGenerator().getNextFreeId("mycore_derivate"));
        derivate.setSchema("datamodel-derivate.xsd");
        final MCRMetaLinkID linkId = new MCRMetaLinkID();
        linkId.setSubTag("linkmeta");
        linkId.setReference(objectId, null, null);
        derivate.getDerivate().setLinkMeta(linkId);
        final MCRMetaIFS ifs = new MCRMetaIFS();
        ifs.setSubTag("internal");
        ifs.setSourcePath(null);
        derivate.getDerivate().setInternals(ifs);
        for (String derivateType : derivateTypes) {
            derivate.getDerivate().getClassifications().add(new MCRMetaClassification("classification", 0, null,
                MCRExternalStoreService.CLASSIFICATION_ID, derivateType));
        }
        MCRMetadataManager.create(derivate);
        return derivate.getId();
    }

    /**
     * Creates a store of the test store type for an object.
     *
     * @param objectId object id
     * @param downloadProxy id of the download proxy or null
     * @return derivate id of the store
     * @throws Exception if the store cannot be created
     */
    public static MCRObjectID createStore(MCRObjectID objectId, String downloadProxy) throws Exception {
        return MCRExternalStoreService.createStore(objectId, STORE_TYPE,
            Map.of(MCRExternalStoreTestProvider.BUCKET, "bucket"), downloadProxy, null);
    }

    /**
     * Creates a store like before the store type was part of the settings: its derivate type is
     * {@code external_store_test} and the settings have no type.
     *
     * @param objectId object id
     * @param settings settings of the store
     * @return derivate id of the store
     * @throws Exception if the store cannot be created
     */
    public static MCRObjectID createLegacyStore(MCRObjectID objectId, Map<String, String> settings)
        throws Exception {
        final MCRObjectID derivateId = createDerivate(objectId,
            MCRExternalStoreService.LEGACY_CLASSIFICATION_CATEGORY_ID_PREFIX + STORE_TYPE);
        MCRExternalStoreService.saveStoreProviderSettings(derivateId, settings);
        return derivateId;
    }

    /**
     * Creates an object.
     *
     * @return object id
     * @throws Exception if the object cannot be created
     */
    public static MCRObjectID createObject() throws Exception {
        final MCRObject object = new MCRObject();
        object.setSchema("noSchema");
        object.setId(MCRMetadataManager.getMCRObjectIDGenerator().getNextFreeId("mycore_object"));
        MCRMetadataManager.create(object);
        return object.getId();
    }

    private static MCRCategoryImpl createCategory(MCRCategoryID id) {
        final MCRCategoryImpl category = new MCRCategoryImpl();
        category.setId(id);
        category.getLabels().add(new MCRLabel("en", id.toString(), null));
        return category;
    }

    private static String getKeyFile() {
        try {
            return Paths.get(MCRExternalStoreTestUtils.class.getResource("/test.key").toURI()).toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

}
