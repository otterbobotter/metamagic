package metamagic.entity;

import java.io.Serializable;
import java.util.Objects;

/** Stable identity of an entity (§47: identities survive character death / map unloading). */
public final class EntityId implements Serializable {
    private static final long serialVersionUID = 1L;
    private final long value;

    public EntityId(long value) { this.value = value; }

    public long value() { return value; }

    @Override public boolean equals(Object o) {
        return o instanceof EntityId other && other.value == value;
    }
    @Override public int hashCode() { return Objects.hash(value); }
    @Override public String toString() { return "#" + value; }
}
