package metamagic.core;

/** Absolute dates use minutes for save compatibility. Action durations use seconds. */
public final class Time {
    private Time() {}
    public static final long TICKS_PER_HOUR = 60;
    public static final long TICKS_PER_DAY = 24 * TICKS_PER_HOUR;
    public static final long TICKS_PER_YEAR = 365 * TICKS_PER_DAY;

    public static long yearsFromNow(long nowTick, double years) {
        return nowTick + Math.round(years * TICKS_PER_YEAR);
    }

    /** Years + remaining-days summary for debug views (expiry is hidden in normal play). */
    public static String describeDurationTicks(long ticks) {
        if (ticks < TICKS_PER_HOUR) return ticks + " minutes";
        if (ticks < TICKS_PER_DAY) return (ticks / TICKS_PER_HOUR) + " hours";
        long years = ticks / TICKS_PER_YEAR;
        long days = (ticks % TICKS_PER_YEAR) / TICKS_PER_DAY;
        if (years > 0) return years + " years" + (days > 0 ? " " + days + " days" : "");
        return ((ticks % TICKS_PER_YEAR) / TICKS_PER_DAY) + " days";
    }

    public static String formatClock(long seconds) {
        long tick = seconds / 60;
        long minuteOfDay = tick % TICKS_PER_DAY;
        long day = (tick / TICKS_PER_DAY) % 365 + 1;
        long year = tick / TICKS_PER_YEAR + 1;
        return String.format("Year %d, Day %d, %02d:%02d:%02d", year, day, minuteOfDay / 60, minuteOfDay % 60, seconds % 60);
    }
}
