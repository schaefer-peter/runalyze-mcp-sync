package dev.schaefer.runalyze.mcp.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DockerConfigConsistencyTest {

    private static final List<String> ENV_VARS = List.of(
            "RUNALYZE_MCP_URL",
            "RUNALYZE_MCP_API_KEY",
            "RUNALYZE_MCP_CONNECT_TIMEOUT_MS",
            "RUNALYZE_MCP_REQUEST_TIMEOUT_MS",
            "COACH_API_TOKEN",
            "COACH_DATA_DIR",
            "COACH_TIMEZONE",
            "COACH_LOCALE",
            "COACH_SCHEDULE_CRON",
            "COACH_SCHEDULE_RETRY_TIMES",
            "COACH_SCHEDULE_DEADLINE",
            "COACH_WEEKLY_RHYTHM_MONDAY",
            "COACH_WEEKLY_RHYTHM_TUESDAY",
            "COACH_WEEKLY_RHYTHM_WEDNESDAY",
            "COACH_WEEKLY_RHYTHM_THURSDAY",
            "COACH_WEEKLY_RHYTHM_FRIDAY",
            "COACH_WEEKLY_RHYTHM_SATURDAY",
            "COACH_WEEKLY_RHYTHM_SUNDAY",
            "COACH_READINESS_WEIGHT_SLEEP",
            "COACH_READINESS_WEIGHT_HRV",
            "COACH_READINESS_WEIGHT_LOAD",
            "COACH_READINESS_WEIGHT_SLEEP_TREND",
            "COACH_READINESS_WEIGHT_HRV_TREND",
            "COACH_READINESS_THRESHOLD_HIGH",
            "COACH_READINESS_THRESHOLD_MODERATE",
            "COACH_READINESS_HARD_SESSION_PENALTY",
            "COACH_READINESS_HARD_SESSION_DURATION_MINUTES",
            "COACH_READINESS_HARD_SESSION_LOAD",
            "COACH_READINESS_TREND_MIN_VALID_DAYS",
            "COACH_REQUIRED_METRICS",
            "COACH_DOSE_ADJUSTMENT_LOW_READINESS_ACTION");

    @Test
    void dockerComposeForwardsEnvExampleDocumentsAndReadmeListsAllCoachConfig() throws IOException {
        String compose = Files.readString(Path.of("docker-compose.yml"));
        String envExample = Files.readString(Path.of(".env.example"));
        String readme = Files.readString(Path.of("README.md"));

        for (String envVar : ENV_VARS) {
            assertTrue(Pattern.compile("(?m)^\\s+" + envVar + ":").matcher(compose).find(),
                    () -> "docker-compose.yml must forward " + envVar);
            assertTrue(Pattern.compile("(?m)^" + envVar + "=").matcher(envExample).find(),
                    () -> ".env.example must document " + envVar);
            assertTrue(readme.contains(envVar),
                    () -> "README.md must document " + envVar);
        }
    }

    @Test
    void applicationPropertiesPlaceholderEnvVarsAreDocumentedAndForwarded() throws IOException {
        String properties = Files.readString(Path.of("src/main/resources/application.properties"));
        String compose = Files.readString(Path.of("docker-compose.yml"));
        String envExample = Files.readString(Path.of(".env.example"));
        String readme = Files.readString(Path.of("README.md"));
        Matcher matcher = Pattern.compile("\\$\\{([A-Z][A-Z0-9_]+)").matcher(properties);
        while (matcher.find()) {
            String envVar = matcher.group(1);
            assertTrue(Pattern.compile("(?m)^\\s+" + envVar + ":").matcher(compose).find(),
                    () -> "docker-compose.yml must forward " + envVar);
            assertTrue(Pattern.compile("(?m)^" + envVar + "=").matcher(envExample).find(),
                    () -> ".env.example must document " + envVar);
            assertTrue(readme.contains(envVar), () -> "README.md must document " + envVar);
            assertFalse(envVar.isBlank());
        }
    }
}
