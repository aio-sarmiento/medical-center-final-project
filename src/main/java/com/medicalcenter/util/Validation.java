package com.medicalcenter.util;

import com.medicalcenter.exception.InvalidInputException;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/** Small checks shared by the model and services. Each one throws InvalidInputException with the field name. */
public final class Validation {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^\\+?[0-9 ]{6,20}$");

    private Validation() {
    }

    public static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new InvalidInputException(field + " must not be blank.");
        }
        return value.trim();
    }

    /** Optional text: null becomes "", anything else is trimmed. */
    public static String optionalText(String value) {
        return value == null ? "" : value.trim();
    }

    public static String requireEmail(String value) {
        String email = requireText(value, "Email");
        if (!EMAIL.matcher(email).matches()) {
            throw new InvalidInputException("Email '" + email + "' is not a valid address.");
        }
        return email;
    }

    public static String requirePhone(String value) {
        String phone = requireText(value, "Phone");
        if (!PHONE.matcher(phone).matches()) {
            throw new InvalidInputException("Phone '" + phone + "' must contain only digits, spaces and an optional +.");
        }
        return phone;
    }

    public static <T> T requireNonNull(T value, String field) {
        if (value == null) {
            throw new InvalidInputException(field + " is required.");
        }
        return value;
    }

    public static BigDecimal requireNonNegative(BigDecimal amount, String field) {
        requireNonNull(amount, field);
        if (amount.signum() < 0) {
            throw new InvalidInputException(field + " cannot be negative.");
        }
        return amount;
    }

    public static BigDecimal requirePositive(BigDecimal amount, String field) {
        requireNonNull(amount, field);
        if (amount.signum() <= 0) {
            throw new InvalidInputException(field + " must be greater than zero.");
        }
        return amount;
    }
}
