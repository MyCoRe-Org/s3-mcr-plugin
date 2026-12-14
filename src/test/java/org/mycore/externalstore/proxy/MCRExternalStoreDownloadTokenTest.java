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
package org.mycore.externalstore.proxy;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.time.Duration;
import java.time.Instant;

import org.junit.Before;
import org.junit.Test;
import org.mycore.common.MCRTestCase;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.externalstore.MCRExternalStoreDownloadProxies;
import org.mycore.externalstore.MCRExternalStoreTestUtils;
import org.mycore.frontend.jersey.MCRJWTUtil;

import com.auth0.jwt.JWT;

public class MCRExternalStoreDownloadTokenTest extends MCRTestCase {

    private static final Duration VALIDITY = Duration.ofMinutes(5);

    private static final String PATH = "dir/file.txt";

    private MCRObjectID derivateId;

    @Override
    @Before
    public void setUp() throws Exception {
        super.setUp();
        MCRExternalStoreTestUtils.initJWTSecret();
        derivateId = MCRObjectID.getInstance("mycore_derivate_00000001");
    }

    @Test
    public void testIsValid() {
        final String token = MCRExternalStoreDownloadToken.create(derivateId, PATH, VALIDITY);
        assertTrue(MCRExternalStoreDownloadToken.isValid(token, derivateId, PATH));
    }

    @Test
    public void testIsValid_downloadProxy() {
        final String token = MCRExternalStoreDownloadToken.create(derivateId, PATH, "gateway", VALIDITY);
        assertTrue(MCRExternalStoreDownloadToken.isValid(token, derivateId, PATH, "gateway"));
        assertFalse(MCRExternalStoreDownloadToken.isValid(token, derivateId, PATH));
        assertFalse(MCRExternalStoreDownloadToken.isValid(token, derivateId, PATH, "campus"));
    }

    @Test
    public void testIsValid_withoutDownloadProxy() {
        final String token = MCRExternalStoreDownloadToken.create(derivateId, PATH, VALIDITY);
        assertFalse(MCRExternalStoreDownloadToken.isValid(token, derivateId, PATH, null));
        assertThrows(NullPointerException.class, () -> MCRExternalStoreDownloadToken.create(derivateId, PATH, null,
            VALIDITY));
    }

    @Test
    public void testIsValid_internalTokenForDownloadProxy() {
        final String token = MCRExternalStoreDownloadToken.create(derivateId, PATH, VALIDITY);
        assertFalse(MCRExternalStoreDownloadToken.isValid(token, derivateId, PATH, "gateway"));
        assertTrue(MCRExternalStoreDownloadToken.isValid(token, derivateId, PATH,
            MCRExternalStoreDownloadProxies.INTERNAL));
    }

    @Test
    public void testIsValid_otherFile() {
        final String token = MCRExternalStoreDownloadToken.create(derivateId, PATH, VALIDITY);
        assertFalse(MCRExternalStoreDownloadToken.isValid(token, derivateId, "dir/other.txt"));
        assertFalse(MCRExternalStoreDownloadToken.isValid(token,
            MCRObjectID.getInstance("mycore_derivate_00000002"), PATH));
    }

    @Test
    public void testIsValid_expired() {
        final String token = MCRExternalStoreDownloadToken.create(derivateId, PATH, Duration.ofSeconds(-1));
        assertFalse(MCRExternalStoreDownloadToken.isValid(token, derivateId, PATH));
    }

    @Test
    public void testIsValid_invalidToken() {
        assertFalse(MCRExternalStoreDownloadToken.isValid(null, derivateId, PATH));
        assertFalse(MCRExternalStoreDownloadToken.isValid("", derivateId, PATH));
        assertFalse(MCRExternalStoreDownloadToken.isValid("invalid", derivateId, PATH));
        final String token = MCRExternalStoreDownloadToken.create(derivateId, PATH, VALIDITY);
        assertFalse(MCRExternalStoreDownloadToken.isValid(token + "x", derivateId, PATH));
    }

    @Test
    public void testIsValid_otherAudience() {
        final String sessionToken = JWT.create()
            .withAudience("mcr:session")
            .withSubject(derivateId.toString())
            .withClaim("mcr:path", PATH)
            .withExpiresAt(Instant.now().plus(VALIDITY))
            .sign(MCRJWTUtil.getJWTAlgorithm());
        assertFalse(MCRExternalStoreDownloadToken.isValid(sessionToken, derivateId, PATH));
    }

    @Test
    public void testIsValid_otherSecret() throws Exception {
        final String token = MCRExternalStoreDownloadToken.create(derivateId, PATH, VALIDITY);
        MCRExternalStoreTestUtils.initJWTSecret();
        assertFalse(MCRExternalStoreDownloadToken.isValid(token, derivateId, PATH));
    }

    @Test
    public void testWithoutSecret() throws Exception {
        final String token = MCRExternalStoreDownloadToken.create(derivateId, PATH, VALIDITY);
        final Field field = MCRJWTUtil.class.getDeclaredField("sharedSecret");
        field.setAccessible(true);
        field.set(null, null);
        assertFalse(MCRExternalStoreDownloadToken.isValid(token, derivateId, PATH));
        assertThrows(IllegalStateException.class,
            () -> MCRExternalStoreDownloadToken.create(derivateId, PATH, VALIDITY));
    }

}
