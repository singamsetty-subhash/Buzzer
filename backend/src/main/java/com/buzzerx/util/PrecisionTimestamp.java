package com.buzzerx.util;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Utility for formatting java.time.Instant to exact 9-fractional-digit nanosecond representations.
 * Note: This represents exact server-received Instant precision, not physical cross-device sync accuracy.
 */
public record PrecisionTimestamp(
        long epochSeconds,
        int nanos,
        String isoString,
        String displayString
) {
    private static final DateTimeFormatter DISPLAY_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

    public static PrecisionTimestamp now() {
        return from(Instant.now());
    }

    public static PrecisionTimestamp from(Instant instant) {
        long epochSec = instant.getEpochSecond();
        int nano = instant.getNano();
        String display = DISPLAY_FMT.format(instant) + String.format(".%09d", nano);
        String iso = DateTimeFormatter.ISO_INSTANT.format(instant);
        return new PrecisionTimestamp(epochSec, nano, iso, display);
    }

    public static String formatFromParts(long epochSeconds, int nanos) {
        return from(Instant.ofEpochSecond(epochSeconds, nanos)).displayString();
    }

    public static String formatMicros(int nanos) {
        return String.format("%06d", nanos / 1_000);
    }

    public static String formatNanosPadded(int nanos) {
        return String.format("%09d", nanos);
    }
}
