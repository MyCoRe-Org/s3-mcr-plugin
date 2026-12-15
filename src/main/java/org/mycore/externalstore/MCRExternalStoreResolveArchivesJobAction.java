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

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.mycore.datamodel.metadata.MCRMetadataManager;
import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.services.queuedjob.MCRJob;
import org.mycore.services.queuedjob.MCRJobAction;
import org.mycore.services.queuedjob.MCRJobQueueManager;
import org.mycore.services.queuedjob.MCRJobStatus;

/**
 * A {@link MCRJobAction} which resolves the archives of a store and adds their entries to the index.
 * <p>
 * If an older job of the same store is waiting or running, the job is skipped. Otherwise, two jobs running at the
 * same time could both add the entries.
 */
public class MCRExternalStoreResolveArchivesJobAction extends MCRJobAction {

    private static final Logger LOGGER = LogManager.getLogger();

    private static final String DERIVATE_ID = "derivate_id";

    /**
     * Constructs new job action with job.
     *
     * @param job job
     */
    public MCRExternalStoreResolveArchivesJobAction(MCRJob job) {
        super(job);
    }

    /**
     * Creates new job with derivate id.
     *
     * @param derivateId derivate id
     * @return job
     */
    public static MCRJob createJob(MCRObjectID derivateId) {
        final MCRJob job = new MCRJob(MCRExternalStoreResolveArchivesJobAction.class);
        job.setParameter(DERIVATE_ID, derivateId.toString());
        return job;
    }

    /**
     * Returns the job parameters for a store derivate.
     *
     * @param derivateId derivate id
     * @return job parameters
     */
    public static Map<String, String> getParameters(MCRObjectID derivateId) {
        return Map.of(DERIVATE_ID, derivateId.toString());
    }

    @Override
    public boolean isActivated() {
        return true;
    }

    @Override
    public String name() {
        return getClass().getName();
    }

    @Override
    public void execute() throws ExecutionException {
        final MCRObjectID derivateId = MCRObjectID.getInstance(job.getParameter(DERIVATE_ID));
        if (!MCRMetadataManager.exists(derivateId)) {
            LOGGER.info("Skipping archives of external store {}, it has been deleted", derivateId);
            return;
        }
        if (hasOlderPendingJob(derivateId)) {
            LOGGER.info("Skipping archives of external store {}, an older job resolves them", derivateId);
            return;
        }
        try {
            MCRExternalStoreService.resolveArchives(derivateId);
        } catch (Exception e) {
            LOGGER.error("There was an error while resolving the archives of external store {}", derivateId);
            throw new ExecutionException(e);
        }
    }

    private boolean hasOlderPendingJob(MCRObjectID derivateId) {
        return MCRJobQueueManager.getInstance().getJobDAO().getJobs(MCRExternalStoreResolveArchivesJobAction.class,
            getParameters(derivateId), List.of(MCRJobStatus.NEW, MCRJobStatus.PROCESSING), null, null).stream()
            .anyMatch(j -> j.getId() < job.getId());
    }

    @Override
    public void rollback() {
        // nothing to rollback
    }

}
