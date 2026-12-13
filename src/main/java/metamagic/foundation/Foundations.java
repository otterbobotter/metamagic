package metamagic.foundation;

import metamagic.core.Time;
import metamagic.entity.Entity;
import metamagic.entity.EntityId;
import metamagic.entity.Tags;
import metamagic.entity.components.*;
import metamagic.world.World;

import java.util.List;
import java.util.Set;

/**
 * Operations on the six foundations (§13–24). This is where fundamental laws
 * are enforced in code — conversion losslessness is checked by
 * {@code metamagic.magic.InterpretationValidator}, history preservation and
 * connection weakening live here.
 *
 * <p>Everything here is the <em>minimum</em> needed to experiment (§54):
 * where notes.md says "undecided", methods are kept small, documented as
 * provisional, and must not silently grow into permanent law.
 */
public final class Foundations {
    private Foundations() {}

    // ---- Connection (§17) ----

    public static Connection connect(World world, EntityId from, EntityId to, ConnectionKind kind, Strength strength, String note) {
        for (Connection c : world.connectionsInvolving(from)) {
            if (c.fromId().equals(from) && c.toId().equals(to) && c.kind() == kind) {
                if (strength.ordinal() > c.strength().ordinal()) {
                    // strengthen in place: relationships deepen, they are not duplicated
                    c.setStrength(strength);
                    if (note != null && !note.isBlank()) c.setNote(note);
                }
                return c;
            }
        }
        return world.addConnection(from, to, kind, strength, note);
    }

    // ---- Sovereignty (§19) ----

    public static SovereigntyClaim claimSovereignty(World world, EntityId holder, EntityId target,
                                                    SovereigntySource source, Strength strength) {
        SovereigntyClaim claim = new SovereigntyClaim(holder, target, source, strength, world.now());
        world.addSovereignty(claim);
        return claim;
    }

    /** Is there any circumstantial basis for this holder's authority over the target? (§19 sources). */
    public static boolean hasBasisForSovereignty(World world, EntityId holder, EntityId target) {
        if (world.claimsBy(holder).stream().anyMatch(c -> c.targetId().equals(target))) return true;
        boolean connected = world.connectionsInvolving(holder).stream().anyMatch(c -> c.involves(target));
        if (connected) return true;
        return !world.knowledgeAbout(holder, target).isEmpty();
    }

    /** Strongest claim holder has over target, if any; direct claims outrank institutional ones (§19). */
    public static java.util.Optional<SovereigntyClaim> strongestClaim(World world, EntityId holder, EntityId target) {
        return world.claimsBy(holder).stream()
                .filter(c -> c.targetId().equals(target))
                .max(java.util.Comparator
                        .comparing((SovereigntyClaim c) -> c.isDirect())
                        .thenComparing(c -> c.strength().ordinal()));
    }

    /**
     * Transfer ownership (§23): previous owner loses that ownership claim, recipient gains
     * one, and <b>existing Connections are untouched</b> — an object's history is not erased
     * when ownership changes. Institutional claims (e.g. a ruler's) are likewise untouched.
     */
    public static void transferOwnership(World world, EntityId itemId, EntityId fromId, EntityId toId) {
        for (SovereigntyClaim claim : List.copyOf(world.claimsOver(itemId))) {
            if (claim.holderId().equals(fromId) && claim.source() == SovereigntySource.DIRECT_OWNERSHIP) {
                world.removeSovereignty(claim);
            }
        }
        claimSovereignty(world, toId, itemId, SovereigntySource.DIRECT_OWNERSHIP, Strength.STRONG);
        Entity item = world.require(itemId);
        item.addHistory(world.now(), fromId, "ownership passed to " + world.require(toId).name());
        world.require(toId).addHistory(world.now(), fromId, "became owner of " + item.name());
    }

    // ---- Information (§16) ----

    public static Familiarity familiarityOf(World world, EntityId observer, EntityId subject) {
        List<KnowledgeEntry> entries = world.knowledgeAbout(observer, subject);
        boolean anyFirsthand = entries.stream().anyMatch(KnowledgeEntry::isFirsthand);
        boolean longKnown = entries.stream().anyMatch(k -> world.now() - k.acquiredTick() > Time.TICKS_PER_YEAR);
        boolean directClaim = world.claimsBy(observer).stream()
                .anyMatch(c -> c.targetId().equals(subject) && c.isDirect());
        boolean connected = world.connectionsInvolving(observer).stream().anyMatch(c -> c.involves(subject));
        // INTIMATE requires sustained firsthand acquaintance over time (§16: possessed for centuries,
        // knows its exact weight and history). A single pickup is FAMILIAR at most.
        if (anyFirsthand && longKnown && (directClaim || connected)) return Familiarity.INTIMATE;
        if (anyFirsthand) return Familiarity.FAMILIAR;
        if (!entries.isEmpty() || directClaim || connected) return Familiarity.PASSING;
        return Familiarity.NONE;
    }

    // ---- Longevity (§18) ----

    /**
     * Sacrifice a fraction of remaining Longevity (the §18 golf-ball pattern):
     * expiry moves proportionally closer and the circumstances toward expiration
     * accelerate accordingly — modeled as history + wear, never as instant deletion.
     * Returns ticks sacrificed (0 if the entity has no Longevity or has expired).
     */
    public static long sacrificeLongevity(World world, EntityId entityId, double fraction, String reason) {
        if (fraction <= 0 || fraction >= 1) throw new IllegalArgumentException("fraction must be in (0,1): " + fraction);
        Entity e = world.require(entityId);
        LongevityComponent lv = e.getComponent(LongevityComponent.class);
        if (lv == null) return 0;
        long remaining = lv.remainingTicks(world.now());
        long sacrificed = Math.round(remaining * fraction);
        if (sacrificed <= 0) return 0;
        lv.setExpiryTick(lv.expiryTick() - sacrificed);
        e.addHistory(world.now(), null, "sacrificed " + Time.describeDurationTicks(sacrificed) + " of longevity (" + reason + ")");
        MatterComponent matter = e.getComponent(MatterComponent.class);
        if (matter != null && fraction >= 0.25) matter.addTag(Tags.BROKEN); // visible accelerated wear, provisional manifestation
        return sacrificed;
    }

    /**
     * Expiry handling (§18): the entity ceases to exist <em>as what it was</em>.
     * It is not deleted — it becomes a remnant: living/functional form tags fall away,
     * actor capability ends, Connections weaken (§22), history remembers everything.
     * Returns true the first time expiry takes effect.
     */
    public static boolean expireIfDue(World world, EntityId entityId) {
        Entity e = world.require(entityId);
        LongevityComponent lv = e.getComponent(LongevityComponent.class);
        MatterComponent matter = e.getComponent(MatterComponent.class);
        if (lv == null || !lv.expiredAt(world.now())) return false;
        if (matter != null && matter.hasTag(Tags.EXPIRED)) return false;
        if (matter != null) {
            matter.removeTag(Tags.LIVING);
            matter.removeTag(Tags.PLANT);
            matter.removeTag(Tags.TREE);
            matter.addTag(Tags.EXPIRED);
            matter.addTag(Tags.REMNANT);
        }
        e.removeComponent(ActorComponent.class);
        e.addHistory(world.now(), null, "ceased to be what it was; only a remnant remains");
        weakenConnectionsOf(world, entityId);
        world.debug(e.name() + " " + entityId + " expired as itself (Longevity reached)");
        return true;
    }

    // ---- Breaking / destruction (§20 example, §22) ----

    /**
     * Break an object in a described context. Physical consequence is definite;
     * the <em>meaning</em> (surrender/sacrifice/destruction/liberation) is an
     * Interpretation matter handled by the magic layer — contexts are recorded
     * here as history tags for the interpreter.
     */
    public static void breakObject(World world, EntityId actorId, EntityId targetId, Set<String> contextTags) {
        Entity target = world.require(targetId);
        MatterComponent matter = target.getComponent(MatterComponent.class);
        if (matter != null) {
            matter.addTag(Tags.BROKEN);
            matter.removeTag(Tags.DAMAGED);
            matter.removeTag(Tags.SHARP);
            matter.addMassKg(-matter.massKg() * 0.02); // splinters/dust lost, provisional
        }
        ItemComponent item = target.getComponent(ItemComponent.class);
        target.addHistory(world.now(), actorId,
                "was broken" + (actorId != null ? " by " + world.require(actorId).name() : ""), contextTags);
        weakenConnectionsOf(world, targetId);
        for (SovereigntyClaim claim : world.claimsOver(targetId)) {
            if (claim.source() == SovereigntySource.DIRECT_OWNERSHIP) claim.setStrength(claim.strength().weakened());
        }
        if (item != null && matter != null && matter.hasTag(Tags.WEAPON)) {
            target.setName("broken " + target.name().replaceFirst("(?i)^broken\\s+", ""));
        }
    }

    /**
     * Attempted breaking that fell short (§39): the object is damaged but remains itself —
     * a visible DAMAGED tag, slight mass loss, history. Connections are not weakened;
     * that happens when a thing actually breaks (§22).
     */
    public static void damageObject(World world, EntityId actorId, EntityId targetId) {
        Entity target = world.require(targetId);
        MatterComponent matter = target.getComponent(MatterComponent.class);
        if (matter != null) {
            matter.addTag(Tags.DAMAGED);
            matter.addMassKg(-matter.massKg() * 0.02);
        }
        target.addHistory(world.now(), actorId,
                "was damaged in an attempted breaking but held together");
    }

    public static void weakenConnectionsOf(World world, EntityId entityId) {
        for (Connection c : world.connectionsInvolving(entityId)) c.weaken();
    }

    // ---- Spirit subjugation (§2, provisional minimal mechanics) ----

    /**
     * Bind a free spirit entity into a host object: the object gains autonomy
     * (AutonomousComponent) and spirit-tainted matter tags, linked by
     * SPIRIT_HOST/INHABITS connections. The spirit entity persists (unpositioned)
     * so its identity/history survive; it can be released. Tradition mechanics
     * officially remain undecided — this is the smallest experimentable version.
     */
    public static void bindSpirit(World world, EntityId actorId, EntityId spiritId, EntityId hostId) {
        Entity spirit = world.require(spiritId);
        Entity host = world.require(hostId);
        SpiritComponent sc = spirit.getComponent(SpiritComponent.class);
        if (sc == null) throw new IllegalArgumentException(spiritId + " is not a spirit");
        if (sc.isBound()) throw new IllegalStateException("spirit already bound to " + sc.boundHostId());
        sc.setBoundHostId(hostId);
        world.clearPosition(spirit);
        MatterComponent matter = host.getComponent(MatterComponent.class);
        if (matter != null) {
            matter.addTag(Tags.SPIRIT_INHABITED);
            matter.addTag(Tags.ANIMOUS);
        }
        if (!host.hasComponent(AutonomousComponent.class)) {
            host.addComponent(new AutonomousComponent(0, "spirit-guided movement"));
        }
        connect(world, spiritId, hostId, ConnectionKind.SPIRIT_HOST, Strength.STRONG, "inhabits");
        connect(world, hostId, spiritId, ConnectionKind.INHABITS, Strength.STRONG, "inhabited by");
        spirit.addHistory(world.now(), actorId, "was subjugated into " + host.name());
        host.addHistory(world.now(), actorId, "was inhabited by " + spirit.name());
        world.debug("BIND spirit " + spiritId + " -> host " + hostId + " by " + actorId);
    }

    public static void releaseSpirit(World world, EntityId actorId, EntityId spiritId, String mapId, int x, int y) {
        Entity spirit = world.require(spiritId);
        SpiritComponent sc = spirit.getComponent(SpiritComponent.class);
        if (sc == null || !sc.isBound()) return;
        EntityId hostId = sc.boundHostId();
        Entity host = world.require(hostId);
        MatterComponent matter = host.getComponent(MatterComponent.class);
        if (matter != null) { matter.removeTag(Tags.SPIRIT_INHABITED); matter.removeTag(Tags.ANIMOUS); }
        sc.setBoundHostId(null);
        world.placeEntity(spirit, mapId, x, y);
        world.connections().stream()
                .filter(c -> c.kind() == ConnectionKind.SPIRIT_HOST && c.fromId().equals(spiritId))
                .toList().forEach(world::removeConnection);
        world.connections().stream()
                .filter(c -> c.kind() == ConnectionKind.INHABITS && c.fromId().equals(hostId))
                .toList().forEach(world::removeConnection);
        spirit.addHistory(world.now(), actorId, "was released from " + host.name());
        host.addHistory(world.now(), actorId, "became quiet and ordinary again");
        world.debug("RELEASE spirit " + spiritId + " from host " + hostId);
    }
}
