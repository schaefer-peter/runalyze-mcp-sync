package dev.schaefer.runalyze.mcp.domain;

import java.util.Locale;
import java.util.Optional;

/**
 * Shared parsing helpers for user-configured enum values.
 *
 * <p>Values are trimmed, upper-cased and have hyphens or spaces normalised to underscores
 * so configuration and API input use one consistent normalisation everywhere.
 */
public final class EnumParsing {

    private EnumParsing() {
    }

    /**
     * Normalises a raw enum value for case-insensitive lookup.
     *
     * @param rawValue raw configured value, may be {@code null}
     * @return normalised value, or an empty string for {@code null}
     */
    public static String normalize(String rawValue) {
        if (rawValue == null) {
            return "";
        }
        return rawValue.trim()
                .toUpperCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');
    }

    /**
     * Tries to parse an enum constant from a raw value.
     *
     * @param enumType enum type
     * @param rawValue raw configured value, may be {@code null}
     * @param <E>      enum type
     * @return matching constant, or empty when blank or unknown
     */
    public static <E extends Enum<E>> Optional<E> tryParse(Class<E> enumType, String rawValue) {
        String normalized = normalize(rawValue);
        if (normalized.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Enum.valueOf(enumType, normalized));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /**
     * Parses an enum constant from a raw value or fails with an explicit error.
     *
     * @param enumType enum type
     * @param rawValue raw configured value
     * @param label    human-readable label used in the error message
     * @param <E>      enum type
     * @return matching constant
     * @throws IllegalArgumentException if the value is blank or unknown
     */
    public static <E extends Enum<E>> E parse(Class<E> enumType, String rawValue, String label) {
        return tryParse(enumType, rawValue).orElseThrow(() -> new IllegalArgumentException(
                "Unknown " + label + " '" + rawValue + "'"));
    }
}
