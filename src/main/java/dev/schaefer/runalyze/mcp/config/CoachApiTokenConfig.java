package dev.schaefer.runalyze.mcp.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Validated static bearer token configuration for coach API endpoints.
 *
 * <p>The token is compared in constant time. It is never logged or exposed through API
 * responses.
 *
 * @param token configured non-blank static bearer token
 */
public record CoachApiTokenConfig(String token) {

    private static final String BEARER_PREFIX = "Bearer ";

    public CoachApiTokenConfig {
        if (token == null || token.trim().isEmpty()) {
            throw new IllegalArgumentException("coach.api-token must not be blank");
        }
        token = token.trim();
    }

    /**
     * Checks whether an {@code Authorization} header carries the configured bearer token.
     *
     * @param authorizationHeader raw Authorization header value, may be {@code null}
     * @return {@code true} only for the exact configured bearer token
     */
    public boolean authorizes(String authorizationHeader) {
        if (authorizationHeader == null
                || authorizationHeader.length() < BEARER_PREFIX.length()
                || !authorizationHeader.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return false;
        }
        String presented = authorizationHeader.substring(BEARER_PREFIX.length()).trim();
        if (presented.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(
                token.getBytes(StandardCharsets.UTF_8),
                presented.getBytes(StandardCharsets.UTF_8));
    }
}
