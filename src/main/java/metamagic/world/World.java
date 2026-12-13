package metamagic.world;

import metamagic.entity.Entity;
import metamagic.entity.EntityId;
import metamagic.entity.components.PositionComponent;
import metamagic.entity.components.ActorComponent;
import metamagic.entity.HistoryEntry;
import metamagic.foundation.Foundations;
import metamagic.foundation.Connection;
import metamagic.foundation.ConnectionKind;
import metamagic.foundation.KnowledgeEntry;
import metamagic.foundation.SovereigntyClaim;
import metamagic.foundation.Strength;
import metamagic.magic.InterpretationRecord;

import java.io.Serializable;
import java.util.*;

/**
 * The persistent world state (§47): entity registry, relationship graph
 * (Connections §17, Sovereignty §19, Knowledge §16), detailed maps, the
 * abstract region, the world clock, and interpretation history (§20).
 *
 * <p>World state is independent of any character (§5): characters die and are
 * replaced; the registry, histories, and maps remain. This class is the unit
 * of serialization for saves.
 */
public final class World implements Serializable {
    private static final long serialVersionUID = 1L;

    private final long seed;
    private final Region region;
    private final Map<String, LocalMap> maps = new LinkedHashMap<>();
    private final Map<EntityId, Entity> entities = new LinkedHashMap<>();
    private final List<Connection> connections = new ArrayList<>();
    private final List<SovereigntyClaim> sovereigntyClaims = new ArrayList<>();
    private final List<KnowledgeEntry> knowledge = new ArrayList<>();
    private final List<InterpretationRecord> interpretations = new ArrayList<>();
    private final List<String> recentNews = new ArrayList<>();      // distant events that may reach the player (§12)
    private final List<String> debugLog = new ArrayList<>();        // §49 developer-only, capped
    private long nextEntityId = 1;
    private long nowTick = 0;
    private EntityId currentPlayerCharacterId;
    private final Random rng;

    // Derived spatial indexes (rebuilt after deserialization; never the source of truth).
    // All position changes must go through placeEntity/moveEntity/clearPosition so these stay exact.
    private transient Map<String, Map<Pos, LinkedHashSet<EntityId>>> positionIndex;
    private transient Map<String, LinkedHashSet<EntityId>> mapIndex;

    public World(long seed, Region region) {
        this.seed = seed;
        this.region = region;
        this.rng = new Random(seed);
    }

    public long seed() { return seed; }
    public Region region() { return region; }
    public long now() { return nowTick; }
    // Existing saves and foundation dates use whole minutes. Old saves default to :00.
    private int second;
    public long seconds() { return nowTick * 60 + second; }
    public void advanceTo(long seconds) {
        if (seconds < seconds()) throw new IllegalArgumentException("Cannot rewind time");
        nowTick = seconds / 60;
        second = (int) (seconds % 60);
    }
    public Random rng() { return rng; }
    public EntityId currentPlayerCharacterId() { return currentPlayerCharacterId; }
    public void setCurrentPlayerCharacterId(EntityId id) { this.currentPlayerCharacterId = id; }

    // --- entities ---
    public Entity createEntity(String name) {
        Entity e = new Entity(new EntityId(nextEntityId++), name, nowTick);
        entities.put(e.id(), e);
        e.addHistory(nowTick, null, "came into being");
        return e;
    }
    public Optional<Entity> entity(EntityId id) { return Optional.ofNullable(entities.get(id)); }
    public Entity require(EntityId id) {
        Entity e = entities.get(id);
        if (e == null) throw new NoSuchElementException("no entity " + id);
        return e;
    }
    public Collection<Entity> entities() { return Collections.unmodifiableCollection(entities.values()); }
    public int entityCount() { return entities.size(); }

    /** Carried things share a location with their holder, never a separate map entry. */
    public PositionComponent location(Entity e) {
        var position = e.getComponent(PositionComponent.class);
        if (position != null) return position;
        for (Connection c : connections) {
            if (c.kind() != ConnectionKind.HELD_BY || !c.toId().equals(e.id())) continue;
            Entity holder = entities.get(c.fromId());
            if (holder == null) continue;
            ActorComponent ac = holder.getComponent(ActorComponent.class);
            if (ac != null && ac.holds(e.id())) return holder.getComponent(PositionComponent.class);
        }
        return null;
    }

    // Consumed ingredients leave evidence without staying in the simulation.
    private Map<EntityId, List<HistoryEntry>> archivedHistories;
    public List<HistoryEntry> historyOf(EntityId id) {
        Entity e = entities.get(id);
        if (e != null) return e.history();
        return archivedHistories == null ? List.of() : archivedHistories.getOrDefault(id, List.of());
    }

    public void removeEntity(EntityId id) {
        Entity e = entities.get(id);
        if (e == null) return;
        Foundations.detachOccupants(this, e, null);
        for (var c : connectionsInvolving(id)) {
            if (c.kind() == ConnectionKind.HELD_BY && c.toId().equals(id)) {
                var holder = require(c.fromId()).getComponent(ActorComponent.class);
                if (holder != null) holder.release(id);
            }
        }
        if (archivedHistories == null) archivedHistories = new HashMap<>();
        archivedHistories.put(id, List.copyOf(e.history()));
        detachFromIndex(e);
        entities.remove(id);
        connections.removeIf(c -> c.involves(id));
        sovereigntyClaims.removeIf(s -> s.targetId().equals(id) || s.holderId().equals(id));
    }

    // --- spatial index maintenance: the ONLY ways positions change ---

    private void ensureIndexes() {
        if (positionIndex == null || mapIndex == null) rebuildIndexes();
    }

    /** Rebuild derived indexes from the registry (called after load; also usable by tests to verify). */
    public void rebuildIndexes() {
        positionIndex = new HashMap<>();
        mapIndex = new HashMap<>();
        for (Entity e : entities.values()) attachToIndex(e);
    }

    private void attachToIndex(Entity e) {
        PositionComponent p = e.getComponent(PositionComponent.class);
        if (p == null) return;
        mapIndex.computeIfAbsent(p.mapId(), k -> new LinkedHashSet<>()).add(e.id());
        positionIndex.computeIfAbsent(p.mapId(), k -> new HashMap<>())
                .computeIfAbsent(p.pos(), k -> new LinkedHashSet<>()).add(e.id());
    }

    private void detachFromIndex(Entity e) {
        ensureIndexes();
        PositionComponent p = e.getComponent(PositionComponent.class);
        if (p == null) return;
        var onMap = mapIndex.get(p.mapId());
        if (onMap != null) { onMap.remove(e.id()); if (onMap.isEmpty()) mapIndex.remove(p.mapId()); }
        var byPos = positionIndex.get(p.mapId());
        if (byPos != null) {
            var atPos = byPos.get(p.pos());
            if (atPos != null) { atPos.remove(e.id()); if (atPos.isEmpty()) byPos.remove(p.pos()); }
            if (byPos.isEmpty()) positionIndex.remove(p.mapId());
        }
    }

    /** Place (or move) an entity, creating its PositionComponent if needed. Keeps indexes exact. */
    public void placeEntity(Entity e, String mapId, int x, int y) {
        ensureIndexes();
        detachFromIndex(e);
        PositionComponent p = e.getComponent(PositionComponent.class);
        if (p == null) {
            e.addComponent(new PositionComponent(mapId, x, y));
        } else {
            p.moveTo(mapId, x, y);
        }
        attachToIndex(e);
    }

    /** Move an already-positioned entity. */
    public void moveEntity(Entity e, String mapId, int x, int y) {
        placeEntity(e, mapId, x, y);
    }

    /** Remove an entity from the world map (held, bound, consumed-pending). */
    public void clearPosition(Entity e) {
        ensureIndexes();
        detachFromIndex(e);
        e.removeComponent(PositionComponent.class);
    }

    // --- maps / positions ---
    public void putMap(LocalMap map) { maps.put(map.id(), map); }
    public Optional<LocalMap> map(String mapId) { return Optional.ofNullable(maps.get(mapId)); }
    public LocalMap requireMap(String mapId) {
        LocalMap m = maps.get(mapId);
        if (m == null) throw new NoSuchElementException("no map " + mapId);
        return m;
    }
    public Collection<LocalMap> maps() { return Collections.unmodifiableCollection(maps.values()); }

    public List<Entity> entitiesAt(String mapId, Pos pos) {
        ensureIndexes();
        var byPos = positionIndex.get(mapId);
        if (byPos == null) return List.of();
        var ids = byPos.get(pos);
        if (ids == null) return List.of();
        List<Entity> out = new ArrayList<>(ids.size());
        for (EntityId id : ids) {
            Entity e = entities.get(id);
            if (e != null) out.add(e);
        }
        return out;
    }
    public List<Entity> entitiesOnMap(String mapId) {
        ensureIndexes();
        var ids = mapIndex.get(mapId);
        if (ids == null) return List.of();
        List<Entity> out = new ArrayList<>(ids.size());
        for (EntityId id : ids) {
            Entity e = entities.get(id);
            if (e != null) out.add(e);
        }
        out.sort(Comparator.comparingLong(e -> e.id().value())); // stable order for ticks/rendering
        return out;
    }

    // --- connections (§17) ---
    public Connection addConnection(EntityId from, EntityId to, ConnectionKind kind, Strength strength, String note) {
        Connection c = new Connection(from, to, kind, strength, nowTick, note);
        connections.add(c);
        return c;
    }
    public boolean hasConnection(EntityId from, EntityId to, ConnectionKind kind) {
        return connections.stream().anyMatch(c -> c.fromId().equals(from) && c.toId().equals(to) && c.kind() == kind);
    }
    public List<Connection> connections() { return Collections.unmodifiableList(connections); }
    public List<Connection> connectionsInvolving(EntityId id) {
        return connections.stream().filter(c -> c.involves(id)).toList();
    }
    public void removeConnection(Connection c) { connections.remove(c); }

    // --- sovereignty (§19) ---
    public void addSovereignty(SovereigntyClaim claim) { sovereigntyClaims.add(claim); }
    public List<SovereigntyClaim> claims() { return Collections.unmodifiableList(sovereigntyClaims); }
    public List<SovereigntyClaim> claimsOver(EntityId targetId) {
        return sovereigntyClaims.stream().filter(s -> s.targetId().equals(targetId)).toList();
    }
    public List<SovereigntyClaim> claimsBy(EntityId holderId) {
        return sovereigntyClaims.stream().filter(s -> s.holderId().equals(holderId)).toList();
    }
    public void removeSovereignty(SovereigntyClaim claim) { sovereigntyClaims.remove(claim); }

    // --- knowledge / information (§16) ---
    public void addKnowledge(KnowledgeEntry entry) {
        for (var known : knowledge) {
            if (known.observerId().equals(entry.observerId()) && known.subjectId().equals(entry.subjectId())
                    && known.kind() == entry.kind() && known.detail().equals(entry.detail())) return;
        }
        knowledge.add(entry);
    }
    public List<KnowledgeEntry> knowledge() { return Collections.unmodifiableList(knowledge); }
    public List<KnowledgeEntry> knowledgeBy(EntityId observerId) {
        return knowledge.stream().filter(k -> k.observerId().equals(observerId)).toList();
    }
    public List<KnowledgeEntry> knowledgeAbout(EntityId observerId, EntityId subjectId) {
        return knowledge.stream()
                .filter(k -> k.observerId().equals(observerId) && k.subjectId().equals(subjectId))
                .toList();
    }

    // --- interpretations, news, debug ---
    public void addInterpretation(InterpretationRecord record) { interpretations.add(record); }
    public List<InterpretationRecord> interpretations() { return Collections.unmodifiableList(interpretations); }
    public void addNews(String news) { recentNews.add(news); }
    public List<String> drainNews() {
        List<String> out = List.copyOf(recentNews);
        recentNews.clear();
        return out;
    }
    public void debug(String line) {
        debugLog.add("[t=" + nowTick + "] " + line);
        while (debugLog.size() > 300) debugLog.remove(0);
    }
    public List<String> debugLog() { return List.copyOf(debugLog); }
}
