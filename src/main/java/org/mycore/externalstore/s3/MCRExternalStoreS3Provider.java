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
import java.net.URL;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.NoSuchFileException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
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

import com.amazonaws.AmazonServiceException;
import com.amazonaws.ClientConfiguration;
import com.amazonaws.HttpMethod;
import com.amazonaws.Protocol;
import com.amazonaws.SdkClientException;
import com.amazonaws.auth.AWSCredentials;
import com.amazonaws.auth.AWSStaticCredentialsProvider;
import com.amazonaws.auth.BasicAWSCredentials;
import com.amazonaws.client.builder.AwsClientBuilder;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.AmazonS3ClientBuilder;
import com.amazonaws.services.s3.model.GeneratePresignedUrlRequest;
import com.amazonaws.services.s3.model.HeadBucketRequest;
import com.amazonaws.services.s3.model.ListObjectsV2Request;
import com.amazonaws.services.s3.model.ListObjectsV2Result;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.S3ObjectSummary;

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

    private AmazonS3 client;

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
        final String url = endpoint.contains(PROTOCOL_SEPARATOR) ? endpoint : protocol + PROTOCOL_SEPARATOR + endpoint;
        final String host = url.substring(url.indexOf(PROTOCOL_SEPARATOR) + PROTOCOL_SEPARATOR.length());
        if (allowedEndpoints.stream()
            .noneMatch(a -> a.contains(PROTOCOL_SEPARATOR) ? a.equalsIgnoreCase(url) : a.equalsIgnoreCase(host))) {
            throw new IllegalArgumentException("Endpoint is not allowed: " + url);
        }
    }

    private static List<String> getAllowedEndpoints() {
        return MCRConfiguration2.getString(ALLOWED_ENDPOINTS_PROPERTY).stream()
            .flatMap(MCRConfiguration2::splitValue).toList();
    }

    @Override
    public void init(Map<String, String> settingsMap) {
        settings = MCRExternalStoreS3Settings.fromMap(settingsMap);
        client = createClient(settings);
    }

    @Override
    public InputStream newInputStream(String path) throws IOException {
        return client.getObject(settings.bucket(), getKey(path)).getObjectContent();
    }

    @Override
    public SeekableByteChannel newByteChannel(String path) throws IOException {
        return new MCRS3SeekableFileChannel(client, settings.bucket(), getKey(path));
    }

    @Override
    public MCRExternalStoreFileInfo getFileInfo(String path) throws IOException {
        final ObjectMetadata metadata;
        try {
            metadata = getObjectMetadata(path);
        } catch (AmazonServiceException amazonServiceException) {
            if (amazonServiceException.getStatusCode() == 404) {
                final NoSuchFileException noSuchFileException = new NoSuchFileException(path);
                noSuchFileException.initCause(amazonServiceException);
                throw noSuchFileException;
            }
            throw new MCRExternalStoreUnavailableException(amazonServiceException.getErrorMessage(),
                amazonServiceException);
        } catch (SdkClientException sdkClientException) {
            throw new MCRExternalStoreUnavailableException("Endpoint is not reachable: " + settings.endpoint(),
                sdkClientException);
        }
        final String parentPath = MCRExternalStoreUtils.getParentPath(path);
        final String name = MCRExternalStoreUtils.getFileName(path);
        return new MCRExternalStoreFileInfo.Builder(name, parentPath)
            .checksum(metadata.getETag())
            .size(metadata.getContentLength())
            .lastModified(metadata.getLastModified())
            .directory(false)
            .build();
    }

    @Override
    public List<MCRExternalStoreFileInfo> listFileInfos(String path) throws IOException {
        final ListObjectsV2Request listObjectsV2Request = new ListObjectsV2Request()
            .withBucketName(settings.bucket())
            .withPrefix(getKey(path))
            .withDelimiter("/");
        return list(listObjectsV2Request);
    }

    @Override
    public List<MCRExternalStoreFileInfo> listFileInfosRecursive(String path) throws IOException {
        final ListObjectsV2Request listObjectsV2Request = new ListObjectsV2Request()
            .withBucketName(settings.bucket())
            .withPrefix(getKey(path));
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
        final GeneratePresignedUrlRequest generatePresignedUrlRequest
            = new GeneratePresignedUrlRequest(settings.bucket(), getKey(path)).withMethod(HttpMethod.GET)
                .withExpiration(Date.from(Instant.now().plus(validity)));
        return client.generatePresignedUrl(generatePresignedUrlRequest);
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
            client.headBucket(new HeadBucketRequest(settings.bucket()));
        } catch (AmazonServiceException amazonServiceException) {
            LOGGER.warn("Bucket head request failed", amazonServiceException);
            if (amazonServiceException.getStatusCode() == 403) {
                throw new MCRExternalStoreUnavailableException(amazonServiceException.getErrorMessage(),
                    amazonServiceException);
            }
            if (amazonServiceException.getStatusCode() == 404) {
                throw new MCRExternalStoreUnavailableException("Bucket does not exist: " + settings.bucket(),
                    amazonServiceException);
            }
            throw new MCRExternalStoreUnavailableException("Test failed.", amazonServiceException);
        } catch (SdkClientException sdkClientException) {
            LOGGER.warn("Bucket head request failed", sdkClientException);
            throw new MCRExternalStoreUnavailableException("Endpoint is not reachable: " + settings.endpoint(),
                sdkClientException);
        }
    }

    /**
     * Builds {@link AmazonS3} instance by given {@link MCRExternalStoreS3Settings}.
     *
     * @param settings the settings
     * @return the client
     */
    protected static AmazonS3 createClient(MCRExternalStoreS3Settings settings) {
        final ClientConfiguration clientConfig = new ClientConfiguration()
            .withProtocol(Protocol.valueOf(settings.protocol().toUpperCase(Locale.ROOT)));
        final AWSCredentials credentials = new BasicAWSCredentials(settings.accessKey(), settings.secretKey());
        final AmazonS3ClientBuilder builder = AmazonS3ClientBuilder.standard()
            .withEndpointConfiguration(
                new AwsClientBuilder.EndpointConfiguration(settings.endpoint(), settings.signingRegion()))
            .withPathStyleAccessEnabled(settings.pathStyleAccess())
            .withClientConfiguration(clientConfig)
            .withCredentials(new AWSStaticCredentialsProvider(credentials));
        return builder.build();
    }

    private List<MCRExternalStoreFileInfo> list(ListObjectsV2Request listObjectsV2Request) throws IOException {
        ListObjectsV2Result listObjectsV2Result = null;
        final List<MCRExternalStoreFileInfo> fileInfos = new ArrayList<>();
        do {
            if (listObjectsV2Result != null) {
                listObjectsV2Request.setContinuationToken(listObjectsV2Result.getNextContinuationToken());
            }
            listObjectsV2Result = client.listObjectsV2(listObjectsV2Request);
            listObjectsV2Result.getObjectSummaries().stream().map(this::toFileInfo).forEach(fileInfos::add);
            listObjectsV2Result.getCommonPrefixes().stream().map(this::toDirectoryInfo).forEach(fileInfos::add);
        } while (listObjectsV2Result.isTruncated());
        return fileInfos;
    }

    /**
     * Maps {@link S3ObjectSummary} to {@link MCRExternalStoreFileInfo}.
     *
     * @param summary the object summary
     * @return file info
     */
    protected MCRExternalStoreFileInfo toFileInfo(S3ObjectSummary summary) {
        final String fileName = MCRExternalStoreUtils.getFileName(summary.getKey());
        final String parentPath = removeDirectory(MCRExternalStoreUtils.getParentPath(summary.getKey()));
        return new MCRExternalStoreFileInfo.Builder(fileName, parentPath)
            .size(summary.getSize()).directory(false).lastModified(summary.getLastModified())
            .checksum(summary.getETag()).build();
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

    private ObjectMetadata getObjectMetadata(String path) {
        return client.getObjectMetadata(settings.bucket(), getKey(path));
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
