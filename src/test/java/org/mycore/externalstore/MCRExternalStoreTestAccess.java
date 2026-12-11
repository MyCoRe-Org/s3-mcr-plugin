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

import java.util.HashSet;
import java.util.Set;

import org.mycore.access.MCRAccessBaseImpl;
import org.mycore.access.MCRAccessManager;
import org.mycore.common.MCRSessionMgr;
import org.mycore.common.MCRSystemUserInformation;
import org.mycore.common.MCRUserInformation;

/**
 * Grants every permission except the denied ones.
 */
public class MCRExternalStoreTestAccess extends MCRAccessBaseImpl {

    private static final Set<String> DENIED = new HashSet<>();

    private static final Set<String> DENIED_FOR_GUEST = new HashSet<>();

    /**
     * Denies a privilege, except for {@link MCRSystemUserInformation#JANITOR}.
     *
     * @param privilege privilege
     */
    public static void deny(String privilege) {
        DENIED.add(privilege);
        MCRAccessManager.invalidPermissionCache(privilege);
    }

    /**
     * Denies a privilege for {@link MCRSystemUserInformation#GUEST}.
     *
     * @param privilege privilege
     */
    public static void denyGuest(String privilege) {
        DENIED_FOR_GUEST.add(privilege);
        MCRAccessManager.invalidPermissionCache(privilege);
    }

    /**
     * Grants all permissions.
     */
    public static void reset() {
        DENIED.clear();
        DENIED_FOR_GUEST.clear();
    }

    @Override
    public boolean checkPermission(String id, String permission) {
        return !isDenied(permission) && super.checkPermission(id, permission);
    }

    @Override
    public boolean checkPermission(String permission) {
        return !isDenied(permission) && super.checkPermission(permission);
    }

    private static boolean isDenied(String permission) {
        final MCRUserInformation userInformation = MCRSessionMgr.getCurrentSession().getUserInformation();
        return DENIED.contains(permission) && userInformation != MCRSystemUserInformation.JANITOR
            || DENIED_FOR_GUEST.contains(permission)
                && MCRSystemUserInformation.GUEST.getUserID().equals(userInformation.getUserID());
    }

}
