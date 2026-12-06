package com.medicalcenter.service;

import com.medicalcenter.exception.AppointmentConflictException;
import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.exception.UnauthorizedActionException;
import com.medicalcenter.model.Appointment;
import com.medicalcenter.model.AppointmentStatus;
import com.medicalcenter.model.Specialty;
import com.medicalcenter.notification.NotificationSender;
import com.medicalcenter.repository.AppointmentRepository;
import com.medicalcenter.repository.PatientRepository;
import com.medicalcenter.repository.UserRepository;
import com.medicalcenter.util.IdGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceTest {

    private static final LocalDateTime TEN_THIRTY = LocalDateTime.of(2026, 11, 20, 10, 30);

    @Mock
    AppointmentRepository appointmentRepository;
    @Mock
    PatientRepository patientRepository;
    @Mock
    UserRepository userRepository;
    @Mock
    NotificationSender notificationSender;

    AppointmentService appointmentService;

    @BeforeEach
    void setUp() {
        appointmentService = new AppointmentService(appointmentRepository, patientRepository, userRepository,
                notificationSender, new IdGenerator());
    }

    /** Dr. Brown already has 10:30-11:15 booked. */
    private Appointment existing(AppointmentStatus status) {
        Appointment a = new Appointment("APT-0001", "PAT-0001", "drbrown", Specialty.DENTISTRY, TEN_THIRTY, 45, "Consultation");
        a.setStatus(status);
        return a;
    }

    private void givenPatientAndDentist() {
        when(patientRepository.findById("PAT-0001")).thenReturn(Optional.of(TestData.john()));
        when(userRepository.findById("drbrown")).thenReturn(Optional.of(TestData.BROWN));
    }

    @Test
    void book_freeSlot_savesPendingAppointmentInSpecialistsDepartment() {
        givenPatientAndDentist();
        when(appointmentRepository.findBySpecialist("drbrown")).thenReturn(List.of());

        Appointment a = appointmentService.book(TestData.RECEPTION, "PAT-0001", "drbrown", TEN_THIRTY, 45, "Initial consultation");

        assertEquals("APT-0001", a.getId());
        assertEquals(AppointmentStatus.PENDING, a.getStatus());
        assertEquals(Specialty.DENTISTRY, a.getDepartment());
        verify(appointmentRepository).save(a);
    }

    @Test
    void book_overlappingSlotForSameSpecialist_throwsConflict() {
        givenPatientAndDentist();
        when(appointmentRepository.findBySpecialist("drbrown")).thenReturn(List.of(existing(AppointmentStatus.CONFIRMED)));

        // 11:00-11:30 overlaps 10:30-11:15
        assertThrows(AppointmentConflictException.class, () -> appointmentService.book(TestData.RECEPTION,
                "PAT-0001", "drbrown", TEN_THIRTY.plusMinutes(30), 30, "Follow-up"));
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void book_backToBackSlot_isAllowed() {
        givenPatientAndDentist();
        when(appointmentRepository.findBySpecialist("drbrown")).thenReturn(List.of(existing(AppointmentStatus.CONFIRMED)));

        // 11:15 starts exactly when the other one ends
        Appointment a = appointmentService.book(TestData.RECEPTION, "PAT-0001", "drbrown",
                TEN_THIRTY.plusMinutes(45), 30, "Follow-up");

        assertEquals(AppointmentStatus.PENDING, a.getStatus());
    }

    @Test
    void book_overCancelledAppointment_isAllowed() {
        givenPatientAndDentist();
        when(appointmentRepository.findBySpecialist("drbrown")).thenReturn(List.of(existing(AppointmentStatus.CANCELLED)));

        Appointment a = appointmentService.book(TestData.RECEPTION, "PAT-0001", "drbrown", TEN_THIRTY, 45, "Follow-up");

        assertEquals(TEN_THIRTY, a.getStart());
    }

    @Test
    void book_withNonSpecialist_throwsInvalidInput() {
        when(patientRepository.findById("PAT-0001")).thenReturn(Optional.of(TestData.john()));
        when(userRepository.findById("finance")).thenReturn(Optional.of(TestData.FINANCE));

        assertThrows(InvalidInputException.class, () -> appointmentService.book(TestData.RECEPTION,
                "PAT-0001", "finance", TEN_THIRTY, 45, "Consultation"));
    }

    @Test
    void book_byDentist_isRejected() {
        assertThrows(UnauthorizedActionException.class, () -> appointmentService.book(TestData.BROWN,
                "PAT-0001", "drbrown", TEN_THIRTY, 45, "Consultation"));
    }

    @Test
    void reschedule_overlappingOnlyItsOwnOldSlot_isAllowed() {
        Appointment own = existing(AppointmentStatus.CONFIRMED);
        when(appointmentRepository.findById("APT-0001")).thenReturn(Optional.of(own));
        when(appointmentRepository.findBySpecialist("drbrown")).thenReturn(List.of(own));

        appointmentService.reschedule(TestData.RECEPTION, "APT-0001", TEN_THIRTY.plusMinutes(15), 45);

        assertEquals(TEN_THIRTY.plusMinutes(15), own.getStart());
    }

    @Test
    void changeStatus_ofCancelledAppointment_isRejected() {
        when(appointmentRepository.findById("APT-0001")).thenReturn(Optional.of(existing(AppointmentStatus.CANCELLED)));

        assertThrows(InvalidInputException.class, () -> appointmentService.changeStatus(TestData.RECEPTION,
                "APT-0001", AppointmentStatus.CONFIRMED));
    }

    @Test
    void changeStatus_specialistCannotUpdateAnotherSpecialistsAppointment() {
        when(appointmentRepository.findById("APT-0001")).thenReturn(Optional.of(existing(AppointmentStatus.CONFIRMED)));

        assertThrows(UnauthorizedActionException.class, () -> appointmentService.changeStatus(TestData.WILSON,
                "APT-0001", AppointmentStatus.COMPLETED));
    }

    @Test
    void sendReminder_sendsMessageToPatientEmail() {
        when(appointmentRepository.findById("APT-0001")).thenReturn(Optional.of(existing(AppointmentStatus.CONFIRMED)));
        givenPatientAndDentist();

        appointmentService.sendReminder("APT-0001");

        verify(notificationSender).send(eq("john@example.com"), contains("20/11/2026 at 10:30"));
    }
}
