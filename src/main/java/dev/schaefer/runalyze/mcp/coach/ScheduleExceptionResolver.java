package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;
import dev.schaefer.runalyze.mcp.domain.ScheduleDeviation;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionOutcome;
import dev.schaefer.runalyze.mcp.domain.Sport;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Resolves the effective schedule for a date from the recurring weekly rhythm and the
 * stored date-specific schedule exceptions.
 *
 * <p>The weekly rhythm remains the source for every unaffected date. Exceptions only
 * deviate the specific affected dates and never cascade or schedule catch-up sessions.
 * Deviation explanations are resolved from the message bundles.
 */
final class ScheduleExceptionResolver {

    private final WeeklyRhythm weeklyRhythm;
    private final CoachMessages messages;

    ScheduleExceptionResolver(WeeklyRhythm weeklyRhythm, CoachMessages messages) {
        this.weeklyRhythm = Objects.requireNonNull(weeklyRhythm, "weeklyRhythm must not be null");
        this.messages = Objects.requireNonNull(messages, "messages must not be null");
    }

    Resolution resolve(LocalDate date, List<ScheduleExceptionEntry> exceptions) {
        Objects.requireNonNull(date, "date must not be null");
        Objects.requireNonNull(exceptions, "exceptions must not be null");

        Optional<ScheduleExceptionEntry> direct = exceptions.stream()
                .filter(exception -> exception != null && date.equals(exception.date()))
                .findFirst();
        if (direct.isPresent()) {
            Optional<Resolution> resolved = resolveDirect(date, direct.get());
            if (resolved.isPresent()) {
                return resolved.get();
            }
        }

        Optional<ScheduleExceptionEntry> incomingMove = exceptions.stream()
                .filter(exception -> exception != null
                        && exception.outcome() == ScheduleExceptionOutcome.MOVE
                        && date.equals(exception.targetDate()))
                .findFirst();
        if (incomingMove.isPresent()) {
            Optional<Resolution> resolved = resolveIncomingMove(date, incomingMove.get());
            if (resolved.isPresent()) {
                return resolved.get();
            }
        }

        Optional<Sport> configured = weeklyRhythm.sportFor(date.getDayOfWeek());
        if (configured.isPresent()) {
            return new Resolution(false, configured.get(), null);
        }
        return new Resolution(true, null, null);
    }

    private Optional<Resolution> resolveDirect(LocalDate date, ScheduleExceptionEntry exception) {
        Optional<Sport> rhythmSport = weeklyRhythm.sportFor(date.getDayOfWeek());
        if (rhythmSport.isEmpty()) {
            return Optional.empty();
        }
        Sport sourceSport = rhythmSport.get();
        return Optional.of(switch (exception.outcome()) {
            case SKIP -> new Resolution(false, null, new ScheduleDeviation(
                    ScheduleExceptionOutcome.SKIP,
                    date,
                    null,
                    sourceSport,
                    null,
                    messages.format(
                            "deviation.skip",
                            messages.sportLabel(sourceSport),
                            date,
                            messages.dayLabel(date.getDayOfWeek()))));
            case MOVE -> new Resolution(false, null, new ScheduleDeviation(
                    ScheduleExceptionOutcome.MOVE,
                    date,
                    exception.targetDate(),
                    sourceSport,
                    null,
                    messages.format(
                            "deviation.moveSource",
                            messages.sportLabel(sourceSport),
                            date,
                            messages.dayLabel(date.getDayOfWeek()),
                            exception.targetDate())));
            case SUBSTITUTE -> new Resolution(false, exception.sport(), new ScheduleDeviation(
                    ScheduleExceptionOutcome.SUBSTITUTE,
                    date,
                    null,
                    sourceSport,
                    exception.sport(),
                    messages.format(
                            "deviation.substitute",
                            messages.sportLabel(exception.sport()),
                            messages.sportLabel(sourceSport),
                            date,
                            messages.dayLabel(date.getDayOfWeek()))));
        });
    }

    private Optional<Resolution> resolveIncomingMove(LocalDate date, ScheduleExceptionEntry move) {
        Optional<Sport> sourceSport = weeklyRhythm.sportFor(move.date().getDayOfWeek());
        if (sourceSport.isEmpty()) {
            return Optional.empty();
        }
        Sport movedSport = sourceSport.get();
        String targetNote = weeklyRhythm.sportFor(date.getDayOfWeek())
                .map(displaced -> messages.format(
                        "deviation.targetNote.supersedes", messages.sportLabel(displaced)))
                .orElse(messages.text("deviation.targetNote.restDay"));
        String explanation = messages.format(
                "deviation.moveTarget",
                messages.sportLabel(movedSport),
                move.date(),
                messages.dayLabel(move.date().getDayOfWeek()),
                date,
                messages.dayLabel(date.getDayOfWeek()),
                targetNote);
        return Optional.of(new Resolution(false, movedSport, new ScheduleDeviation(
                ScheduleExceptionOutcome.MOVE,
                move.date(),
                date,
                movedSport,
                movedSport,
                explanation)));
    }

    /**
     * Effective schedule for one date.
     *
     * @param restDay   whether the weekly rhythm configures a rest day
     * @param sport     effective sport, {@code null} on rest days or skipped dates
     * @param deviation applied exception deviation, {@code null} when unaffected
     */
    record Resolution(boolean restDay, Sport sport, ScheduleDeviation deviation) {
    }
}
