package ch.local.reporter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

final class Schedule {
    private Schedule() {}

    static final class Window {
        final ZonedDateTime first;
        final ZonedDateTime last;

        Window(ZonedDateTime now, long maximumDelay) {
            first = now.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1);
            last = now.plus(Duration.ofMillis(maximumDelay)).truncatedTo(ChronoUnit.MINUTES);
        }

        List<LocalDate> days() {
            List<LocalDate> dates = new ArrayList<>();
            if (first.isAfter(last)) return dates;
            for (LocalDate day = first.toLocalDate(); !day.isAfter(last.toLocalDate()); day = day.plusDays(1)) {
                if (day.atStartOfDay(first.getZone()).toLocalDate().equals(day)) dates.add(day);
            }
            return dates;
        }

        ZonedDateTime startOf(LocalDate day) {
            return day.equals(first.toLocalDate()) ? first : day.atStartOfDay(first.getZone());
        }

        ZonedDateTime endOf(LocalDate day) {
            return day.equals(last.toLocalDate()) ? last : day.plusDays(1).atStartOfDay(first.getZone()).minusMinutes(1);
        }

        // Try both offsets during a repeated hour. An hour skipped by a clock change has no offset.
        List<ZonedDateTime> times(LocalDate day, int hour, int minute) {
            List<ZonedDateTime> times = new ArrayList<>();
            LocalDateTime target = day.atTime(hour, minute);
            for (ZoneOffset offset : first.getZone().getRules().getValidOffsets(target)) {
                ZonedDateTime candidate = ZonedDateTime.ofStrict(target, offset, first.getZone());
                if (!candidate.isBefore(first) && !candidate.isAfter(last)) times.add(candidate);
            }
            return times;
        }
    }
}
