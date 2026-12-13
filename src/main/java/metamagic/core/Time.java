package metamagic.core;

/**
 * World-clock conventions (provisional, §7): the world ticks independently of
 * the player; 1 tick = 1 in-game minute. Tick rate in real time and action
 * durations are delegated/undecided — the UI currently advances 1 tick every
 * 500ms and lets the player pause/speed up. Longevity (§18) is stored as an
 * absolute expiry tick, so unit choices here must stay stable once worlds exist.
 */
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

    public static String formatClock(long tick) {
        long minuteOfDay = tick % TICKS_PER_DAY;
        long day = (tick / TICKS_PER_DAY) % 365 + 1;
        long year = tick / TICKS_PER_YEAR + 1;
        return String.format("Year %d, Day %d, %02d:%02d", year, day, minuteOfDay / 60, minuteOfDay % 60);
    }
}
