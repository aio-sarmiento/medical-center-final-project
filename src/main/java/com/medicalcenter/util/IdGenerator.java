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
}
