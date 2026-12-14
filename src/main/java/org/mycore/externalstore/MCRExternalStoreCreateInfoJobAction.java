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
import org.mycore.externalstore.model.MCRExternalStoreIndexStatus;
import org.mycore.services.queuedjob.MCRJob;
import org.mycore.services.queuedjob.MCRJobAction;
import org.mycore.services.queuedjob.MCRJobStatus;

/**
 * A {@link MCRJobAction} which creates and saves job info.
 */
public class MCRExternalStoreCreateInfoJobAction extends MCRJobAction {

    private static final Logger LOGGER = LogManager.getLogger();

    /**
     * Derivate id property name.
     */
    private static final String DERIVATE_ID = "derivate_id";

    /**
     * Constucts new job action with job.
     *
     * @param job job
     */
    public MCRExternalStoreCreateInfoJobAction(MCRJob job) {
        super(job);
    }

    /**
     * Creates new job with derivate id.
     *
     * @param derivateId derivate id
     * @return job
     */
    public static MCRJob createJob(MCRObjectID derivateId) {
        final MCRJob job = new MCRJob(MCRExternalStoreCreateInfoJobAction.class);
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

    /**
     * Derives the status of the file infos or the archive entries of a store from the jobs which create them.
     * <p>
     * A job with status {@link MCRJobStatus#ERROR} is retried, so the store is pending.
     *
     * @param jobs jobs of the store ordered by creation date
     * @return status
     */
    public static MCRExternalStoreIndexStatus getIndexStatus(List<MCRJob> jobs) {
        if (jobs.stream().map(MCRJob::getStatus).anyMatch(MCRExternalStoreCreateInfoJobAction::isPending)) {
            return MCRExternalStoreIndexStatus.PENDING;
        }
        if (!jobs.isEmpty() && jobs.get(jobs.size() - 1).getStatus() == MCRJobStatus.MAX_TRIES) {
            return MCRExternalStoreIndexStatus.FAILED;
        }
        return MCRExternalStoreIndexStatus.READY;
    }

    private static boolean isPending(MCRJobStatus status) {
        return status == MCRJobStatus.NEW || status == MCRJobStatus.PROCESSING || status == MCRJobStatus.ERROR;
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
        final MCRObjectID derivateId = getDerivateId();
        if (!MCRMetadataManager.exists(derivateId)) {
            LOGGER.info("Skipping external store {}, it has been deleted", derivateId);
            return;
        }
        LOGGER.debug("Embedding external store to {}", derivateId);
        try {
            MCRExternalStoreService.createStoreInfo(derivateId);
            LOGGER.debug("Finished embedding external store to {}", derivateId);
        } catch (Exception e) {
            LOGGER.error("There was an Error while embedding external store to {}", derivateId);
            throw new ExecutionException(e);
        }
    }

    @Override
    public void rollback() {
        // nothing to rollback
    }

    private MCRObjectID getDerivateId() {
        return MCRObjectID.getInstance(job.getParameter(DERIVATE_ID));
    }

}
