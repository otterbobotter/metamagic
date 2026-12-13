package metamagic;

import metamagic.entity.Entity;
import metamagic.entity.EntityFactory;
import metamagic.entity.EntityId;
import metamagic.entity.components.*;
import metamagic.magic.LlmInterpreter;
import metamagic.persistence.FileWorldStore;
import metamagic.sim.Actions;
import metamagic.sim.Durations;
import metamagic.sim.Durations.Kind;
import metamagic.sim.Examine;
import metamagic.sim.Simulation;
import metamagic.ui.GameUI;
import metamagic.world.*;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Entry point. Default: ASCII GUI (80×40 AsciiPanel). {@code --smoke} runs a
 * headless scripted session (world generation, actions, travel, ticks,
 * save/load round-trip) and prints results — used for verification and CI.
 */
public final class Main {
    private Main() {}

    public static void main(String[] args) throws Exception {
        boolean smoke = hasArg(args, "--smoke");
        Long seed = longArg(args, "--seed");
        int ticks = (int) longArg(args, "--ticks", 5);
        String loadPath = stringArg(args, "--load");
        String savePath = stringArg(args, "--save");

        String config = stringArg(args, "--durations");
        Durations durations = config == null ? new Durations() : Durations.load(Path.of(config));
        if (hasArg(args, "--tick-ms")) throw new IllegalArgumentException("Use --durations FILE for turn timing");
        if (smoke) {
            runSmoke(seed == null ? 42L : seed, ticks, savePath, durations);
            return;
        }
        World world;
        if (loadPath != null) {
            world = FileWorldStore.load(Path.of(loadPath));
            System.out.println("Loaded world seed=" + world.seed() + " tick=" + world.now());
        } else {
            long worldSeed = seed == null ? (System.nanoTime() ^ 0x4d657461L) : seed;
            world = WorldGenerator.generate(worldSeed);
            System.out.println("Generated world seed=" + worldSeed + " region=" + world.region().name());
        }
        Simulation sim = new Simulation(world, LlmInterpreter.fromEnvironment(), durations);
        javax.swing.SwingUtilities.invokeLater(() -> new GameUI(sim, savePath).show());
    }

    // -------------------------------------------------------------- smoke mode

    static void runSmoke(long seed, int ticks, String savePath, Durations durations) throws Exception {
        World world = WorldGenerator.generate(seed);
        Simulation sim = new Simulation(world, new metamagic.magic.RuleBasedInterpreter(), durations);
        Entity player = sim.player();
        System.out.println("== Metamagic smoke (seed=" + seed + ") ==");
        Region region = world.region();
        Pos sc = region.settlementCell();
        RegionCell settlement = region.cellAt(sc.x(), sc.y());
        System.out.println("Region: " + region.name() + "  settlement: " + settlement.settlementName()
                + " pop=" + settlement.population() + " at cell " + sc);
        System.out.println("Entities: " + world.entityCount() + "  maps generated: " + world.maps().size());
        printMap(world, player);

        EntityId pid = player.id();
        say(sim.turns().move(-1, 0));
        say(sim.turns().move(0, -1));
        say(sim.turns().move(1, 1));

        // find the sword on the plaza and take it
        Optional<Entity> sword = world.entities().stream()
                .filter(e -> e.name().contains("sword")).findFirst();
        if (sword.isPresent()) {
            moveToward(world, sim, pid, sword.get().id());
            say(sim.turns().use(Kind.TAKE, sword.get().id(), ""));
            System.out.println("Examine sword: " + Examine.describe(world, pid, sword.get().id()));
            say(sim.turns().speak("spirits, bring rain to the fields"));
        }
        // rock + combine experiment (provisional crafting, §35)
        Optional<Entity> rock = world.entities().stream().filter(e -> e.name().equals("rock")).findFirst();
        if (rock.isPresent() && sword.isPresent()) {
            moveToward(world, sim, pid, rock.get().id());
            say(sim.turns().use(Kind.TAKE, rock.get().id(), ""));
            say(sim.turns().join(sword.get().id(), rock.get().id()));
            if (sim.turns().remaining() > 0) say(sim.turns().resume(true));
        }

        // plant growth: find/create a sapling episode
        Optional<Entity> sapling = world.entities().stream().filter(e -> e.name().contains("sapling")).findFirst();
        if (sapling.isEmpty()) {
            PositionComponent pp = player.getComponent(PositionComponent.class);
            Entity planted = EntityFactory.sapling(world);
            EntityFactory.place(world, planted, pp.mapId(), pp.x() + 2, pp.y() + 2);
            sapling = Optional.of(planted);
            System.out.println("(smoke planted a sapling beside the player for the growth episode)");
        }
        if (sapling.isPresent()) {
            int before = sapling.get().getComponent(PlantComponent.class).growthStage();
            sim.advance(1600 * 60L);
            int after = sapling.get().getComponent(PlantComponent.class).growthStage();
            System.out.println("Sapling growth stage: " + before + " -> " + after + " after 1600 ticks");
            if (ticks > 0) sim.advance(ticks * 60L);
        } else {
            if (ticks > 0) sim.advance(ticks * 60L);
        }
        System.out.println("After ticks: clock=" + metamagic.core.Time.formatClock(world.seconds())
                + " weather(player map)=" + currentWeather(world, sim));

        // travel east off the edge of the start map
        String startMap = player.getComponent(PositionComponent.class).mapId();
        for (int i = 0; i < 70; i++) {
            Actions.Result r = sim.turns().move(1, 0);
            if (!r.messages().isEmpty()) say(r);
            String nowMap = player.getComponent(PositionComponent.class).mapId();
            if (!nowMap.equals(startMap)) {
                System.out.println("Traveled to map: " + world.requireMap(nowMap).name());
                break;
            }
        }
        printMap(world, player);

        Path path = Path.of(savePath == null ? "/tmp/opencode/metamagic-smoke-save.dat" : savePath);
        FileWorldStore.save(world, path);
        World loaded = FileWorldStore.load(path);
        System.out.println("Save/load round-trip: entities " + world.entityCount() + " -> " + loaded.entityCount()
                + ", tick " + world.now() + " -> " + loaded.now() + ", player " + loaded.require(loaded.currentPlayerCharacterId()).name());
        System.out.println("SMOKE PASS");
    }

    private static String currentWeather(World world, Simulation sim) {
        Entity p = sim.player();
        PositionComponent pos = p.getComponent(PositionComponent.class);
        return world.requireMap(pos.mapId()).weather().label();
    }

    private static void say(Actions.Result r) {
        r.messages().forEach(m -> System.out.println("  | " + m));
    }

    private static void moveToward(World world, Simulation sim, EntityId actorId, EntityId targetId) {
        Entity actor = world.require(actorId);
        Entity target = world.require(targetId);
        for (int i = 0; i < 60; i++) {
            PositionComponent ap = actor.getComponent(PositionComponent.class);
            PositionComponent tp = target.getComponent(PositionComponent.class);
            if (ap == null || tp == null) return;
            if (!ap.mapId().equals(tp.mapId())) return;
            int dx = Integer.signum(tp.x() - ap.x());
            int dy = Integer.signum(tp.y() - ap.y());
            if (Math.max(Math.abs(tp.x()-ap.x()), Math.abs(tp.y()-ap.y())) <= 1) return;
            Actions.Result r = sim.turns().move(dx, dy);
            if (!r.success()) {
                // try slipping around: horizontal then vertical
                Actions.Result r2 = sim.turns().move(dx, 0);
                if (!r2.success() && !sim.turns().move(0, dy).success()) return;
            }
        }
    }

    static void printMap(World world, Entity player) {
        PositionComponent pp = player.getComponent(PositionComponent.class);
        LocalMap map = world.requireMap(pp.mapId());
        System.out.println("-- map: " + map.name() + " (" + map.width() + "x" + map.height() + ") weather=" + map.weather().label() + " --");
        for (int y = 0; y < map.height(); y++) {
            StringBuilder row = new StringBuilder();
            for (int x = 0; x < map.width(); x++) {
                Pos p = new Pos(x, y);
                char c = map.terrainAt(p).glyph();
                List<Entity> here = world.entitiesAt(map.id(), p);
                for (Entity e : here) {
                    if (e.id().equals(player.id())) { c = '@'; break; }
                    ItemComponent item = e.getComponent(ItemComponent.class);
                    if (item != null) c = item.glyph();
                }
                row.append(c);
            }
            System.out.println(row);
        }
        System.out.println("-- end map --");
    }

    // -------------------------------------------------------------- arg parsing

    private static boolean hasArg(String[] args, String name) {
        for (String a : args) if (a.equals(name)) return true;
        return false;
    }
    private static Long longArg(String[] args, String name) {
        String v = stringArg(args, name);
        return v == null ? null : Long.parseLong(v);
    }
    private static long longArg(String[] args, String name, long fallback) {
        Long v = longArg(args, name);
        return v == null ? fallback : v;
    }
    private static String stringArg(String[] args, String name) {
        for (int i = 0; i + 1 < args.length; i++) if (args[i].equals(name)) return args[i + 1];
        return null;
    }
}
