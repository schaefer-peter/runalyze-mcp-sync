package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.config.CoachApiTokenConfig;
import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoachAuthConfigTest {

    @TempDir
    Path tempDir;

    @Test
    void rejectsBlankConfiguredApiToken() {
        assertThrows(IllegalArgumentException.class, () -> new CoachApiTokenConfig(""));
        assertThrows(IllegalArgumentException.class, () -> new CoachApiTokenConfig("   "));
        assertThrows(IllegalArgumentException.class, () -> new CoachApiTokenConfig(null));
    }

    @Test
    void acceptsOnlyExactConfiguredBearerToken() {
        CoachApiTokenConfig config = new CoachApiTokenConfig("  secret-api-token  ");

        assertTrue(config.authorizes("Bearer secret-api-token"));
        assertTrue(config.authorizes("bearer secret-api-token"));
        assertTrue(config.authorizes("BEARER   secret-api-token  "));
        assertFalse(config.authorizes("Bearer wrong-token"));
        assertFalse(config.authorizes("Bearer secret-api-token-extra"));
        assertFalse(config.authorizes("Basic secret-api-token"));
        assertFalse(config.authorizes("secret-api-token"));
        assertFalse(config.authorizes("Bearer "));
        assertFalse(config.authorizes(""));
        assertFalse(config.authorizes(null));
    }

    @Test
    void rejectsBlankConfiguredDataDirectory() {
        assertThrows(IllegalArgumentException.class, () -> CoachDataDirectory.parse(""));
        assertThrows(IllegalArgumentException.class, () -> CoachDataDirectory.parse("   "));
        assertThrows(IllegalArgumentException.class, () -> CoachDataDirectory.parse(null));
    }

    @Test
    void resolvesRelativeDataDirectoryAgainstWorkingDirectory() {
        CoachDataDirectory directory = CoachDataDirectory.parse(tempDir.toString());

        assertEquals(tempDir.toAbsolutePath().normalize(), directory.path());
    }
}
