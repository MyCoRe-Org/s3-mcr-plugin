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

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.frontend.jersey.MCRJWTUtil;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;

/**
 * Short-lived token that allows the proxy servlet to download a single file of a store.
 * <p>
 * The token is signed with the JSON Web Token secret of the application. Its audience differs from the audiences
 * of the REST API, so it cannot be used to authenticate anywhere else.
 */
public final class MCRExternalStoreDownloadToken {

    /**
     * Audience of the token.
     */
    public static final String AUDIENCE = "mcr:external-store-download";

    /**
     * Name of the query parameter of the proxy servlet that carries the token.
     */
    public static final String PARAMETER = "token";

    private static final String CLAIM_PATH = "mcr:path";

    private MCRExternalStoreDownloadToken() {
    }

    /**
     * Creates a token for the download of a file.
     *
     * @param derivateId derivate id of the store
     * @param path path of the file in the store
     * @param validity validity of the token
     * @return the token
     * @throws IllegalStateException if the JSON Web Token secret is not initialized
     */
    public static String create(MCRObjectID derivateId, String path, Duration validity) {
        final Instant now = Instant.now();
        return JWT.create()
            .withAudience(AUDIENCE)
            .withSubject(derivateId.toString())
            .withClaim(CLAIM_PATH, path)
            .withIssuedAt(now)
            .withExpiresAt(now.plus(validity))
            .sign(getAlgorithm());
    }

    /**
     * Checks if a token allows the download of a file.
     *
     * @param token the token
     * @param derivateId derivate id of the store
     * @param path path of the file in the store
     * @return true if the token is valid for the file
     */
    public static boolean isValid(String token, MCRObjectID derivateId, String path) {
        if (token == null || token.isEmpty()) {
            return false;
        }
        final Optional<Algorithm> algorithm = Optional.ofNullable(MCRJWTUtil.getJWTAlgorithm());
        if (algorithm.isEmpty()) {
            return false;
        }
        final DecodedJWT jwt;
        try {
            jwt = JWT.require(algorithm.get())
                .withAudience(AUDIENCE)
                .withSubject(derivateId.toString())
                .withClaimPresence(CLAIM_PATH)
                .build()
                .verify(token);
        } catch (JWTVerificationException e) {
            return false;
        }
        return Objects.equals(path, jwt.getClaim(CLAIM_PATH).asString()) && jwt.getExpiresAtAsInstant() != null;
    }

    private static Algorithm getAlgorithm() {
        return Optional.ofNullable(MCRJWTUtil.getJWTAlgorithm())
            .orElseThrow(() -> new IllegalStateException("JSON Web Token secret is not initialized"));
    }

}
