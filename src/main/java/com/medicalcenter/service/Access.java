package com.medicalcenter.service;

import com.medicalcenter.exception.UnauthorizedActionException;
import com.medicalcenter.model.User;
import com.medicalcenter.model.UserRole;

import java.util.Arrays;

/** Role check used at the top of every service method that changes data. */
final class Access {

    private Access() {
    }

    static void requireRole(User user, String action, UserRole... allowed) {
        if (user == null || !Arrays.asList(allowed).contains(user.getRole())) {
            String who = user == null ? "Nobody is logged in, so you are" : user.getFullName() + " (" + user.getRole() + ") is";
            throw new UnauthorizedActionException(who + " not allowed to " + action + ".");
        }
    }
}
