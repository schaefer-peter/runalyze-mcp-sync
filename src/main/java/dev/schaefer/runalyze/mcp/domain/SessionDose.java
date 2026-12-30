package dev.schaefer.runalyze.mcp.domain;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * Sport-specific structured dose of a training session.
 *
 * <p>Common parameters such as duration and intensity are shared, while sport-specific
 * parameters live on each concrete typed dose. An untyped key-value bag is intentionally
 * not used.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "doseType")
@JsonSubTypes({
        @JsonSubTypes.Type(value = RunningDose.class, name = "RUNNING"),
        @JsonSubTypes.Type(value = KettlebellDose.class, name = "KETTLEBELL"),
        @JsonSubTypes.Type(value = BodyweightDose.class, name = "BODYWEIGHT"),
        @JsonSubTypes.Type(value = YogaDose.class, name = "YOGA")
})
public sealed interface SessionDose
        permits RunningDose, KettlebellDose, BodyweightDose, YogaDose {

    /**
     * Returns the planned duration in minutes.
     *
     * @return duration in minutes
     */
    int durationMinutes();

    /**
     * Returns the intended session intensity.
     *
     * @return session intensity
     */
    Intensity intensity();
}
