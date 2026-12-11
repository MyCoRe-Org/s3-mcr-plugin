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

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.NoSuchFileException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.mycore.common.config.MCRConfiguration2;
import org.mycore.externalstore.MCRExternalStoreConstants;
import org.mycore.externalstore.MCRExternalStoreProvider;
import org.mycore.externalstore.exception.MCRExternalStoreUnavailableException;
import org.mycore.externalstore.model.MCRExternalStoreFileInfo;
import org.mycore.externalstore.util.MCRExternalStoreUtils;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.http.apache5.Apache5HttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CommonPrefix;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

/**
 * An {@link MCRExternalStoreProvider} for s3 bucket.
 */
public class MCRExternalStoreS3Provider implements MCRExternalStoreProvider {

    /**
     * Maximum validity of a presigned url with signature version 4.
     */
    public static final Duration MAX_DOWNLOAD_URL_VALIDITY = Duration.ofDays(7);

    /**
     * Property with the endpoints a store may use, separated by comma. An endpoint with protocol, e.g.
     * {@code https://s3.example.org}, also restricts the protocol. If it is empty, any endpoint may be used.
     */
    public static final String ALLOWED_ENDPOINTS_PROPERTY = MCRExternalStoreConstants.PROPERTY_PREFIX
        + "s3.AllowedEndpoints";

    private static final String PROTOCOL_SEPARATOR = "://";

    private static final Logger LOGGER = LogManager.getLogger();

    private MCRExternalStoreS3Settings settings;

    private S3Client client;

    private S3Presigner presigner;

    /**
     * Ensures that a validity does not exceed {@link #MAX_DOWNLOAD_URL_VALIDITY}.
     *
     * @param validity validity of download urls
     * @throws IllegalArgumentException if the validity exceeds the maximum
     */
    public static void ensureValidDownloadUrlValidity(Duration validity) {
        if (validity.compareTo(MAX_DOWNLOAD_URL_VALIDITY) > 0) {
            throw new IllegalArgumentException("Download url validity " + validity + " exceeds maximum of "
                + MAX_DOWNLOAD_URL_VALIDITY + " for presigned s3 urls");
        }
    }

    /**
     * Ensures that an endpoint is one of the allowed endpoints. An allowed endpoint without protocol allows any
     * protocol, an allowed endpoint with protocol only this protocol.
     *
     * @param protocol protocol, used if the endpoint has none
     * @param endpoint endpoint, with or without protocol
     * @param allowedEndpoints allowed endpoints, any endpoint is allowed if it is empty
     * @throws IllegalArgumentException if the endpoint is not allowed
     */
    public static void ensureAllowedEndpoint(String protocol, String endpoint, List<String> allowedEndpoints) {
        if (allowedEndpoints.isEmpty()) {
            return;
        }
        final String url = getEndpointUrl(protocol, endpoint);
        final String host = url.substring(url.indexOf(PROTOCOL_SEPARATOR) + PROTOCOL_SEPARATOR.length());
        if (allowedEndpoints.stream()
            .noneMatch(a -> a.contains(PROTOCOL_SEPARATOR) ? a.equalsIgnoreCase(url) : a.equalsIgnoreCase(host))) {
            throw new IllegalArgumentException("Endpoint is not allowed: " + url);
        }
    }

    private static String getEndpointUrl(String protocol, String endpoint) {
        return endpoint.contains(PROTOCOL_SEPARATOR) ? endpoint : protocol + PROTOCOL_SEPARATOR + endpoint;
    }

    private static List<String> getAllowedEndpoints() {
        return MCRConfiguration2.getString(ALLOWED_ENDPOINTS_PROPERTY).stream()
            .flatMap(MCRConfiguration2::splitValue).toList();
    }

    @Override
    public void init(Map<String, String> settingsMap) {
        settings = MCRExternalStoreS3Settings.fromMap(settingsMap);
        client = createClient(settings);
        presigner = createPresigner(settings);
    }

    @Override
    public InputStream newInputStream(String path) throws IOException {
        return client.getObject(GetObjectRequest.builder().bucket(settings.bucket()).key(getKey(path)).build());
    }

    @Override
    public SeekableByteChannel newByteChannel(String path) throws IOException {
        return new MCRS3SeekableFileChannel(client, settings.bucket(), getKey(path));
    }

    @Override
    public MCRExternalStoreFileInfo getFileInfo(String path) throws IOException {
        final HeadObjectResponse object;
        try {
            object = headObject(path);
        } catch (AwsServiceException awsServiceException) {
            if (awsServiceException.statusCode() == 404) {
                final NoSuchFileException noSuchFileException = new NoSuchFileException(path);
                noSuchFileException.initCause(awsServiceException);
                throw noSuchFileException;
            }
            throw new MCRExternalStoreUnavailableException(getErrorMessage(awsServiceException),
                awsServiceException);
        } catch (SdkClientException sdkClientException) {
            throw new MCRExternalStoreUnavailableException("Endpoint is not reachable: " + settings.endpoint(),
                sdkClientException);
        }
        final String parentPath = MCRExternalStoreUtils.getParentPath(path);
        final String name = MCRExternalStoreUtils.getFileName(path);
        return new MCRExternalStoreFileInfo.Builder(name, parentPath)
            .checksum(removeQuotes(object.eTag()))
            .size(object.contentLength())
            .lastModified(toDate(object.lastModified()))
            .directory(false)
            .build();
    }

    @Override
    public List<MCRExternalStoreFileInfo> listFileInfos(String path) throws IOException {
        final ListObjectsV2Request listObjectsV2Request = ListObjectsV2Request.builder()
            .bucket(settings.bucket())
            .prefix(getKey(path))
            .delimiter("/")
            .build();
        return list(listObjectsV2Request);
    }

    @Override
    public List<MCRExternalStoreFileInfo> listFileInfosRecursive(String path) throws IOException {
        final ListObjectsV2Request listObjectsV2Request = ListObjectsV2Request.builder()
            .bucket(settings.bucket())
            .prefix(getKey(path))
            .build();
        final List<MCRExternalStoreFileInfo> result = list(listObjectsV2Request);
        final Set<MCRExternalStoreFileInfo> directories = new HashSet<>();
        for (MCRExternalStoreFileInfo file : result) {
            directories.addAll(MCRExternalStoreUtils.getDirectories(file.parentPath()));
        }
        result.addAll(directories);
        return result;
    }

    @Override
    public URL getDownloadUrl(String path, Duration validity) {
        ensureValidDownloadUrlValidity(validity);
        final GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
            .getObjectRequest(GetObjectRequest.builder().bucket(settings.bucket()).key(getKey(path)).build())
            .signatureDuration(validity)
            .build();
        return presigner.presignGetObject(presignRequest).url();
    }

    /**
     * {@inheritDoc}
     *
     * @throws IllegalArgumentException if the endpoint is not one of the allowed endpoints
     */
    @Override
    public void ensureReadAccess() {
        ensureAllowedEndpoint(settings.protocol(), settings.endpoint(), getAllowedEndpoints());
        try {
            client.headBucket(HeadBucketRequest.builder().bucket(settings.bucket()).build());
        } catch (AwsServiceException awsServiceException) {
            LOGGER.warn("Bucket head request failed", awsServiceException);
            if (awsServiceException.statusCode() == 403) {
                throw new MCRExternalStoreUnavailableException(getErrorMessage(awsServiceException),
                    awsServiceException);
            }
            if (awsServiceException.statusCode() == 404) {
                throw new MCRExternalStoreUnavailableException("Bucket does not exist: " + settings.bucket(),
                    awsServiceException);
            }
            throw new MCRExternalStoreUnavailableException("Test failed.", awsServiceException);
        } catch (SdkClientException sdkClientException) {
            LOGGER.warn("Bucket head request failed", sdkClientException);
            throw new MCRExternalStoreUnavailableException("Endpoint is not reachable: " + settings.endpoint(),
                sdkClientException);
        }
    }

    /**
     * Builds {@link S3Client} instance by given {@link MCRExternalStoreS3Settings}.
     *
     * @param settings the settings
     * @return the client
     */
    protected static S3Client createClient(MCRExternalStoreS3Settings settings) {
        return S3Client.builder()
            .endpointOverride(getEndpointUri(settings))
            .region(Region.of(settings.signingRegion()))
            .credentialsProvider(getCredentialsProvider(settings))
            .serviceConfiguration(getServiceConfiguration(settings))
            .httpClientBuilder(Apache5HttpClient.builder().useIdleConnectionReaper(false))
            .build();
    }

    /**
     * Builds {@link S3Presigner} instance by given {@link MCRExternalStoreS3Settings}.
     *
     * @param settings the settings
     * @return the presigner
     */
    protected static S3Presigner createPresigner(MCRExternalStoreS3Settings settings) {
        return S3Presigner.builder()
            .endpointOverride(getEndpointUri(settings))
            .region(Region.of(settings.signingRegion()))
            .credentialsProvider(getCredentialsProvider(settings))
            .serviceConfiguration(getServiceConfiguration(settings))
            .build();
    }

    private static URI getEndpointUri(MCRExternalStoreS3Settings settings) {
        return URI.create(getEndpointUrl(settings.protocol(), settings.endpoint()));
    }

    private static StaticCredentialsProvider getCredentialsProvider(MCRExternalStoreS3Settings settings) {
        return StaticCredentialsProvider.create(AwsBasicCredentials.create(settings.accessKey(),
            settings.secretKey()));
    }

    private static S3Configuration getServiceConfiguration(MCRExternalStoreS3Settings settings) {
        return S3Configuration.builder().pathStyleAccessEnabled(settings.pathStyleAccess()).build();
    }

    private static String getErrorMessage(AwsServiceException exception) {
        return Optional.ofNullable(exception.awsErrorDetails()).map(AwsErrorDetails::errorMessage)
            .orElseGet(exception::getMessage);
    }

    private static String removeQuotes(String eTag) {
        return eTag == null ? null : eTag.replace("\"", "");
    }

    private static Date toDate(Instant instant) {
        return instant == null ? null : Date.from(instant);
    }

    private List<MCRExternalStoreFileInfo> list(ListObjectsV2Request listObjectsV2Request) throws IOException {
        final List<MCRExternalStoreFileInfo> fileInfos = new ArrayList<>();
        ListObjectsV2Request request = listObjectsV2Request;
        ListObjectsV2Response response;
        do {
            response = client.listObjectsV2(request);
            response.contents().stream().map(this::toFileInfo).forEach(fileInfos::add);
            response.commonPrefixes().stream().map(CommonPrefix::prefix).map(this::toDirectoryInfo)
                .forEach(fileInfos::add);
            request = request.toBuilder().continuationToken(response.nextContinuationToken()).build();
        } while (Boolean.TRUE.equals(response.isTruncated()));
        return fileInfos;
    }

    /**
     * Maps {@link S3Object} to {@link MCRExternalStoreFileInfo}.
     *
     * @param object the object
     * @return file info
     */
    protected MCRExternalStoreFileInfo toFileInfo(S3Object object) {
        final String fileName = MCRExternalStoreUtils.getFileName(object.key());
        final String parentPath = removeDirectory(MCRExternalStoreUtils.getParentPath(object.key()));
        return new MCRExternalStoreFileInfo.Builder(fileName, parentPath)
            .size(object.size()).directory(false).lastModified(toDate(object.lastModified()))
            .checksum(removeQuotes(object.eTag())).build();
    }

    /**
     * Maps key to {@link MCRExternalStoreFileInfo}.
     *
     * @param key key
     * @return directory info
     */
    protected MCRExternalStoreFileInfo toDirectoryInfo(String key) {
        final String fileName = MCRExternalStoreUtils.getFileName(key);
        final String parentPath = removeDirectory(MCRExternalStoreUtils.getParentPath(key));
        return new MCRExternalStoreFileInfo.Builder(fileName, parentPath).directory(true)
            .build();
    }

    private HeadObjectResponse headObject(String path) {
        return client.headObject(HeadObjectRequest.builder().bucket(settings.bucket()).key(getKey(path)).build());
    }

    private String getKey(String path) {
        return Optional.ofNullable(settings.directory())
            .map(d -> MCRExternalStoreUtils.concatPaths(d, path)).orElse(path);
    }

    private String removeDirectory(String path) {
        return Optional.ofNullable(settings.directory()).map(d -> {
            final String fixedPath = path.substring(d.length());
            return (fixedPath.startsWith("/")) ? fixedPath.substring(1) : fixedPath;
        }).orElse(path);
    }

}
