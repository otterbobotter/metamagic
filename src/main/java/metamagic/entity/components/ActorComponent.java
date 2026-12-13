package metamagic.entity.components;

import metamagic.entity.Component;
import metamagic.entity.EntityId;

import java.io.Serializable;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Capability to act (move, hold, speak...). Presence marks an actor;
 * spirits/objects gain it by gaining this component (§10).
 *
 * <p>Holding is provisional: §42 leaves inventory limits/hands/slots undecided,
 * so for now an actor simply holds a set of entities. Do not build on limits yet.
 */
public final class ActorComponent implements Component, Serializable {
    private static final long serialVersionUID = 1L;
    private final boolean playerCharacter;
    private final boolean animal;
    private final Set<EntityId> heldIds = new LinkedHashSet<>();

    public ActorComponent(boolean playerCharacter, boolean animal) {
        this.playerCharacter = playerCharacter;
        this.animal = animal;
    }
    public boolean isPlayerCharacter() { return playerCharacter; }
    public boolean isAnimal() { return animal; }
    public Set<EntityId> heldIds() { return Set.copyOf(heldIds); }
    public boolean holds(EntityId id) { return heldIds.contains(id); }
    public void hold(EntityId id) { heldIds.add(id); }
    public void release(EntityId id) { heldIds.remove(id); }
    public void clearHeld() { heldIds.clear(); }
}
