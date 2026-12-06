package com.medicalcenter.service;

import com.medicalcenter.exception.RecordLockedException;
import com.medicalcenter.exception.UnauthorizedActionException;
import com.medicalcenter.model.RecordLock;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.repository.LockRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

/**
 * Only one user may edit a patient record at a time (Appendix G).
 * A lock has an owner, a start and an expiry. An expired lock counts as free, so an abandoned
 * lock (someone closed the app without closing the record) never blocks others forever.
 * Read-only viewing is always allowed: it never touches the lock.
 */
public class LockService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final LockRepository lockRepository;
    private final Clock clock;
    private final Duration timeout;

    public LockService(LockRepository lockRepository, Clock clock, Duration timeout) {
        this.lockRepository = lockRepository;
        this.clock = clock;
        this.timeout = timeout;
    }

    /** Takes the lock, or renews it if this user already holds it. Fails if someone else holds a live lock. */
    public RecordLock acquire(String patientId, User user) {
        assertCanEdit(patientId, user);
        LocalDateTime now = LocalDateTime.now(clock);
        return lockRepository.save(new RecordLock(patientId, user.getUsername(), user.getFullName(), now, now.plus(timeout)));
    }

    /**
     * Called before every change to a patient or their cases. Passes when the record is free,
     * the lock has expired, or this user is the lock owner.
     */
    public void assertCanEdit(String patientId, User user) {
        Optional<RecordLock> lock = activeLock(patientId);
        if (lock.isPresent() && !lock.get().ownerUsername().equals(user.getUsername())) {
            throw new RecordLockedException("This patient's record is currently being edited by "
                    + lock.get().ownerName() + " (until " + TIME.format(lock.get().expiry())
                    + "). Please wait until the record becomes available.");
        }
    }

    /** Releases the lock. Only the owner (or an administrator) may release a live lock. */
    public void release(String patientId, User user) {
        Optional<RecordLock> lock = activeLock(patientId);
        if (lock.isPresent() && !lock.get().ownerUsername().equals(user.getUsername())
                && user.getRole() != UserRole.ADMIN) {
            throw new UnauthorizedActionException("Only " + lock.get().ownerName()
                    + " or an administrator can release this lock.");
        }
        lockRepository.deleteById(patientId);
    }

    /** Every lock that is still live, for the "records being edited" panel. */
    public List<RecordLock> activeLocks() {
        LocalDateTime now = LocalDateTime.now(clock);
        return lockRepository.findAll().stream().filter(lock -> !lock.isExpiredAt(now)).toList();
    }

    /** The lock on this record if it is still live; expired locks are treated as absent. */
    public Optional<RecordLock> activeLock(String patientId) {
        LocalDateTime now = LocalDateTime.now(clock);
        return lockRepository.findById(patientId).filter(lock -> !lock.isExpiredAt(now));
    }
}
