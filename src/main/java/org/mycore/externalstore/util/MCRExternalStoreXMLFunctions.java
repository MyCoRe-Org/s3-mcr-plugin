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

package org.mycore.externalstore.util;

import org.mycore.access.MCRAccessManager;
import org.mycore.common.MCRSystemUserInformation;

/**
 * Functions for stylesheets of the external store plugin.
 */
public final class MCRExternalStoreXMLFunctions {

    private MCRExternalStoreXMLFunctions() {
    }

    /**
     * Checks if a guest can read a derivate, e.g. download its files without login.
     *
     * @param derivateId derivate id
     * @return true if a guest has the read permission
     */
    public static boolean isGuestReadable(String derivateId) {
        return MCRAccessManager.checkPermission(MCRSystemUserInformation.GUEST,
            () -> MCRAccessManager.checkPermission(derivateId, MCRAccessManager.PERMISSION_READ));
    }

}
