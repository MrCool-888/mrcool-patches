package com.openbubbles.wear.patch;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

final class RcsNumbers {
    private static final Pattern FORMATTING = Pattern.compile("[ ()\\-.\\p{Zs}\\u200e\\u200f\\u2010-\\u2015]");
    private static final Pattern NUMBER = Pattern.compile("\\+?[0-9]{7,15}");

    private RcsNumbers() {}

    static String phone(String raw) {
        if (raw == null) return null;
        String value = raw.trim();
        if (value.regionMatches(true, 0, "tel:", 0, 4)) value = value.substring(4);
        value = FORMATTING.matcher(value).replaceAll("");
        if (value.startsWith("00") && value.length() > 9) value = "+" + value.substring(2);
        return NUMBER.matcher(value).matches() ? value : null;
    }

    static String key(String phone) {
        if (phone.startsWith("+")) phone = phone.substring(1);
        return phone.length() == 11 && phone.startsWith("1") ? phone.substring(1) : phone;
    }

    static List<String> visible(List<String> people, String self) {
        String normalizedSelf = phone(self);
        if (normalizedSelf == null || people.size() < 2) return people;

        String selfKey = key(normalizedSelf);
        int selfIndex = -1;
        for (int i = 0; i < people.size(); i++) {
            String candidate = phone(people.get(i));
            // An iMessage peer can be an Apple ID email. Reject unknown labels
            // and malformed addresses rather than presenting them as contacts.
            if (candidate == null) {
                if (people.size() == 2) {
                    String email = BridgeOps.normalizeAddress(people.get(i));
                    if (email == null || !email.contains("@")) return people;
                }
                continue;
            }
            if (key(candidate).equals(selfKey)) {
                if (selfIndex != -1) return people;
                selfIndex = i;
            }
        }
        if (selfIndex == -1) return people;
        List<String> visible = new ArrayList<>(people);
        visible.remove(selfIndex);
        return visible;
    }
}
