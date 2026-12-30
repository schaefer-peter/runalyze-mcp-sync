package dev.schaefer.runalyze.mcp.config;

import java.util.Locale;

/**
 * Supported languages for user-facing recommendation text.
 *
 * <p>Supported configuration values are {@code de} (German, the default deployment
 * language) and {@code en} (English). Unsupported or missing values fall back to English.
 */
public enum CoachLanguage {

    GERMAN("de", Locale.GERMAN),
    ENGLISH("en", Locale.ENGLISH);

    private final String tag;
    private final Locale locale;

    CoachLanguage(String tag, Locale locale) {
        this.tag = tag;
        this.locale = locale;
    }

    /**
     * Returns the language tag of this supported language.
     *
     * @return language tag ({@code de} or {@code en})
     */
    public String tag() {
        return tag;
    }

    /**
     * Returns the locale used for message bundle lookup.
     *
     * @return message bundle locale
     */
    public Locale locale() {
        return locale;
    }

    /**
     * Resolves a configured language value.
     *
     * <p>Only {@code de} and {@code en} are supported (case-insensitive, trimmed). Any
     * other value, including blank or {@code null}, falls back to English.
     *
     * @param rawValue configured locale value, may be {@code null}
     * @return supported coach language
     */
    public static CoachLanguage resolve(String rawValue) {
        if (rawValue == null) {
            return ENGLISH;
        }
        String normalized = rawValue.trim().toLowerCase(Locale.ROOT);
        if ("de".equals(normalized)) {
            return GERMAN;
        }
        return ENGLISH;
    }
}
