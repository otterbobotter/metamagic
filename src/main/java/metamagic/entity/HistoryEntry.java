package metamagic.entity;

import java.io.Serializable;
import java.util.LinkedHashSet;
import java.util.Set;

/** One episode in an entity's history (§55: history matters; ownership changes never erase it). */
public final class HistoryEntry implements Serializable {
    private static final long serialVersionUID = 1L;
    private final long tick;
    private final EntityId actorId; // nullable: world/environment caused it
    private final String text;
    private final Set<String> contextTags = new LinkedHashSet<>();

    public HistoryEntry(long tick, EntityId actorId, String text, Set<String> contextTags) {
        this.tick = tick;
        this.actorId = actorId;
        this.text = text;
        if (contextTags != null) this.contextTags.addAll(contextTags);
    }

    public long tick() { return tick; }
    public EntityId actorId() { return actorId; }
    public String text() { return text; }
    public Set<String> contextTags() { return Set.copyOf(contextTags); }
    @Override public String toString() { return "[t=" + tick + "] " + text; }
}
