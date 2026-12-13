package metamagic.sim;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Properties;

/** Provisional simulated seconds. Text rates are characters per second. */
public final class Durations {
    public enum Kind {
        MOVE(2), TAKE(2), DROP(1), LOOK(2), BREAK(6), PLANT(20),
        SPEAK(1), WRITE(2), READ(1), JOIN(90), ATTACK(6), RITUAL(120), WAIT(6),
        WANDER(6), ANIMAL(4), SPIRIT(5), HOST(8),
        SPEAK_RATE(12), WRITE_RATE(3), READ_RATE(18), CHECKPOINT(30);

        final int initial;
        Kind(int initial) { this.initial = initial; }
    }

    private final EnumMap<Kind, Integer> values = new EnumMap<>(Kind.class);

    public static Durations load(Path path) throws IOException {
        var settings = new Properties();
        try (var reader = Files.newBufferedReader(path)) { settings.load(reader); }
        Durations result = new Durations();
        for (String name : settings.stringPropertyNames()) {
            Kind key = Kind.valueOf(name);
            int value = Integer.parseInt(settings.getProperty(name).trim());
            if (value < 1 || value > 86400) throw new IllegalArgumentException(name + " must be 1..86400");
            result.values.put(key, value);
        }
        return result;
    }

    public int get(Kind key) { return values.getOrDefault(key, key.initial); }

    public long seconds(Kind key, String text) {
        int rate = switch (key) {
            case SPEAK -> get(Kind.SPEAK_RATE);
            case WRITE -> get(Kind.WRITE_RATE);
            case READ -> get(Kind.READ_RATE);
            default -> 0;
        };
        return get(key) + (rate == 0 ? 0L : Math.ceilDiv((long) text.length(), rate));
    }
}
