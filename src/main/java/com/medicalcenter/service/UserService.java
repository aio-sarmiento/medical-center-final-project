package com.medicalcenter.service;

import com.medicalcenter.exception.InvalidInputException;
import com.medicalcenter.exception.NotFoundException;
import com.medicalcenter.exception.UnauthorizedActionException;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;
import com.medicalcenter.repository.UserRepository;
import com.medicalcenter.util.PasswordHasher;
import com.medicalcenter.util.Validation;

import java.util.List;
import java.util.Optional;

/** Login and user accounts. Only the system administrator manages accounts. */
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** Same message for unknown user and wrong password, so a login screen never reveals which usernames exist. */
    public User login(String username, String password) {
        Optional<User> user = userRepository.findById(Validation.optionalText(username).toLowerCase());
        if (user.isEmpty() || password == null || !PasswordHasher.matches(password, user.get().getPasswordHash())) {
            throw new UnauthorizedActionException("Wrong username or password.");
        }
        return user.get();
    }

    public User createUser(User admin, String username, String fullName, UserRole role, String password) {
        Access.requireRole(admin, "manage user accounts", UserRole.ADMIN);
        if (password == null || password.length() < 6) {
            throw new InvalidInputException("Password must be at least 6 characters.");
        }
        User user = new User(username, fullName, role, PasswordHasher.hash(password));
        if (userRepository.findById(user.getUsername()).isPresent()) {
            throw new InvalidInputException("Username '" + user.getUsername() + "' is already taken.");
        }
        return userRepository.save(user);
    }

    public List<User> listUsers(User admin) {
        Access.requireRole(admin, "list user accounts", UserRole.ADMIN);
        return userRepository.findAll();
    }

    public User findByUsername(String username) {
        return userRepository.findById(Validation.optionalText(username).toLowerCase())
                .orElseThrow(() -> new NotFoundException("User", username));
    }

    public List<User> findSpecialists() {
        return userRepository.findAll().stream().filter(User::isSpecialist).toList();
    }
}
