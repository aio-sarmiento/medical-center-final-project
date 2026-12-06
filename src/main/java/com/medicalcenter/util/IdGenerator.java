package com.medicalcenter.util;

import java.util.HashMap;
import java.util.Map;

/** Hands out readable sequential IDs per prefix: PAT-0001, APT-0001, DEN-001, POD-001, AUD-001... */
public class IdGenerator {

    private final Map<String, Integer> counters = new HashMap<>();

    public String next(String prefix, int digits) {
        int number = counters.merge(prefix, 1, Integer::sum);
        return prefix + "-" + String.format("%0" + digits + "d", number);
    }

    /**
     * Tells the generator an ID that already exists (for example loaded from a JSON file), so the next ID
     * with that prefix is higher. After loading PAT-0003, next("PAT", 4) gives PAT-0004.
     * Values that are not PREFIX-number, such as usernames, are ignored.
     */
    public void remember(String id) {
        if (id == null) {
            return;
        }
        int dash = id.lastIndexOf('-');
        if (dash <= 0 || dash == id.length() - 1) {
            return;
        }
        try {
            int number = Integer.parseInt(id.substring(dash + 1));
            counters.merge(id.substring(0, dash), number, Math::max);
        } catch (NumberFormatException e) {
            // not a generated ID: nothing to remember
        }
    }
}
