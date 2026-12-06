package com.medicalcenter.service;

import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.exception.UnauthorizedActionException;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.repository.UserRepository;
import com.medicalcenter.util.PasswordHasher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    UserRepository userRepository;
    @InjectMocks
    UserService userService;

    private final User finance = new User("finance", "Anna Lopez", UserRole.FINANCE, PasswordHasher.hash("demo123"));

    @Test
    void login_correctPassword_returnsUser() {
        when(userRepository.findById("finance")).thenReturn(Optional.of(finance));

        assertEquals(finance, userService.login("Finance", "demo123"));
    }

    @Test
    void login_wrongPassword_throwsUnauthorized() {
        when(userRepository.findById("finance")).thenReturn(Optional.of(finance));

        assertThrows(UnauthorizedActionException.class, () -> userService.login("finance", "wrong"));
    }

    @Test
    void login_unknownUser_throwsSameUnauthorizedError() {
        when(userRepository.findById("ghost")).thenReturn(Optional.empty());

        assertThrows(UnauthorizedActionException.class, () -> userService.login("ghost", "demo123"));
    }

    @Test
    void passwordIsStoredHashed_notInPlainText() {
        assertNotEquals("demo123", finance.getPasswordHash());
    }

    @Test
    void createUser_byNonAdmin_isRejected() {
        assertThrows(UnauthorizedActionException.class, () -> userService.createUser(TestData.FINANCE,
                "drnew", "Dr. New", UserRole.DENTIST, "secret123"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void createUser_shortPassword_throwsInvalidInput() {
        assertThrows(InvalidInputException.class, () -> userService.createUser(TestData.ADMIN,
                "drnew", "Dr. New", UserRole.DENTIST, "123"));
    }
}
