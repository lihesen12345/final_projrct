package locker.util;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public final class TimeFormats {

    private static final DateTimeFormatter DISPLAY_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    public static final String EMPTY = "--";

    private TimeFormats() {

    }

    public static String format(long epochMillis) {
        if (epochMillis <= 0L) {
            return EMPTY;
        }
        return Instant.ofEpochMilli(epochMillis)
                .atZone(ZoneId.systemDefault())
                .format(DISPLAY_FORMAT);
    }
}
