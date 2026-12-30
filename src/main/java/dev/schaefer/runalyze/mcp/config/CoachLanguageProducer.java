package dev.schaefer.runalyze.mcp.config;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Binds the configured recommendation language during application startup.
 *
 * <p>The default is German. Unsupported or blank values fall back to English rather than
 * blocking startup.
 */
@ApplicationScoped
public class CoachLanguageProducer {

    private final CoachLanguage language;

    @Inject
    public CoachLanguageProducer(
            @ConfigProperty(name = "coach.locale", defaultValue = CoachLanguage.DEFAULT_TAG) String locale) {
        this.language = CoachLanguage.resolve(locale);
    }

    /**
     * Exposes the resolved coach language.
     *
     * @return configured or fallback coach language
     */
    @Produces
    @Singleton
    public CoachLanguage coachLanguage() {
        return language;
    }
}
