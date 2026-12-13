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
        if (!usable(world, world.require(holder)) || !usable(world, world.require(target)))
            throw new IllegalArgumentException("The former identity is gone");
        for (var prior : world.claimsOver(target)) {
            if (prior.holderId().equals(holder) && prior.source() == source) {
                if (strength.ordinal() > prior.strength().ordinal()) prior.setStrength(strength);
                return prior;
            }
        }
        SovereigntyClaim claim = new SovereigntyClaim(holder, target, source, strength, world.now());
        world.addSovereignty(claim);
        return claim;
    }

    /** Is there any circumstantial basis for this holder's authority over the target? (§19 sources). */
    public static boolean hasBasisForSovereignty(World world, EntityId holder, EntityId target) {
        if (!usable(world, world.entity(target).orElse(null)) || !usable(world, world.entity(holder).orElse(null))) return false;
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
        if (!usable(world, world.require(itemId)) || !usable(world, world.require(toId))) return;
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
        // Provisional: time must belong to relevant direct experience, not a dated rumour.
        var experiences = entries.stream().filter(k -> k.isFirsthand() && k.kind() != KnowledgeKind.OBSERVED).toList();
        boolean longKnown = experiences.stream().anyMatch(k -> world.now() - k.acquiredTick() > Time.TICKS_PER_YEAR);
        boolean directClaim = world.claimsBy(observer).stream()
                .anyMatch(c -> c.targetId().equals(subject) && c.isDirect());
        var links = world.connectionsInvolving(observer).stream().filter(c -> c.involves(subject)).toList();
        boolean connected = !links.isEmpty();
        boolean sustained = links.stream().anyMatch(c -> c.kind() == ConnectionKind.FAMILIARITY
                || (c.kind() == ConnectionKind.HELD_BY && world.now() - c.createdTick() > Time.TICKS_PER_YEAR));
        if (longKnown && sustained) return Familiarity.INTIMATE;
        if (!experiences.isEmpty()) return Familiarity.FAMILIAR;
        if (!entries.isEmpty() || directClaim || connected) return Familiarity.PASSING;
        return Familiarity.NONE;
    }

    // ---- Longevity (§18) ----

    /**
     * Sacrifice a fraction of remaining Longevity (the §18 golf-ball pattern):
     * expiry moves proportionally closer and the circumstances toward expiration
     * accelerate accordingly — recorded in history. Exhaustion triggers normal expiry.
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
        if (lv.expiredAt(world.now())) expireIfDue(world, entityId);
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
        if (matter == null) matter = e.addComponent(new MatterComponent(0, Set.of()));
        matter.addTag(Tags.EXPIRED);
        matter.addTag(Tags.REMNANT);
        retire(world, e, null);
        e.addHistory(lv.expiryTick(), null, "ceased to be what it was; only a remnant remains");
        weakenConnectionsOf(world, entityId);
        world.debug(e.name() + " " + entityId + " expired as itself (Longevity reached)");
        return true;
    }

    public static boolean usable(World world, Entity e) {
        if (e == null) return false;
        var matter = e.getComponent(MatterComponent.class);
        var life = e.getComponent(LongevityComponent.class);
        return (matter == null || (!matter.hasTag(Tags.BROKEN) && !matter.hasTag(Tags.EXPIRED)))
                && (life == null || !life.expiredAt(world.now()));
    }

    /** Keep materials, mass, identity and history. Stop all former functions. */
    public static void retire(World world, Entity e, EntityId actor) {
        detachOccupants(world, e, actor);
        var m = e.getComponent(MatterComponent.class);
        boolean expired = m.hasTag(Tags.EXPIRED);
        for (String tag : List.of(Tags.DAMAGED, Tags.SHARP, Tags.TOOL, Tags.WEAPON, Tags.BLADE,
                Tags.WRITTEN, Tags.BOOK, Tags.CONTAINER, Tags.WATER_FILLED, Tags.PLANT, Tags.TREE,
                Tags.LIVING, Tags.SPIRIT, Tags.SPIRIT_INHABITED, Tags.ANIMOUS, Tags.BREAKABLE,
                Tags.CHAIR, Tags.FURNITURE, Tags.TABLE, Tags.FOOD)) m.removeTag(tag);
        if (e.id().equals(world.currentPlayerCharacterId()) && e.hasComponent(ActorComponent.class))
            e.setName("a former traveler");
        e.removeComponent(ActorComponent.class);
        e.removeComponent(PlantComponent.class);
        e.removeComponent(AutonomousComponent.class);
        e.removeComponent(SpiritComponent.class);
        e.removeComponent(WritingComponent.class);
        if (e.hasComponent(ItemComponent.class)) {
            e.addComponent(new ItemComponent(expired ? '%' : '*', false, ""));
        }
        world.claimsOver(e.id()).forEach(world::removeSovereignty);
        world.claimsBy(e.id()).forEach(world::removeSovereignty);
    }

    /** Unwind physical dependencies before losing the host or its position. */
    public static void detachOccupants(World world, Entity e, EntityId actor) {
        var pos = world.location(e);
        var ac = e.getComponent(ActorComponent.class);
        if (ac != null && pos != null) {
            for (EntityId id : ac.heldIds()) {
                Entity held = world.require(id);
                endPossession(world, e, held);
                world.placeEntity(held, pos.mapId(), pos.x(), pos.y());
                held.addHistory(world.now(), e.id(), "fell to the ground");
            }
        }
        var sc = e.getComponent(SpiritComponent.class);
        if (sc != null && sc.isBound()) {
            var host = world.require(sc.boundHostId());
            var here = world.location(host);
            unlink(world, e, host);
            if (here != null) world.placeEntity(e, here.mapId(), here.x(), here.y());
        }
        releaseOccupants(world, actor, e);
    }

    public static void endPossession(World world, Entity holder, Entity held) {
        holder.getComponent(ActorComponent.class).release(held.id());
        world.connectionsInvolving(held.id()).stream()
                .filter(c -> c.kind() == ConnectionKind.HELD_BY && c.fromId().equals(holder.id()))
                .forEach(world::removeConnection);
        world.claimsOver(held.id()).stream()
                .filter(c -> c.source() == SovereigntySource.POSSESSION && c.holderId().equals(holder.id()))
                .forEach(world::removeSovereignty);
    }

    public static boolean releaseOccupants(World world, EntityId actor, Entity host) {
        var pos = world.location(host);
        if (pos == null) return false;
        boolean released = false;
        for (Connection c : world.connectionsInvolving(host.id())) {
            if (c.kind() != ConnectionKind.INHABITS || !c.fromId().equals(host.id())) continue;
            var spirit = world.require(c.toId()).getComponent(SpiritComponent.class);
            if (spirit == null || !host.id().equals(spirit.boundHostId())) continue;
            releaseSpirit(world, actor, c.toId(), pos.mapId(), pos.x(), pos.y());
            released = true;
        }
        return released;
    }

    public static void breakObject(World world, EntityId actorId, EntityId targetId, Set<String> contextTags) {
        Entity target = world.require(targetId);
        if (!usable(world, target) || target.hasComponent(ActorComponent.class)
                || target.hasComponent(SpiritComponent.class) || target.hasComponent(TransitionComponent.class)) return;
        MatterComponent matter = target.getComponent(MatterComponent.class);
        if (matter == null) return;
        matter.addTag(Tags.BROKEN);
        retire(world, target, actorId);
        target.addHistory(world.now(), actorId,
                "was broken" + (actorId != null ? " by " + world.require(actorId).name() : ""), contextTags);
        weakenConnectionsOf(world, targetId);
    }

    public static void damageObject(World world, EntityId actorId, EntityId targetId) {
        Entity target = world.require(targetId);
        var matter = target.getComponent(MatterComponent.class);
        if (!usable(world, target) || matter == null || matter.hasTag(Tags.DAMAGED)) return;
        matter.addTag(Tags.DAMAGED);
        target.addHistory(world.now(), actorId, "was damaged in an attempted breaking but held together");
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
        if (!canHost(world, host) || !usable(world, spirit))
            throw new IllegalArgumentException("A binding needs an intact, located object and a living spirit");
        sc.setBoundHostId(hostId);
        spirit.markPlayerTouched();
        host.markPlayerTouched();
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
        unlink(world, spirit, host);
        world.placeEntity(spirit, mapId, x, y);
        spirit.addHistory(world.now(), actorId, "was released from " + host.name());

        world.debug("RELEASE spirit " + spiritId + " from host " + hostId);
    }

    public static boolean canHost(World world, Entity host) {
        return usable(world, host) && host.hasComponent(MatterComponent.class) && world.location(host) != null
                && !host.hasComponent(ActorComponent.class) && !host.hasComponent(SpiritComponent.class)
                && !host.hasComponent(TransitionComponent.class);
    }

    private static void unlink(World world, Entity spirit, Entity host) {
        spirit.getComponent(SpiritComponent.class).setBoundHostId(null);
        world.connectionsInvolving(spirit.id()).stream()
                .filter(c -> c.involves(host.id()) && (c.kind() == ConnectionKind.SPIRIT_HOST || c.kind() == ConnectionKind.INHABITS))
                .forEach(world::removeConnection);
        host.addHistory(world.now(), null, spirit.name() + " ceased to inhabit it");
        if (world.connectionsInvolving(host.id()).stream().anyMatch(c -> c.kind() == ConnectionKind.INHABITS)) return;
        var matter = host.getComponent(MatterComponent.class);
        matter.removeTag(Tags.SPIRIT_INHABITED);
        matter.removeTag(Tags.ANIMOUS);
        var auto = host.getComponent(AutonomousComponent.class);
        if (auto != null && "spirit-guided movement".equals(auto.mode())) host.removeComponent(AutonomousComponent.class);
    }
}
