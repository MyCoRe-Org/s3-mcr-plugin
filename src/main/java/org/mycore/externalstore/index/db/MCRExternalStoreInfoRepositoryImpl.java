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

package org.mycore.externalstore.index.db;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.mycore.datamodel.metadata.MCRObjectID;
import org.mycore.externalstore.index.db.model.MCRExternalStoreFileInfoData;
import org.mycore.externalstore.index.db.model.MCRExternalStoreInfoData;

import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.TypedQuery;

/**
 * {@link MCRExternalStoreInfoRepository} implementation.
 */
public class MCRExternalStoreInfoRepositoryImpl extends MCRExternalStoreInfoRepository {

    private static final int BATCH_SIZE = 1000;

    private static final String PARAM_DERIVATE_ID = "derivateId";

    private static final String PARAM_PARENT_PATH = "parentPath";

    @Override
    public List<MCRExternalStoreInfoData> listAll() {
        return getEntityManager().createNamedQuery("MCRExternalStoreInfo.findAll", MCRExternalStoreInfoData.class)
            .getResultList();
    }

    @Override
    public Optional<MCRExternalStoreInfoData> findByDerivateId(MCRObjectID derivateId) {
        try {
            final TypedQuery<MCRExternalStoreInfoData> query = getEntityManager()
                .createNamedQuery("MCRExternalStoreInfo.findByDerivateId", MCRExternalStoreInfoData.class);
            query.setParameter(PARAM_DERIVATE_ID, derivateId);
            return Optional.of(query.getSingleResult());
        } catch (NoResultException e) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<MCRExternalStoreInfoData> find(long id) {
        return Optional.ofNullable(getEntityManager().find(MCRExternalStoreInfoData.class, id));
    }

    @Override
    public void insert(MCRExternalStoreInfoData object) {
        getEntityManager().persist(object);
    }

    @Override
    public void save(MCRExternalStoreInfoData object) {
        getEntityManager().merge(object);
    }

    @Override
    public void delete(MCRExternalStoreInfoData object) {
        final EntityManager entityManager = getEntityManager();
        entityManager.remove(entityManager.contains(object) ? object : entityManager.merge(object));
    }

    @Override
    public void cleanByDerivateId(MCRObjectID derivateId) {
        findByDerivateId(derivateId).ifPresent(storeInfo -> {
            final EntityManager entityManager = getEntityManager();
            entityManager.createNamedQuery("MCRExternalStoreInfo.deleteFileInfosByStoreInfo")
                .setParameter("storeInfo", storeInfo).executeUpdate();
            entityManager.createNamedQuery("MCRExternalStoreInfo.deleteById")
                .setParameter("id", storeInfo.getId()).executeUpdate();
            entityManager.detach(storeInfo);
        });
    }

    @Override
    public Optional<MCRExternalStoreFileInfoData> findFileInfo(MCRObjectID derivateId, String name, String parentPath) {
        try {
            final TypedQuery<MCRExternalStoreFileInfoData> query = getEntityManager().createNamedQuery(
                "MCRExternalStoreInfo.findFileInfoByDerivateIdAndPath", MCRExternalStoreFileInfoData.class);
            query.setParameter(PARAM_DERIVATE_ID, derivateId);
            query.setParameter("name", name);
            query.setParameter(PARAM_PARENT_PATH, parentPath);
            return Optional.of(query.getSingleResult());
        } catch (NoResultException e) {
            return Optional.empty();
        }
    }

    @Override
    public List<MCRExternalStoreFileInfoData> findFileInfos(MCRObjectID derivateId, String parentPath, int offset,
        int limit) {
        final TypedQuery<Long> idQuery = getEntityManager().createNamedQuery(
            "MCRExternalStoreInfo.findFileInfoIdsByDerivateIdAndParentPath", Long.class);
        idQuery.setParameter(PARAM_DERIVATE_ID, derivateId);
        idQuery.setParameter(PARAM_PARENT_PATH, parentPath);
        idQuery.setFirstResult(offset);
        if (limit < Integer.MAX_VALUE) {
            idQuery.setMaxResults(limit);
        }
        final List<Long> ids = idQuery.getResultList();
        final Map<Long, MCRExternalStoreFileInfoData> fileInfos = new HashMap<>();
        for (int i = 0; i < ids.size(); i += BATCH_SIZE) {
            getEntityManager().createNamedQuery("MCRExternalStoreInfo.findFileInfosByIds",
                MCRExternalStoreFileInfoData.class)
                .setParameter("ids", ids.subList(i, Math.min(i + BATCH_SIZE, ids.size()))).getResultList()
                .forEach(f -> fileInfos.put(f.getId(), f));
        }
        return ids.stream().map(fileInfos::get).toList();
    }

    @Override
    public long countFileInfos(MCRObjectID derivateId, String parentPath) {
        return getEntityManager().createNamedQuery("MCRExternalStoreInfo.countFileInfosByDerivateIdAndParentPath",
            Long.class).setParameter(PARAM_DERIVATE_ID, derivateId).setParameter(PARAM_PARENT_PATH, parentPath)
            .getSingleResult();
    }

    @Override
    public List<String> findFilePaths(MCRObjectID derivateId) {
        return getEntityManager().createNamedQuery("MCRExternalStoreInfo.findFilePathsByDerivateId", Object[].class)
            .setParameter(PARAM_DERIVATE_ID, derivateId).getResultList().stream()
            .map(r -> toPath((String) r[0], (String) r[1])).toList();
    }

    @Override
    public List<MCRExternalStoreFileInfoData> findFileInfosByFlag(MCRExternalStoreInfoData storeInfo, String flag) {
        return getEntityManager().createNamedQuery("MCRExternalStoreInfo.findFileInfosByStoreInfoAndFlag",
            MCRExternalStoreFileInfoData.class).setParameter("storeInfo", storeInfo).setParameter("flag", flag)
            .getResultList();
    }

    @Override
    public void deleteFileInfosByFlag(MCRExternalStoreInfoData storeInfo, String flag) {
        final List<Long> ids = getEntityManager().createNamedQuery(
            "MCRExternalStoreInfo.findFileInfoIdsByStoreInfoAndFlag", Long.class)
            .setParameter("storeInfo", storeInfo).setParameter("flag", flag).getResultList();
        for (int i = 0; i < ids.size(); i += BATCH_SIZE) {
            getEntityManager().createNamedQuery("MCRExternalStoreInfo.deleteFileInfosByIds")
                .setParameter("ids", ids.subList(i, Math.min(i + BATCH_SIZE, ids.size()))).executeUpdate();
        }
    }

    @Override
    public void insertFileInfos(MCRExternalStoreInfoData storeInfo, List<MCRExternalStoreFileInfoData> fileInfos) {
        final EntityManager entityManager = getEntityManager();
        for (int i = 0; i < fileInfos.size(); i += BATCH_SIZE) {
            final List<MCRExternalStoreFileInfoData> batch
                = fileInfos.subList(i, Math.min(i + BATCH_SIZE, fileInfos.size()));
            batch.forEach(f -> {
                f.setStoreInfo(storeInfo);
                entityManager.persist(f);
            });
            entityManager.flush();
            batch.forEach(entityManager::detach);
        }
    }

    private static String toPath(String parentPath, String name) {
        return parentPath == null || parentPath.isEmpty() ? name : parentPath + "/" + name;
    }

}
