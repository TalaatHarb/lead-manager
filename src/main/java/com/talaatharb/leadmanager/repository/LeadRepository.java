package com.talaatharb.leadmanager.repository;

import com.talaatharb.leadmanager.entity.SalesLead;
import org.mapdb.DB;
import org.mapdb.DBMaker;
import org.mapdb.Serializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentMap;

/**
 * MapDB-backed repository providing CRUD operations for {@link SalesLead}.
 * <p>
 * The database file is created in the user's home directory under
 * {@code .lead-manager/leads.db}.
 */
public class LeadRepository implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(LeadRepository.class);
    private static final String DB_FILE = System.getProperty("user.home") + "/.lead-manager/leads.db";

    private final DB db;
    private final ConcurrentMap<String, SalesLead> leadsMap;

    public LeadRepository() {
        this(Path.of(DB_FILE));
    }

    public LeadRepository(Path dbPath) {
        File dbFile = dbPath.toFile();
        File parent = dbFile.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IllegalStateException("Could not create lead storage directory: " + parent);
        }

        this.db = DBMaker.fileDB(dbFile)
                .fileChannelEnable()
                .transactionEnable()
                .closeOnJvmShutdown()
                .make();

        this.leadsMap = db.hashMap("leads", Serializer.STRING, Serializer.JAVA).createOrOpen();
        log.info("LeadRepository opened at {}", dbFile.getAbsolutePath());
    }

    /** Persist a new lead. */
    public synchronized SalesLead save(SalesLead lead) {
        saveAll(List.of(lead));
        log.debug("Saved lead {}", lead.getId());
        return lead;
    }

    /** Update an existing lead (same semantics as save). */
    public synchronized SalesLead update(SalesLead lead) {
        return save(lead);
    }

    /** Commit an import once; never leave a partially imported batch after a storage failure. */
    public synchronized void saveAll(List<SalesLead> leads) {
        leads.forEach(lead -> Objects.requireNonNull(lead, "lead"));
        try {
            for (SalesLead lead : leads) {
                lead.setUpdatedAt(LocalDateTime.now());
                leadsMap.put(lead.getId(), lead);
            }
            db.commit();
        } catch (RuntimeException e) {
            try {
                db.rollback();
            } catch (RuntimeException rollbackFailure) {
                e.addSuppressed(rollbackFailure);
            }
            throw e;
        }
    }

    /** Find a lead by its UUID. */
    public synchronized Optional<SalesLead> findById(String id) {
        return Optional.ofNullable(leadsMap.get(id));
    }

    /** Return all leads. */
    public synchronized List<SalesLead> findAll() {
        Collection<SalesLead> values = leadsMap.values();
        return new ArrayList<>(values);
    }

    /** Delete a lead by its UUID. Returns {@code true} if it existed. */
    public synchronized boolean deleteById(String id) {
        boolean removed = leadsMap.remove(id) != null;
        if (removed) {
            db.commit();
            log.debug("Deleted lead {}", id);
        }
        return removed;
    }

    /** Total number of persisted leads. */
    public synchronized long count() {
        return leadsMap.size();
    }

    @Override
    public synchronized void close() {
        db.close();
        log.info("LeadRepository closed");
    }
}
