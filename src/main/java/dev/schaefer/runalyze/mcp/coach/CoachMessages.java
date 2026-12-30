package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachLanguage;

import java.util.Locale;
import java.util.Objects;
import java.util.ResourceBundle;

/**
 * Resolves user-facing recommendation text from the German/English message bundles.
 *
 * <p>The base bundle is English and therefore also acts as the fallback for any key that
 * is missing from the selected language. Messages are formatted with invariant numeric
 * formatting so decimal separators stay stable across deployments.
 */
public final class CoachMessages {

    private static final String BUNDLE_NAME = "messages.messages";

    private final ResourceBundle bundle;

    /**
     * Creates a message resolver for a supported coach language.
     *
     * @param language configured coach language, must not be {@code null}
     */
    public CoachMessages(CoachLanguage language) {
        this(Objects.requireNonNull(language, "language must not be null").locale());
    }

    /**
     * Creates a message resolver for a locale, falling back to the English base bundle.
     *
     * @param locale locale used for bundle lookup, must not be {@code null}
     */
    public CoachMessages(Locale locale) {
        Objects.requireNonNull(locale, "locale must not be null");
        this.bundle = ResourceBundle.getBundle(
                BUNDLE_NAME,
                locale,
                ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
    }

    /**
     * Returns the resolved message template for the given key.
     *
     * @param key message key
     * @return message template or text
     */
    public String text(String key) {
        return bundle.getString(key);
    }

    /**
     * Resolves and formats a message with the given arguments.
     *
     * @param key       message key
     * @param arguments format arguments
     * @return formatted message
     */
    public String format(String key, Object... arguments) {
        return String.format(Locale.ROOT, bundle.getString(key), arguments);
    }
}
