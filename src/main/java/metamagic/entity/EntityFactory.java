package metamagic.entity;

import metamagic.core.Time;
import metamagic.entity.components.*;
import metamagic.magic.SpiritAffinity;
import metamagic.world.World;

import java.util.Set;

/**
 * Templates for ordinary things (§11, §34). Object identity is mass + tags +
 * descriptive text (§15); glyphs are presentation (§37). No fixed master item
 * list exists yet (§34) — this factory is a starting pantry, not a bestiary.
 */
public final class EntityFactory {
    private EntityFactory() {}

    public static Entity place(World world, Entity e, String mapId, int x, int y) {
        world.placeEntity(e, mapId, x, y);
        return e;
    }

    private static Entity object(World world, String name, double massKg, Set<String> tags,
                                 char glyph, boolean blocks, String desc, double longevityYears) {
        Entity e = world.createEntity(name);
        e.addComponent(new MatterComponent(massKg, tags));
        e.addComponent(new ItemComponent(glyph, blocks, desc));
        e.addComponent(new LongevityComponent(Time.yearsFromNow(world.now(), longevityYears)));
        return e;
    }

    /** Escape hatch for generator-specific props (doors, stairs...). Prefer a named template below when one fits. */
    public static Entity objectForGenerator(World w, String name, double massKg, Set<String> tags,
                                            char glyph, boolean blocks, String desc) {
        return object(w, name, massKg, tags, glyph, blocks, desc, 60);
    }
    public static Entity chairForGenerator(World w) { return woodenChair(w); }

    public static Entity woodenChair(World w) {
        return object(w, "wooden chair", 5.2, Set.of(Tags.WOOD, Tags.OAK, Tags.FURNITURE, Tags.CRAFTED, Tags.FLAMMABLE, Tags.CHAIR, Tags.BREAKABLE),
                'h', true, "A sturdy oak chair.", 40);
    }
    public static Entity table(World w) {
        return object(w, "wooden table", 14, Set.of(Tags.WOOD, Tags.OAK, Tags.FURNITURE, Tags.CRAFTED, Tags.FLAMMABLE, Tags.TABLE, Tags.BREAKABLE),
                'T', true, "A broad wooden table.", 50);
    }
    public static Entity rock(World w) {
        return object(w, "rock", 2.5, Set.of(Tags.STONE), '*', false, "A fist-sized rock.", 1000);
    }
    public static Entity sword(World w, String name, boolean broken) {
        var tags = new java.util.LinkedHashSet<>(Set.of(Tags.IRON, Tags.METAL, Tags.WEAPON, Tags.BLADE, Tags.SHARP, Tags.CRAFTED));
        if (broken) { tags.removeAll(Set.of(Tags.WEAPON, Tags.SHARP, Tags.BLADE)); tags.add(Tags.BROKEN); }
        return object(w, name, 1.1, tags, '/', false, broken ? "A broken sword, snapped near the hilt." : "A serviceable iron sword.", 120);
    }
    public static Entity book(World w, String title, String text) {
        Entity e = object(w, title, 0.6, Set.of(Tags.PAPER, Tags.BOOK, Tags.WRITTEN), '=', false,
                "A bound book: " + title + ".", 80);
        e.addComponent(new WritingComponent(text));
        return e;
    }
    public static Entity paper(World w) {
        return object(w, "sheet of paper", 0.02, Set.of(Tags.PAPER, Tags.FLAMMABLE), '-', false, "A blank sheet of paper.", 30);
    }
    public static Entity vessel(World w) {
        return object(w, "clay vessel", 1.2, Set.of(Tags.CERAMIC, Tags.CONTAINER, Tags.BREAKABLE), 'U', false, "A clay vessel.", 60);
    }
    public static Entity sapling(World w) {
        Entity e = object(w, "sapling", 0.8, Set.of(Tags.WOOD, Tags.PLANT, Tags.LIVING, Tags.FLAMMABLE), 't', false,
                "A young tree, recently planted.", 90);
        e.addComponent(new PlantComponent(w.now()));
        e.addComponent(new AutonomousComponent(0, "grow"));
        return e;
    }
    public static Entity tree(World w, boolean mature) {
        Entity e = object(w, mature ? "tree" : "young tree", mature ? 320 : 25,
                Set.of(Tags.WOOD, Tags.PLANT, Tags.LIVING, Tags.FLAMMABLE, Tags.TREE),
                'T', true, mature ? "A mature tree." : "A young tree.", 200);
        PlantComponent plant = new PlantComponent(w.now() - (mature ? 1501 : 1000));
        plant.grownThrough(w.now());
        plant.setGrowthStage(mature ? 2 : 1);
        e.addComponent(plant);
        e.addComponent(new AutonomousComponent(0, "grow"));
        return e;
    }
    public static Entity bed(World w) {
        return object(w, "bed", 18, Set.of(Tags.WOOD, Tags.FURNITURE, Tags.CLOTH, Tags.FLAMMABLE),
                'b', true, "A simple bed.", 60);
    }
    public static Entity well(World w) {
        return object(w, "well", 220, Set.of(Tags.STONE), 'O', true, "A stone well. Water glints far below.", 400);
    }
    public static Entity person(World w, String name, boolean playerCharacter) {
        Entity e = w.createEntity(name);
        e.addComponent(new MatterComponent(playerCharacter ? 68 : 55 + w.rng().nextInt(30),
                Set.of(Tags.LIVING, Tags.CLOTH)));
        e.addComponent(new ItemComponent(playerCharacter ? '@' : 'h', true, playerCharacter ? "You." : name + "."));
        e.addComponent(new LongevityComponent(Time.yearsFromNow(w.now(), 45 + w.rng().nextInt(40))));
        e.addComponent(new ActorComponent(playerCharacter, false));
        if (!playerCharacter) e.addComponent(new AutonomousComponent(0, "wander"));
        return e;
    }
    public static Entity animal(World w, String species, char glyph) {
        Entity e = w.createEntity(species);
        e.addComponent(new MatterComponent(18 + w.rng().nextInt(25), Set.of(Tags.LIVING, Tags.LEATHER, Tags.BONE)));
        e.addComponent(new ItemComponent(glyph, true, "A " + species + "."));
        e.addComponent(new LongevityComponent(Time.yearsFromNow(w.now(), 8 + w.rng().nextInt(12))));
        e.addComponent(new ActorComponent(false, true));
        e.addComponent(new AutonomousComponent(0, "wander"));
        return e;
    }
    public static Entity spirit(World w, SpiritAffinity affinity, String name, String nature) {
        Entity e = w.createEntity(name);
        e.addComponent(new MatterComponent(0.0, Set.of(Tags.SPIRIT)));
        e.addComponent(new ItemComponent(affinity.glyph(), false, nature));
        e.addComponent(new SpiritComponent(affinity, nature));
        e.addComponent(new AutonomousComponent(0, "drift to affinity"));
        // Spirits are not tied to a golf-ball-like expiry by default; give a very long one so
        // Longevity machinery stays uniform without meaningfully constraining them.
        e.addComponent(new LongevityComponent(Time.yearsFromNow(w.now(), 5000)));
        return e;
    }
}
