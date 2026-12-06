package com.medicalcenter.service;

import com.medicalcenter.exception.RecordLockedException;
import com.medicalcenter.exception.UnauthorizedActionException;
import com.medicalcenter.model.RecordLock;
import com.medicalcenter.repository.LockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LockServiceTest {

    /** The clock is frozen at 10:30, as in Appendix G. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 20, 10, 30);

    @Mock
    LockRepository lockRepository;

    LockService lockService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        lockService = new LockService(lockRepository, clock, Duration.ofMinutes(15));
    }

    private static RecordLock brownsLock(LocalDateTime expiry) {
        return new RecordLock("PAT-0001", "drbrown", "Dr. Michael Brown", expiry.minusMinutes(15), expiry);
    }

    @Test
    void acquire_freeRecord_createsLockThatExpiresAfterTimeout() {
        when(lockRepository.findById("PAT-0001")).thenReturn(Optional.empty());
        when(lockRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        RecordLock lock = lockService.acquire("PAT-0001", TestData.BROWN);

        assertEquals("drbrown", lock.ownerUsername());
        assertEquals(NOW, lock.start());
        assertEquals(NOW.plusMinutes(15), lock.expiry()); // 10:30 -> 10:45
    }

    @Test
    void acquire_recordLockedByAnotherUser_throwsRecordLocked() {
        when(lockRepository.findById("PAT-0001")).thenReturn(Optional.of(brownsLock(NOW.plusMinutes(10))));

        RecordLockedException e = assertThrows(RecordLockedException.class,
                () -> lockService.acquire("PAT-0001", TestData.WILSON));
        assertTrue(e.getMessage().contains("Dr. Michael Brown"));
        verify(lockRepository, never()).save(any());
    }

    @Test
    void acquire_expiredLockOfAnotherUser_canBeTakenOver() {
        when(lockRepository.findById("PAT-0001")).thenReturn(Optional.of(brownsLock(NOW.minusMinutes(1))));
        when(lockRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        RecordLock lock = lockService.acquire("PAT-0001", TestData.WILSON);

        assertEquals("drwilson", lock.ownerUsername());
    }

    @Test
    void lock_isExpiredExactlyAtItsExpiryTime() {
        assertTrue(brownsLock(NOW).isExpiredAt(NOW));
    }

    @Test
    void assertCanEdit_ownerOfTheLockMayEdit() {
        when(lockRepository.findById("PAT-0001")).thenReturn(Optional.of(brownsLock(NOW.plusMinutes(10))));

        assertDoesNotThrow(() -> lockService.assertCanEdit("PAT-0001", TestData.BROWN));
    }

    @Test
    void release_byOwner_removesLock() {
        when(lockRepository.findById("PAT-0001")).thenReturn(Optional.of(brownsLock(NOW.plusMinutes(10))));

        lockService.release("PAT-0001", TestData.BROWN);

        verify(lockRepository).deleteById("PAT-0001");
    }

    @Test
    void release_byAnotherSpecialist_isRejected() {
        when(lockRepository.findById("PAT-0001")).thenReturn(Optional.of(brownsLock(NOW.plusMinutes(10))));

        assertThrows(UnauthorizedActionException.class, () -> lockService.release("PAT-0001", TestData.WILSON));
        verify(lockRepository, never()).deleteById(anyString());
    }

    @Test
    void release_byAdministrator_isAllowed() {
        when(lockRepository.findById("PAT-0001")).thenReturn(Optional.of(brownsLock(NOW.plusMinutes(10))));

        lockService.release("PAT-0001", TestData.ADMIN);

        verify(lockRepository).deleteById("PAT-0001");
    }

    @Test
    void activeLock_ignoresExpiredLock() {
        when(lockRepository.findById("PAT-0001")).thenReturn(Optional.of(brownsLock(NOW.minusMinutes(1))));

        assertTrue(lockService.activeLock("PAT-0001").isEmpty());
    }
}
