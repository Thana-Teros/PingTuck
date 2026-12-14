package ch.local.reporter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

final class Schedule {
    private Schedule() {}

    // During a clock change, skip nonexistent times and try both possible offsets.
    static ZonedDateTime next(ZonedDateTime now, int hour, int minute) {
        LocalDate day = now.toLocalDate();
        while (true) {
            LocalDateTime target = day.atTime(hour, minute);
            for (ZoneOffset offset : now.getZone().getRules().getValidOffsets(target)) {
                ZonedDateTime candidate = ZonedDateTime.ofStrict(target, offset, now.getZone());
                if (candidate.isAfter(now)) return candidate;
            }
            day = day.plusDays(1);
        }
    }
}
