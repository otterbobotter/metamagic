package metamagic.magic;

import metamagic.entity.EntityId;

/**
 * A proposed change to foundations. Interpreters (rules or AI) may only
 * <em>propose</em>; {@link InterpretationValidator} checks proposals against
 * the fundamental laws, and only accepted proposals are applied (§45, §48).
 * An AI that invents a law-breaking proposal gets it rejected, not obeyed.
 */
public final class FoundationProposal {
    public enum Kind {
        SACRIFICE_LONGEVITY, // targetId=sacrificed entity, fraction in (0,1)
        CONSUME_OFFERING,    // targetId=offering entity given to a spirit
        ADD_TAG,             // targetId entity, detail=tag
        SET_WEATHER,         // detail=Weather enum name, targetId ignored (actor's map)
        BIND_SPIRIT,         // targetId=spirit, secondaryId=host object
        RELEASE_SPIRIT,      // targetId=host object (its bound spirit is freed)
        ADD_CONNECTION,      // detail=ConnectionKind name, targetId=other end, actor=from
        TRANSFER_SOVEREIGNTY,// targetId=item, secondaryId=new holder
        BACKLASH_ON,         // detail=description; actor must be the target (§21)
        NONE
    }

    private final Kind kind;
    private final EntityId actorId;
    private final EntityId targetId;
    private final EntityId secondaryId;
    private final double fraction;
    private final String detail;

    public FoundationProposal(Kind kind, EntityId actorId, EntityId targetId, EntityId secondaryId, double fraction, String detail) {
        this.kind = kind;
        this.actorId = actorId;
        this.targetId = targetId;
        this.secondaryId = secondaryId;
        this.fraction = fraction;
        this.detail = detail == null ? "" : detail;
    }
    public static FoundationProposal of(Kind kind, EntityId actor, EntityId target, String detail) {
        return new FoundationProposal(kind, actor, target, null, 0, detail);
    }
    public static FoundationProposal sacrifice(EntityId actor, EntityId target, double fraction) {
        return new FoundationProposal(Kind.SACRIFICE_LONGEVITY, actor, target, null, fraction, "sacrifice");
    }

    public Kind kind() { return kind; }
    public EntityId actorId() { return actorId; }
    public EntityId targetId() { return targetId; }
    public EntityId secondaryId() { return secondaryId; }
    public double fraction() { return fraction; }
    public String detail() { return detail; }

    @Override public String toString() {
        return kind + "(actor=" + actorId + ", target=" + targetId + ", secondary=" + secondaryId
                + ", fraction=" + fraction + ", detail=" + detail + ")";
    }
}
