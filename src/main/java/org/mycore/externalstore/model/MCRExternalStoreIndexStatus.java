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
package org.mycore.externalstore.model;

/**
 * Status of the file infos and the index of a store, which are created by a job.
 */
public enum MCRExternalStoreIndexStatus {

    /**
     * The file infos are being created, the file listing may be empty or outdated.
     */
    PENDING,

    /**
     * The file infos are created.
     */
    READY,

    /**
     * The file infos could not be created.
     */
    FAILED
}
