package com.medicalcenter.util;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Hands out readable sequential IDs per prefix: PAT-0001, APT-0001, DEN-001, POD-001, AUD-001... */
public class IdGenerator {

    /** PREFIX-digits, e.g. PAT-0003. At most 9 digits, so the number always fits in an int. */
    private static final Pattern GENERATED_ID = Pattern.compile("([A-Z]+)-(\\d{1,9})");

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
        Matcher matcher = GENERATED_ID.matcher(id);
        if (matcher.matches()) {
            counters.merge(matcher.group(1), Integer.parseInt(matcher.group(2)), Math::max);
        }
    }
}
