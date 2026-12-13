package metamagic.entity;

import java.io.Serializable;
import java.util.*;

/**
 * A thing in the world: player, NPC, spirit, chair, tree — all the same underlying
 * model (§10). Identity + name + components + history. Relationships/connections
 * live in the World graph (§13: Connection is a relationship, not a number on an entity).
 */
public final class Entity implements Serializable {
    private static final long serialVersionUID = 1L;

    private final EntityId id;
    private String name;
    private final long createdTick;
    private final Map<Class<? extends Component>, Component> components = new HashMap<>();
    private final List<HistoryEntry> history = new ArrayList<>();
    /** True once a player has encountered/affected it — promotes it to Persistent LOD (§12). */
    private boolean playerTouched;

    public Entity(EntityId id, String name, long createdTick) {
        this.id = Objects.requireNonNull(id);
        this.name = Objects.requireNonNull(name);
        this.createdTick = createdTick;
    }

    public EntityId id() { return id; }
    public String name() { return name; }
    public void setName(String name) { this.name = Objects.requireNonNull(name); }
    public long createdTick() { return createdTick; }
    public boolean playerTouched() { return playerTouched; }
    public void markPlayerTouched() { this.playerTouched = true; }

    public <C extends Component> C addComponent(C component) {
        components.put(component.getClass(), component);
        return component;
    }
    public <C extends Component> C getComponent(Class<C> type) {
        return type.cast(components.get(type));
    }
    public boolean hasComponent(Class<? extends Component> type) {
        return components.containsKey(type);
    }
    public void removeComponent(Class<? extends Component> type) { components.remove(type); }
    public Collection<Component> components() { return Collections.unmodifiableCollection(components.values()); }

    public void addHistory(long tick, EntityId actorId, String text) {
        history.add(new HistoryEntry(tick, actorId, text, Set.of()));
    }
    public void addHistory(long tick, EntityId actorId, String text, Set<String> contextTags) {
        history.add(new HistoryEntry(tick, actorId, text, contextTags));
    }
    public List<HistoryEntry> history() { return Collections.unmodifiableList(history); }

    @Override public String toString() { return name + " " + id; }
}
