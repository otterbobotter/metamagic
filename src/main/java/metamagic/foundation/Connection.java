package metamagic.foundation;

import metamagic.entity.EntityId;

import java.io.Serializable;
import java.util.Objects;

/** A directed, qualified relationship between two entities (§17). */
public final class Connection implements Serializable {
    private static final long serialVersionUID = 1L;
    private final EntityId fromId;
    private final EntityId toId;
    private final ConnectionKind kind;
    private Strength strength;
    private final long createdTick;
    private String note;

    public Connection(EntityId fromId, EntityId toId, ConnectionKind kind, Strength strength, long createdTick, String note) {
        this.fromId = Objects.requireNonNull(fromId);
        this.toId = Objects.requireNonNull(toId);
        this.kind = Objects.requireNonNull(kind);
        this.strength = Objects.requireNonNull(strength);
        this.createdTick = createdTick;
        this.note = note == null ? "" : note;
    }
    public EntityId fromId() { return fromId; }
    public EntityId toId() { return toId; }
    public ConnectionKind kind() { return kind; }
    public Strength strength() { return strength; }
    public void setStrength(Strength strength) { this.strength = strength; }
    public long createdTick() { return createdTick; }
    public String note() { return note; }
    public void setNote(String note) { this.note = note == null ? "" : note; }

    /** §22: when an entity diminishes (breaks/expires), its Connections generally weaken — they are not silently erased. */
    public void weaken() { this.strength = this.strength.weakened(); }
    public boolean involves(EntityId id) { return fromId.equals(id) || toId.equals(id); }
    public EntityId otherSide(EntityId id) { return fromId.equals(id) ? toId : fromId; }

    @Override public String toString() {
        return fromId + " -" + kind + "-> " + toId + " (" + strength + ")";
    }
}
