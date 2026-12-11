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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Constructor;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;
import org.mycore.access.MCRAccessManager;
import org.mycore.common.MCRScopedSession;
import org.mycore.common.MCRSession;
import org.mycore.common.MCRSessionMgr;
import org.mycore.common.MCRStoreTestCase;
import org.mycore.common.MCRSystemUserInformation;
import org.mycore.common.MCRUserInformation;
import org.mycore.externalstore.MCRExternalStoreTestAccess;
import org.mycore.externalstore.MCRExternalStoreTestUtils;

public class MCRExternalStoreXMLFunctionsTest extends MCRStoreTestCase {

    private String derivateId;

    @Override
    protected Map<String, String> getTestProperties() {
        final Map<String, String> testProperties = super.getTestProperties();
        MCRExternalStoreTestUtils.addTestProperties(testProperties);
        return testProperties;
    }

    @Override
    @Before
    public void setUp() throws Exception {
        super.setUp();
        MCRExternalStoreTestAccess.reset();
        MCRExternalStoreTestUtils.createStoreTypeCategory();
        derivateId = MCRExternalStoreTestUtils.createStore(MCRExternalStoreTestUtils.createObject(), null).toString();
        final MCRSession session = MCRSessionMgr.getCurrentSession();
        if (!(session instanceof MCRScopedSession)) {
            MCRSessionMgr.releaseCurrentSession();
            MCRSessionMgr.setCurrentSession(new MCRScopedSession());
        }
        MCRSessionMgr.getCurrentSession().setUserInformation(MCRSystemUserInformation.SUPER_USER);
    }

    @Test
    public void testIsGuestReadable() {
        assertTrue(MCRExternalStoreXMLFunctions.isGuestReadable(derivateId));
    }

    @Test
    public void testIsGuestReadable_deniedForGuest() {
        MCRExternalStoreTestAccess.denyGuest(MCRAccessManager.PERMISSION_READ);
        final MCRUserInformation userInformation = MCRSessionMgr.getCurrentSession().getUserInformation();
        assertFalse(MCRExternalStoreXMLFunctions.isGuestReadable(derivateId));
        assertTrue(MCRAccessManager.checkPermission(derivateId, MCRAccessManager.PERMISSION_READ));
        assertEquals(userInformation, MCRSessionMgr.getCurrentSession().getUserInformation());
    }

    @Test
    public void testIsGuestReadable_unscopedSession() throws ReflectiveOperationException {
        final Constructor<MCRSession> constructor = MCRSession.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        MCRSessionMgr.releaseCurrentSession();
        MCRSessionMgr.setCurrentSession(constructor.newInstance());
        assertFalse(MCRExternalStoreXMLFunctions.isGuestReadable(derivateId));
    }

}
