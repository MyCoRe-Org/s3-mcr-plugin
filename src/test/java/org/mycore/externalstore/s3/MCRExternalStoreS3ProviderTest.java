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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.net.URL;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;

public class MCRExternalStoreS3ProviderTest {

    private MCRExternalStoreS3Provider provider;

    @Before
    public void setUp() {
        provider = new MCRExternalStoreS3Provider();
        provider.init(MCRExternalStoreS3SettingsTest.getSettingsMap());
    }

    @Test
    public void testGetDownloadUrl() {
        assertNotNull(provider.getDownloadUrl("file.txt", Duration.ofHours(1)));
    }

    @Test
    public void testGetDownloadUrl_pathStyle() {
        final URL url = provider.getDownloadUrl("file.txt", Duration.ofHours(1));
        assertEquals("https", url.getProtocol());
        assertEquals("endpoint", url.getHost());
        assertEquals("/bucket/directory/file.txt", url.getPath());
        assertTrue(url.getQuery().contains("X-Amz-Expires=3600"));
        assertTrue(url.getQuery().contains("X-Amz-Credential=accesskey%2F"));
        assertTrue(url.getQuery().contains("%2Ffoo%2Fs3%2Faws4_request"));
    }

    @Test
    public void testGetDownloadUrl_virtualHostStyle() {
        final Map<String, String> settingsMap = MCRExternalStoreS3SettingsTest.getSettingsMap();
        settingsMap.put(MCRExternalStoreS3Settings.PATH_STYLE_ACCESS, "false");
        provider.init(settingsMap);
        final URL url = provider.getDownloadUrl("file.txt", Duration.ofHours(1));
        assertEquals("bucket.endpoint", url.getHost());
        assertEquals("/directory/file.txt", url.getPath());
    }

    @Test
    public void testGetDownloadUrl_endpointWithProtocol() {
        final Map<String, String> settingsMap = MCRExternalStoreS3SettingsTest.getSettingsMap();
        settingsMap.put(MCRExternalStoreS3Settings.ENDPOINT, "http://s3.example.org:9000");
        provider.init(settingsMap);
        final URL url = provider.getDownloadUrl("file.txt", Duration.ofHours(1));
        assertEquals("http", url.getProtocol());
        assertEquals("s3.example.org", url.getHost());
        assertEquals(9000, url.getPort());
        assertEquals("/bucket/directory/file.txt", url.getPath());
    }

    @Test
    public void testGetDownloadUrl_maxValidity() {
        assertNotNull(provider.getDownloadUrl("file.txt", MCRExternalStoreS3Provider.MAX_DOWNLOAD_URL_VALIDITY));
    }

    @Test
    public void testGetDownloadUrl_validityTooLong() {
        final Duration validity = MCRExternalStoreS3Provider.MAX_DOWNLOAD_URL_VALIDITY.plusSeconds(1);
        assertThrows(IllegalArgumentException.class, () -> provider.getDownloadUrl("file.txt", validity));
    }

    @Test
    public void testEnsureAllowedEndpoint() {
        MCRExternalStoreS3Provider.ensureAllowedEndpoint("https", "s3.example.org", List.of());
        MCRExternalStoreS3Provider.ensureAllowedEndpoint("https", "S3.example.org",
            List.of("s3.example.org", "other.example"));
        MCRExternalStoreS3Provider.ensureAllowedEndpoint("http", "s3.example.org", List.of("s3.example.org"));
        final List<String> allowed = List.of("s3.example.org");
        assertThrows(IllegalArgumentException.class,
            () -> MCRExternalStoreS3Provider.ensureAllowedEndpoint("https", "internal:8080", allowed));
    }

    @Test
    public void testEnsureAllowedEndpoint_protocol() {
        final List<String> allowed = List.of("https://s3.example.org");
        MCRExternalStoreS3Provider.ensureAllowedEndpoint("HTTPS", "s3.example.org", allowed);
        MCRExternalStoreS3Provider.ensureAllowedEndpoint("http", "https://s3.example.org", allowed);
        assertThrows(IllegalArgumentException.class,
            () -> MCRExternalStoreS3Provider.ensureAllowedEndpoint("http", "s3.example.org", allowed));
        assertThrows(IllegalArgumentException.class,
            () -> MCRExternalStoreS3Provider.ensureAllowedEndpoint("https", "http://s3.example.org", allowed));
    }

    @Test
    public void testEnsureValidDownloadUrlValidity() {
        MCRExternalStoreS3Provider.ensureValidDownloadUrlValidity(MCRExternalStoreS3Provider.MAX_DOWNLOAD_URL_VALIDITY);
        final Duration validity = MCRExternalStoreS3Provider.MAX_DOWNLOAD_URL_VALIDITY.plusSeconds(1);
        assertThrows(IllegalArgumentException.class,
            () -> MCRExternalStoreS3Provider.ensureValidDownloadUrlValidity(validity));
    }

}
