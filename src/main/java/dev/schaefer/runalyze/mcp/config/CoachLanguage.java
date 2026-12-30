package dev.schaefer.runalyze.mcp.config;

import dev.schaefer.runalyze.mcp.domain.EnumParsing;

import java.util.Locale;

/**
 * Supported languages for user-facing recommendation text.
 *
 * <p>Supported configuration values are {@code de} (German, the default deployment
 * language) and {@code en} (English). Unsupported or missing values fall back to English.
 */
public enum CoachLanguage {

    GERMAN(Locale.GERMAN),
    ENGLISH(Locale.ENGLISH);

    /** Default configured language tag. */
    public static final String DEFAULT_TAG = "de";

    private final Locale locale;

    CoachLanguage(Locale locale) {
        this.locale = locale;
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
        String normalized = EnumParsing.normalize(rawValue);
        if (DEFAULT_TAG.equalsIgnoreCase(normalized)) {
            return GERMAN;
        }
        return ENGLISH;
    }
}
