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

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;
import org.mycore.externalstore.model.MCRExternalStoreIndexStatus;
import org.mycore.services.queuedjob.MCRJob;
import org.mycore.services.queuedjob.MCRJobStatus;

public class MCRExternalStoreCreateInfoJobActionTest {

    @Test
    public void testGetIndexStatus_noJobs() {
        assertEquals(MCRExternalStoreIndexStatus.READY, MCRExternalStoreCreateInfoJobAction.getIndexStatus(List.of()));
    }

    @Test
    public void testGetIndexStatus_finished() {
        assertEquals(MCRExternalStoreIndexStatus.READY, getIndexStatus(MCRJobStatus.FINISHED));
    }

    @Test
    public void testGetIndexStatus_pending() {
        assertEquals(MCRExternalStoreIndexStatus.PENDING, getIndexStatus(MCRJobStatus.NEW));
        assertEquals(MCRExternalStoreIndexStatus.PENDING, getIndexStatus(MCRJobStatus.PROCESSING));
        assertEquals(MCRExternalStoreIndexStatus.PENDING, getIndexStatus(MCRJobStatus.ERROR));
        assertEquals(MCRExternalStoreIndexStatus.PENDING, getIndexStatus(MCRJobStatus.MAX_TRIES, MCRJobStatus.NEW));
    }

    @Test
    public void testGetIndexStatus_failed() {
        assertEquals(MCRExternalStoreIndexStatus.FAILED, getIndexStatus(MCRJobStatus.MAX_TRIES));
        assertEquals(MCRExternalStoreIndexStatus.FAILED, getIndexStatus(MCRJobStatus.FINISHED, MCRJobStatus.MAX_TRIES));
    }

    @Test
    public void testGetIndexStatus_finishedAfterFailure() {
        assertEquals(MCRExternalStoreIndexStatus.READY, getIndexStatus(MCRJobStatus.MAX_TRIES, MCRJobStatus.FINISHED));
    }

    private static MCRExternalStoreIndexStatus getIndexStatus(MCRJobStatus... statuses) {
        final List<MCRJob> jobs = Arrays.stream(statuses).map(status -> {
            final MCRJob job = new MCRJob(MCRExternalStoreCreateInfoJobAction.class);
            job.setStatus(status);
            return job;
        }).toList();
        return MCRExternalStoreCreateInfoJobAction.getIndexStatus(jobs);
    }

}
