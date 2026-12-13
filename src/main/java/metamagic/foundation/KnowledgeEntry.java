package metamagic.foundation;

import metamagic.entity.EntityId;

import java.io.Serializable;
import java.util.Objects;

/**
 * Information (§16): knowledge held by an observer about a subject.
 * Lives on the observer side — learning increases the observer's Information,
 * not the object's. Knowing more intimately than others grants influence
 * (Information is effectively knowledge-derived Sovereignty, §16/§19).
 */
public final class KnowledgeEntry implements Serializable {
    private static final long serialVersionUID = 1L;
    private final EntityId observerId;
    private final EntityId subjectId;
    private final KnowledgeKind kind;
    private final String detail;
    private final long acquiredTick;

    public KnowledgeEntry(EntityId observerId, EntityId subjectId, KnowledgeKind kind, String detail, long acquiredTick) {
        this.observerId = Objects.requireNonNull(observerId);
        this.subjectId = Objects.requireNonNull(subjectId);
        this.kind = Objects.requireNonNull(kind);
        this.detail = detail == null ? "" : detail;
        this.acquiredTick = acquiredTick;
    }
    public EntityId observerId() { return observerId; }
    public EntityId subjectId() { return subjectId; }
    public KnowledgeKind kind() { return kind; }
    public String detail() { return detail; }
    public long acquiredTick() { return acquiredTick; }
    public boolean isFirsthand() { return kind.isFirsthand(); }
}
