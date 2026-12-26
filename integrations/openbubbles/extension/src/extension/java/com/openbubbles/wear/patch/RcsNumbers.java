package com.openbubbles.wear.patch;

import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

final class RcsNumbers {
    private static final Pattern FORMATTING = Pattern.compile("[ ()\\-.]");
    private static final Pattern NUMBER = Pattern.compile("\\+?[0-9]{7,15}");

    private RcsNumbers() {}

    static String phone(String raw) {
        if (raw == null) return null;
        String value = raw.trim();
        if (value.regionMatches(true, 0, "tel:", 0, 4)) value = value.substring(4);
        value = FORMATTING.matcher(value).replaceAll("");
        return NUMBER.matcher(value).matches() ? value : null;
    }

    private static String key(String phone) {
        if (phone.startsWith("+")) phone = phone.substring(1);
        return phone.length() == 11 && phone.startsWith("1") ? phone.substring(1) : phone;
    }

    static List<String> direct(List<String> people, String self) {
        if (self == null || people.size() != 2) return people;
        String first = phone(people.get(0)), second = phone(people.get(1));
        if (first == null || second == null) return people;
        boolean a = key(first).equals(key(self)), b = key(second).equals(key(self));
        if (a == b) return people;
        return Collections.singletonList(people.get(a ? 1 : 0));
    }
}
