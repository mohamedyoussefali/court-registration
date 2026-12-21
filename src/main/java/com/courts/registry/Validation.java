package com.courts.registry;

import java.util.Locale;

/** Name and phone rules, shared by the page and the API. */
final class Validation {

    private Validation() {
    }

    /** Trimmed, whitespace-collapsed display name, or null when it is not a usable name. */
    static String displayName(String raw) {
        if (raw == null) return null;
        String value = raw.replaceAll("\\s+", " ").trim();
        int length = value.codePointCount(0, value.length());
        if (length < 2 || length > 80) return null;
        return value;
    }

    /**
     * Comparison key for uniqueness: spacing, tatweel, diacritics and the hamza/alef spelling
     * variants collapse, so «أحمد» and «احمد» cannot both be registered.
     */
    static String nameKey(String name) {
        if (name == null) return "";
        String value = name.replace('\u0640', ' ').replaceAll("[\u064B-\u0652\u0670]", "");
        value = value.replace('\u0623', '\u0627')  // أ
                     .replace('\u0625', '\u0627')  // إ
                     .replace('\u0622', '\u0627')  // آ
                     .replace('\u0671', '\u0627')  // ٱ
                     .replace('\u0649', '\u064A')  // ى
                     .replace('\u0626', '\u064A')  // ئ
                     .replace('\u0624', '\u0648')  // ؤ
                     .replace('\u0629', '\u0647'); // ة
        return value.replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Exactly 11 digits. Arabic-Indic and Persian digits are accepted as typed and converted;
     * spaces, dashes, a leading plus and brackets are dropped; anything else rejects the number.
     */
    static String phone(String raw) {
        if (raw == null) return null;
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= '\u0660' && c <= '\u0669') {
                digits.append((char) ('0' + (c - '\u0660')));
            } else if (c >= '\u06F0' && c <= '\u06F9') {
                digits.append((char) ('0' + (c - '\u06F0')));
            } else if (c >= '0' && c <= '9') {
                digits.append(c);
            } else if (c == ' ' || c == '\u00A0' || c == '\u200F' || c == '\u200E'
                    || c == '-' || c == '\u2013' || c == '+' || c == '(' || c == ')' || c == '.') {
                // separator, ignored
            } else {
                return null;
            }
        }
        String value = digits.toString();
        return value.length() == 11 ? value : null;
    }
}
