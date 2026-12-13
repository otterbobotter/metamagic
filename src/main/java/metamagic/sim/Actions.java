package metamagic.sim;

import metamagic.entity.Entity;
import metamagic.entity.EntityId;
import metamagic.entity.Tags;
import metamagic.entity.components.*;
import metamagic.foundation.*;
import metamagic.magic.*;
import metamagic.world.LocalMap;
import metamagic.world.Pos;
import metamagic.world.World;
import metamagic.world.WorldGenerator;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Ordinary actions (§39) — the only player-facing verbs. There is no spell
 * menu (§27): whatever magic happens emerges from speaking, breaking,
 * offering, writing, etc., being interpreted by spirits (§20) within the laws.
 */
public final class Actions {
    private Actions() {}

    public record Result(boolean success, List<String> messages) {
        public static Result ok(List<String> messages) { return new Result(true, List.copyOf(messages)); }
        public static Result ok(String message) { return new Result(true, List.of(message)); }
        public static Result fail(String message) { return new Result(false, List.of(message)); }
        public static Result quiet() { return new Result(true, List.of()); }
    }

    // ---------------------------------------------------------------- movement

    public static Result move(World world, Simulation sim, EntityId actorId, int dx, int dy) {
        Entity actor = world.require(actorId);
        if (!actor.hasComponent(ActorComponent.class)) return Result.fail("You cannot move.");
        PositionComponent pos = actor.getComponent(PositionComponent.class);
        if (pos == null) return Result.fail("You are not anywhere in particular.");
        LocalMap map = world.requireMap(pos.mapId());
        Pos dest = pos.pos().moved(dx, dy);

        if (!map.inBounds(dest)) {
            return travel(world, sim, actor, pos, map, dx, dy);
        }

        // stepping onto a transition (door/stairs) takes precedence over terrain
        for (Entity at : world.entitiesAt(map.id(), dest)) {
            TransitionComponent tr = at.getComponent(TransitionComponent.class);
            if (tr != null) {
                LocalMap destination = world.requireMap(tr.targetMapId());
                Pos landing = new Pos(tr.targetX(), tr.targetY());
                // Older saves placed exits inside the walled outdoor footprint.
                if (map.regionCellX() < 0 && destination.regionCellX() >= 0
                        && world.entitiesAt(destination.id(), landing.moved(0, 1)).stream()
                        .map(e -> e.getComponent(TransitionComponent.class))
                        .anyMatch(back -> back != null && back.targetMapId().equals(map.id()))) {
                    landing = landing.moved(0, 2);
                }
                if (Blocks.isBlocking(world, destination, landing, actorId)) {
                    // Try either side on the same row, never across a wall.
                    Pos left = landing.moved(-1, 0), right = landing.moved(1, 0);
                    if (!Blocks.isBlocking(world, destination, left, actorId)) landing = left;
                    else if (!Blocks.isBlocking(world, destination, right, actorId)) landing = right;
                    else return Result.fail("The way through is blocked.");
                }
                world.moveEntity(actor, destination.id(), landing.x(), landing.y());
                actor.markPlayerTouched();
                touchNearby(world, actor);
                String label = "You " + tr.label() + ".";
                return Result.ok(label);
            }
        }

        Blocks.TerrainCheck check = Blocks.check(world, map, dest, actor.id());
        if (!check.allowed()) return Result.fail(check.reason());
        world.moveEntity(actor, pos.mapId(), dest.x(), dest.y());
        actor.markPlayerTouched();
        touchNearby(world, actor);
        return Result.quiet();
    }

    private static Result travel(World world, Simulation sim, Entity actor, PositionComponent pos, LocalMap fromMap, int dx, int dy) {
        if (fromMap.regionCellX() < 0) return Result.fail("There is no way through there.");
        int nx = fromMap.regionCellX() + dx;
        int ny = fromMap.regionCellY() + dy;
        if (world.region().cellAt(nx, ny) == null) return Result.fail("The wilds continue, but not this way.");
        LocalMap destMap = WorldGenerator.generateLocalMap(world, nx, ny);
        // enter from the opposite edge, scanning for a legal tile
        Pos entry = null;
        int fixedY = Math.max(0, Math.min(destMap.height() - 1, pos.y()));
        int fixedX = Math.max(0, Math.min(destMap.width() - 1, pos.x()));
        for (int i = 0; i < destMap.height() + destMap.width(); i++) {
            Pos candidate;
            if (dx > 0) candidate = new Pos(0, clamp(fixedY + (i % 2 == 0 ? i / 2 : -(i / 2)), 0, destMap.height() - 1));
            else if (dx < 0) candidate = new Pos(destMap.width() - 1, clamp(fixedY + (i % 2 == 0 ? i / 2 : -(i / 2)), 0, destMap.height() - 1));
            else if (dy > 0) candidate = new Pos(clamp(fixedX + (i % 2 == 0 ? i / 2 : -(i / 2)), 0, destMap.width() - 1), 0);
            else candidate = new Pos(clamp(fixedX + (i % 2 == 0 ? i / 2 : -(i / 2)), 0, destMap.width() - 1), destMap.height() - 1);
            if (destMap.terrainAt(candidate).isWalkable() && !Blocks.isBlocking(world, destMap, candidate, actor.id())) {
                entry = candidate;
                break;
            }
        }
        if (entry == null) return Result.fail("No way through into " + destMap.name() + ".");
        world.moveEntity(actor, destMap.id(), entry.x(), entry.y());
        actor.markPlayerTouched();
        touchNearby(world, actor);
        return Result.ok("You travel to " + destMap.name() + ".");
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    /** Entities a player comes near become Persistent LOD (§12): remembered even when left behind. */
    public static void touchNearby(World world, Entity actor) {
        PositionComponent pos = actor.getComponent(PositionComponent.class);
        if (pos == null) return;
        for (Entity e : world.entitiesOnMap(pos.mapId())) {
            PositionComponent ep = e.getComponent(PositionComponent.class);
            if (ep == null) continue;
            int d = Math.max(Math.abs(ep.x() - pos.x()), Math.abs(ep.y() - pos.y()));
            if (d <= 9) e.markPlayerTouched();
        }
    }

    public static Result pickUp(World world, EntityId actorId, EntityId targetId) {
        Entity actor = world.require(actorId);
        Entity target = world.require(targetId);
        ActorComponent ac = actor.getComponent(ActorComponent.class);
        if (ac == null) return Result.fail(target.name() + " cannot be held by " + actor.name() + ".");
        PositionComponent tp = target.getComponent(PositionComponent.class);
        PositionComponent ap = actor.getComponent(PositionComponent.class);
        if (target.hasComponent(ActorComponent.class) || target.hasComponent(TransitionComponent.class)
                || ap == null || tp == null) return Result.fail("You cannot pick that up.");
        if (target.hasComponent(PlantComponent.class) && target.getComponent(PlantComponent.class).growthStage() > 0)
            return Result.fail("The tree is firmly rooted.");
        // Provisional single-object lift check, not a pack or equipment limit.
        var body = actor.getComponent(MatterComponent.class);
        var object = target.getComponent(MatterComponent.class);
        if (body != null && object != null && object.massKg() > body.massKg())
            return Result.fail("It is too heavy to lift.");
        if (!tp.mapId().equals(ap.mapId())) return Result.fail(target.name() + " is not here.");
        if (Math.max(Math.abs(tp.x() - ap.x()), Math.abs(tp.y() - ap.y())) > 1)
            return Result.fail(target.name() + " is out of reach.");
        if (target.hasComponent(SpiritComponent.class) && target.getComponent(SpiritComponent.class).boundHostId() == null)
            return Result.fail("Your fingers pass through " + target.name() + ". Spirits are not held that way.");
        var plant = target.getComponent(PlantComponent.class);
        if (plant != null) plant.uproot(world.now());
        world.clearPosition(target);
        ac.hold(targetId);
        if (Foundations.usable(world, target))
            Foundations.claimSovereignty(world, actorId, targetId, SovereigntySource.POSSESSION, Strength.MODERATE);
        Foundations.connect(world, actorId, targetId, ConnectionKind.HELD_BY, Strength.MODERATE, "held");
        target.addHistory(world.now(), actorId, "was picked up by " + actor.name());
        target.markPlayerTouched();
        world.addKnowledge(new KnowledgeEntry(actorId, targetId, KnowledgeKind.FIRSTHAND,
                "held the " + target.name() + "; felt its weight and edges", world.now()));
        return Result.ok("You pick up the " + target.name() + ".");
    }

    public static Result drop(World world, EntityId actorId, EntityId targetId) {
        Entity actor = world.require(actorId);
        Entity target = world.require(targetId);
        ActorComponent ac = actor.getComponent(ActorComponent.class);
        PositionComponent ap = actor.getComponent(PositionComponent.class);
        if (ac == null || !ac.holds(targetId)) return Result.fail("You are not holding " + target.name() + ".");
        if (ap == null) return Result.fail("There is nowhere to set it down.");
        Foundations.endPossession(world, actor, target);
        world.placeEntity(target, ap.mapId(), ap.x(), ap.y());
        target.addHistory(world.now(), actorId, "was set down by " + actor.name());
        return Result.ok("You drop the " + target.name() + ".");
    }

    /** Provisional planting surfaces. Planting uses the ground underfoot. */
    public static Result plant(World world, EntityId actorId, EntityId id) {
        Entity actor = world.require(actorId);
        var ac = actor.getComponent(ActorComponent.class);
        var pos = actor.getComponent(PositionComponent.class);
        Entity sapling = world.require(id);
        var plant = sapling.getComponent(PlantComponent.class);
        if (ac == null || !ac.holds(id) || pos == null || !Foundations.usable(world, sapling)
                || plant == null || plant.rooted() || plant.growthStage() != 0)
            return Result.fail("You need to hold a loose sapling.");
        var terrain = world.requireMap(pos.mapId()).terrainAt(pos.pos());
        switch (terrain) {
            case GRASS, MEADOW, FOREST -> { }
            default -> { return Result.fail("Find some soil to plant it in."); }
        }
        for (var other : world.entitiesAt(pos.mapId(), pos.pos())) {
            if (other.id().equals(actorId)) continue;
            var item = other.getComponent(ItemComponent.class);
            if (other.hasComponent(PlantComponent.class) || other.hasComponent(TransitionComponent.class)
                    || item != null && item.blocksMovement())
                return Result.fail("There isn't room for another plant here.");
        }
        Foundations.endPossession(world, actor, sapling);
        plant.plant(world.now());
        world.placeEntity(sapling, pos.mapId(), pos.x(), pos.y());
        sapling.markPlayerTouched();
        sapling.addHistory(world.now(), actorId, "was planted by " + actor.name());
        world.addKnowledge(new KnowledgeEntry(actorId, id, KnowledgeKind.FIRSTHAND, "planted the sapling", world.now()));
        return Result.ok("You settle the roots into the soil.");
    }

    // ---------------------------------------------------------------- examine / read

    public static Result examine(World world, EntityId actorId, EntityId targetId) {
        Entity target = world.require(targetId);
        var actor = world.require(actorId);
        var here = actor.getComponent(PositionComponent.class);
        var there = world.location(target);
        if (!actor.hasComponent(ActorComponent.class) || here == null || there == null || !here.mapId().equals(there.mapId())
                || Math.max(Math.abs(here.x() - there.x()), Math.abs(here.y() - there.y())) > 2)
            return Result.fail("You cannot see that from here.");
        String description = Examine.describe(world, actorId, targetId);
        String observation = description.replace(" You are holding it.", "").replace(" It is yours.", "");
        world.addKnowledge(new KnowledgeEntry(actorId, targetId, KnowledgeKind.OBSERVED, observation, world.now()));
        if (actorId.equals(world.currentPlayerCharacterId())) target.markPlayerTouched();
        return Result.ok(description);
    }

    public static Result read(World world, EntityId actorId, EntityId targetId) {
        Entity target = world.require(targetId);
        WritingComponent writing = target.getComponent(WritingComponent.class);
        if (!Foundations.usable(world, target) || writing == null) return Result.fail("There is nothing written on " + target.name() + ".");
        ActorComponent ac = world.require(actorId).getComponent(ActorComponent.class);
        PositionComponent tp = target.getComponent(PositionComponent.class);
        PositionComponent ap = world.require(actorId).getComponent(PositionComponent.class);
        boolean held = ac != null && ac.holds(targetId);
        boolean near = tp != null && ap != null && tp.mapId().equals(ap.mapId())
                && Math.max(Math.abs(tp.x() - ap.x()), Math.abs(tp.y() - ap.y())) <= 1;
        if (ac == null || (!held && !near)) return Result.fail("You must hold or stand beside " + target.name() + " to read it.");
        world.addKnowledge(new KnowledgeEntry(actorId, targetId, KnowledgeKind.READ,
                "read: " + writing.text(), world.now()));
        return Result.ok("\"" + writing.text() + "\"");
    }

    // ---------------------------------------------------------------- break / speak / write

    public static Result breakAction(World world, Simulation sim, EntityId actorId, EntityId targetId,
                                     String spokenWords, Set<String> contextTags) {
        Entity actor = world.require(actorId);
        Entity target = world.require(targetId);
        PositionComponent tp = target.getComponent(PositionComponent.class);
        PositionComponent ap = actor.getComponent(PositionComponent.class);
        boolean reachable = (tp == null && actor.getComponent(ActorComponent.class) != null
                && actor.getComponent(ActorComponent.class).holds(targetId))
                || (tp != null && ap != null && tp.mapId().equals(ap.mapId())
                    && Math.max(Math.abs(tp.x() - ap.x()), Math.abs(tp.y() - ap.y())) <= 1);
        if (!reachable) return Result.fail("The " + target.name() + " is out of reach.");

        // Physical capability first (§39): hands and implements have limits.
        Breaking.Assessment assessment = Breaking.assess(world, actorId, targetId);
        if (assessment.outcome() == Breaking.Outcome.CANNOT) {
            return Result.fail(assessment.message());
        }

        Set<String> effectiveContext = new LinkedHashSet<>(contextTags);
        boolean structural = assessment.outcome() == Breaking.Outcome.BREAK;
        effectiveContext.remove("structurally-broken");
        if (structural) effectiveContext.add("structurally-broken");

        boolean inhabited = target.getComponent(MatterComponent.class).hasTag(Tags.SPIRIT_INHABITED);
        String phys = actor.name() + (structural ? " broke the " : " struck the ") + target.name();
        InterpretationRequest req = sim.interpretations().buildRequest(actorId, ActionKind.BREAK,
                spokenWords, List.of(targetId), effectiveContext, phys);
        InterpretationService.Outcome outcome = sim.interpretations().evaluateAndApply(req);

        if (!Foundations.usable(world, world.entity(targetId).orElse(null)))
            return Result.fail("The object is gone.");
        if (structural) {
            Foundations.breakObject(world, actorId, targetId, effectiveContext);
            world.addKnowledge(new KnowledgeEntry(actorId, targetId, KnowledgeKind.FIRSTHAND,
                    "broke the " + target.name(), world.now()));
        } else {
            Foundations.damageObject(world, actorId, targetId);
            world.addKnowledge(new KnowledgeEntry(actorId, targetId, KnowledgeKind.OBSERVED,
                    "damaged the " + target.name() + " without breaking it", world.now()));
        }

        // Player-facing text describes what physically happened. What it meant to any
        // watching spirits stays in the interpretation record / debug log (§43).
        List<String> messages = new ArrayList<>(outcome.playerMessages());
        if (structural) {
            if (inhabited) messages.add("Something slips free.");
            messages.add("You break the " + target.name() + ". " + Breaking.breakDescription(target));
        } else {
            messages.add(assessment.message());
        }
        return Result.ok(messages);
    }

    public static Result speak(World world, Simulation sim, EntityId actorId, String text) {
        Entity actor = world.require(actorId);
        if (!actor.hasComponent(ActorComponent.class)) return Result.fail("You cannot speak.");
        String phys = actor.name() + " spoke aloud: \"" + text + "\"";
        InterpretationRequest req = sim.interpretations().buildRequest(actorId, ActionKind.SPEAK,
                text, List.of(), Set.of(), phys);
        InterpretationService.Outcome outcome = sim.interpretations().evaluateAndApply(req);

        // Nearby people hear and remember (§16) — words become their knowledge too.
        PositionComponent ap = actor.getComponent(PositionComponent.class);
        if (ap != null) {
            for (Entity other : world.entitiesOnMap(ap.mapId())) {
                if (other.id().equals(actorId) || !other.hasComponent(ActorComponent.class)) continue;
                PositionComponent op = other.getComponent(PositionComponent.class);
                if (op == null) continue;
                if (Math.max(Math.abs(op.x() - ap.x()), Math.abs(op.y() - ap.y())) <= 6) {
                    world.addKnowledge(new KnowledgeEntry(other.id(), actorId, KnowledgeKind.WAS_TOLD,
                            "heard say: " + text, world.now()));
                }
            }
        }

        // Observable outcomes only. The interpretation itself (meanings, dispositions,
        // summaries) is internal evaluation — it lives in debug tools (§43/§49),
        // not in dialogue, unless effects actually happened above.
        List<String> messages = new ArrayList<>(outcome.playerMessages());
        if (messages.isEmpty()) {
            boolean hostile = outcome.interpretation().resonances().stream()
                    .anyMatch(r -> r.disposition() == Interpretation.Disposition.HOSTILE);
            boolean stirred = outcome.interpretation().resonances().stream()
                    .anyMatch(r -> r.disposition() == Interpretation.Disposition.POSITIVE
                            || r.disposition() == Interpretation.Disposition.CURIOUS);
            if (hostile) messages.add("Something here recoils at your words.");
            else if (stirred) messages.add("The air stirs, attentive. Nothing more happens.");
            else messages.add("You speak: \"" + text + "\" Nothing answers.");
        }
        return Result.ok(messages);
    }

    public static boolean writable(Entity item) {
        var matter = item.getComponent(MatterComponent.class);
        return matter != null && !matter.hasTag(Tags.BROKEN) && !matter.hasTag(Tags.EXPIRED)
                && (item.hasComponent(WritingComponent.class) || matter.hasTag(Tags.PAPER));
    }

    public static Result write(World world, Simulation sim, EntityId actorId, EntityId target, String text) {
        Entity actor = world.require(actorId);
        ActorComponent ac = actor.getComponent(ActorComponent.class);
        Entity surface = world.entity(target).orElse(null);
        if (ac == null || !Foundations.usable(world, surface) || !ac.holds(target) || !writable(surface))
            return Result.fail("You need to hold something you can write on.");
        WritingComponent writing = surface.getComponent(WritingComponent.class);
        if (writing == null) {
            writing = surface.addComponent(new WritingComponent(text));
        } else {
            writing.setText(text);
        }
        writing.addSigner(actorId);
        MatterComponent matter = surface.getComponent(MatterComponent.class);
        if (matter != null) matter.addTag(Tags.WRITTEN);
        surface.addHistory(world.now(), actorId, "was written on by " + actor.name());
        world.addKnowledge(new KnowledgeEntry(actorId, surface.id(), KnowledgeKind.FIRSTHAND,
                "wrote: " + text, world.now()));

        InterpretationRequest req = sim.interpretations().buildRequest(actorId, ActionKind.WRITE,
                text, List.of(surface.id()), Set.of(), actor.name() + " wrote on the " + surface.name());
        InterpretationService.Outcome outcome = sim.interpretations().evaluateAndApply(req);
        List<String> messages = new ArrayList<>(outcome.playerMessages());
        messages.add("You write on the " + surface.name() + ".");
        return Result.ok(messages);
    }

    // ---------------------------------------------------------------- combine (crafting)

    /**
     * Joining two held things (rudimentary crafting, §35 — NOT full crafting):
     * a join is only possible when it is physically coherent — the two share a
     * material, one is a tool/weapon worked into the other, or one fills the
     * other. The result carries the ingredients' materials plus {@code crafted}
     * (and the tool's form if a tool was used), mass minus waste, the earlier
     * expiry, and a history naming its ingredients. A real crafting system
     * (materials + method + practitioner skill, §35) remains future work.
     */
    public static Result combine(World world, EntityId actorId, EntityId aId, EntityId bId) {
        Entity actor = world.require(actorId);
        if (aId.equals(bId)) return Result.fail("Choose two different objects.");
        Entity a = world.require(aId);
        Entity b = world.require(bId);
        ActorComponent ac = actor.getComponent(ActorComponent.class);
        if (ac == null || !ac.holds(aId) || !ac.holds(bId)) return Result.fail("You must hold both things to combine them.");
        if (!Foundations.usable(world, a) || !Foundations.usable(world, b))
            return Result.fail("The pieces no longer hold together.");
        MatterComponent ma = a.getComponent(MatterComponent.class);
        MatterComponent mb = b.getComponent(MatterComponent.class);
        if (ma == null || mb == null) return Result.fail("One of those has no substance to work with.");

        java.util.Set<String> materials = java.util.Set.of(Tags.WOOD, Tags.OAK, Tags.STONE, Tags.IRON, Tags.METAL,
                Tags.CLOTH, Tags.LEATHER, Tags.BONE, Tags.GLASS, Tags.CERAMIC, Tags.PAPER, Tags.WAX);
        boolean sharedMaterial = ma.tags().stream().anyMatch(t -> materials.contains(t) && mb.hasTag(t));
        boolean toolWork = ma.hasTag(Tags.TOOL) || ma.hasTag(Tags.WEAPON) || mb.hasTag(Tags.TOOL) || mb.hasTag(Tags.WEAPON);
        boolean filling = (ma.hasTag(Tags.CONTAINER) && (mb.hasTag(Tags.LIQUID) || mb.hasTag(Tags.WATER_FILLED)))
                || (mb.hasTag(Tags.CONTAINER) && (ma.hasTag(Tags.LIQUID) || ma.hasTag(Tags.WATER_FILLED)));
        if (!sharedMaterial && !toolWork && !filling) {
            return Result.fail("You can't find a way to join the " + a.name() + " and the " + b.name() + ".");
        }

        Set<String> tags = new LinkedHashSet<>();
        for (String t : ma.tags()) if (materials.contains(t)) tags.add(t);
        for (String t : mb.tags()) if (materials.contains(t)) tags.add(t);
        if (toolWork) {
            for (MatterComponent m : List.of(ma, mb)) {
                if (m.hasTag(Tags.WEAPON)) tags.add(Tags.WEAPON);
                if (m.hasTag(Tags.TOOL)) tags.add(Tags.TOOL);
                if (m.hasTag(Tags.SHARP)) tags.add(Tags.SHARP);
            }
        }
        if (filling) tags.add(Tags.CONTAINER);
        tags.add(Tags.CRAFTED);
        double mass = (ma.massKg() + mb.massKg()) * 0.95;
        String resultName = deriveCombinedName(a, b);

        Entity result = world.createEntity(resultName);
        result.addComponent(new MatterComponent(mass, tags));
        char glyph = a.hasComponent(ItemComponent.class) ? a.getComponent(ItemComponent.class).glyph() : '?';
        result.addComponent(new ItemComponent(glyph, false,
                "Made by combining " + a.name() + " and " + b.name() + "."));
        long expiryA = expiryOf(world, aId), expiryB = expiryOf(world, bId);
        result.addComponent(new LongevityComponent(Math.min(expiryA, expiryB)));
        result.addHistory(world.now(), actorId,
                "crafted by " + actor.name() + " from " + a.name() + " (" + aId + ") and " + b.name() + " (" + bId + ")");

        result.markPlayerTouched();
        Foundations.claimSovereignty(world, actorId, result.id(), SovereigntySource.CREATION, Strength.STRONG);
        Foundations.claimSovereignty(world, actorId, result.id(), SovereigntySource.POSSESSION, Strength.MODERATE);
        for (Entity part : List.of(a,b)) {
            part.addHistory(world.now(), actorId, "incorporated into " + result.name() + " " + result.id());
            world.removeEntity(part.id());
        }
        ac.hold(result.id());
        Foundations.connect(world, actorId, result.id(), ConnectionKind.HELD_BY, Strength.MODERATE, "held");
        world.addKnowledge(new KnowledgeEntry(actorId, result.id(), KnowledgeKind.FIRSTHAND,
                "made it from " + a.name() + " and " + b.name(), world.now()));
        world.debug("COMBINE " + aId + " + " + bId + " -> " + result.id() + " (" + resultName + ")");
        return Result.ok("You combine them into: " + resultName + ".");
    }

    private static long expiryOf(World world, EntityId id) {
        LongevityComponent lv = world.require(id).getComponent(LongevityComponent.class);
        return lv == null ? Long.MAX_VALUE / 2 : lv.expiryTick();
    }

    private static String deriveCombinedName(Entity a, Entity b) {
        // Very provisional naming (§35): enough to experiment with tags, not a language system.
        String an = baseName(a.name());
        String bn = baseName(b.name());
        if (an.equals(bn)) return an + " bundle";
        return an + " with " + bn;
    }

    private static String baseName(String name) {
        return name.replaceFirst("(?i)^(a|the|old|broken)\\s+", "").trim();
    }

    // ---------------------------------------------------------------- blocking helpers

    /** Movement legality shared by player actions and autonomous steps. */
    public static final class Blocks {
        private Blocks() {}

        public record TerrainCheck(boolean allowed, String reason) {}

        public static TerrainCheck check(World world, LocalMap map, Pos dest, EntityId moverId) {
            if (!map.terrainAt(dest).isWalkable()) {
                return new TerrainCheck(false, switch (map.terrainAt(dest)) {
                    case WALL -> "A wall bars the way.";
                    case MOUNTAIN -> "The mountain is too steep.";
                    case DEEP_WATER -> "Deep water. You cannot go that way.";
                    default -> "You cannot go that way.";
                });
            }
            for (Entity other : world.entitiesAt(map.id(), dest)) {
                if (other.id().equals(moverId)) continue;
                if (other.hasComponent(TransitionComponent.class)) continue; // doors/stairs handled by move()
                ItemComponent item = other.getComponent(ItemComponent.class);
                if (item != null && item.blocksMovement()) {
                    return new TerrainCheck(false, other.name() + " is in the way.");
                }
            }
            return new TerrainCheck(true, "");
        }

        public static boolean isBlocking(World world, LocalMap map, Pos dest, EntityId moverId) {
            return !check(world, map, dest, moverId).allowed();
        }
    }
}
