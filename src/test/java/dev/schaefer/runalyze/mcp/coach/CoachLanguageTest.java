package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachLanguage;
import dev.schaefer.runalyze.mcp.config.CoachLanguageProducer;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CoachLanguageTest {

    @Test
    void resolvesSupportedLanguagesAndDefaultsUnsupportedOrMissingValuesToEnglish() {
        assertEquals(CoachLanguage.GERMAN, CoachLanguage.resolve("de"));
        assertEquals(CoachLanguage.GERMAN, CoachLanguage.resolve(" DE "));
        assertEquals(CoachLanguage.ENGLISH, CoachLanguage.resolve("en"));
        assertEquals(CoachLanguage.ENGLISH, CoachLanguage.resolve("EN"));
        assertEquals(CoachLanguage.ENGLISH, CoachLanguage.resolve("fr"));
        assertEquals(CoachLanguage.ENGLISH, CoachLanguage.resolve(""));
        assertEquals(CoachLanguage.ENGLISH, CoachLanguage.resolve(null));
        assertEquals(Locale.GERMAN, CoachLanguage.GERMAN.locale());
        assertEquals(Locale.ENGLISH, CoachLanguage.ENGLISH.locale());
    }

    @Test
    void messageResolutionFallsBackToEnglishForUnsupportedLocales() {
        CoachMessages unsupported = new CoachMessages(Locale.FRANCE);
        assertEquals(
                "Rest day per weekly rhythm: no training session scheduled; focus on recovery.",
                unsupported.text("summary.restDay"));
        assertEquals("Ruhetag laut Wochenrhythmus: keine Trainingseinheit geplant; Fokus auf Erholung.",
                new CoachMessages(CoachLanguage.GERMAN).text("summary.restDay"));
        assertEquals(
                "Rest day per weekly rhythm: no training session scheduled; focus on recovery.",
                new CoachMessages(CoachLanguage.ENGLISH).text("summary.restDay"));
    }

    @Test
    void producerFallsBackToEnglishForUnsupportedConfiguredValue() {
        assertEquals(CoachLanguage.GERMAN, new CoachLanguageProducer("de").coachLanguage());
        assertEquals(CoachLanguage.ENGLISH, new CoachLanguageProducer("en").coachLanguage());
        assertEquals(CoachLanguage.ENGLISH, new CoachLanguageProducer("fr").coachLanguage());
        assertEquals(CoachLanguage.ENGLISH, new CoachLanguageProducer("").coachLanguage());
    }
}
