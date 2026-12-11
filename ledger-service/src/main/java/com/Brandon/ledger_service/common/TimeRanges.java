package com.Brandon.ledger_service.common;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

// Month boundaries are computed in UTC throughout the service.
public final class TimeRanges {

    private TimeRanges() {
    }

    public static Instant startOf(YearMonth month) {
        return month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    public static Instant endOf(YearMonth month) {
        return startOf(month.plusMonths(1));
    }

    public static YearMonth currentMonth() {
        return YearMonth.now(ZoneOffset.UTC);
    }

    // The last instant of each of the previous `months` months, oldest first,
    // followed by "now" for the current month.
    public static List<Instant> monthEnds(int months) {
        int count = Math.max(1, Math.min(months, 36));
        YearMonth current = currentMonth();
        List<Instant> result = new ArrayList<>();
        for (int i = count - 1; i >= 1; i--) {
            result.add(endOf(current.minusMonths(i)).minusMillis(1));
        }
        result.add(Instant.now());
        return result;
    }
}
