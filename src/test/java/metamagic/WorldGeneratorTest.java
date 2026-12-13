package metamagic;

import metamagic.entity.Entity;
import metamagic.entity.Tags;
import metamagic.entity.components.SpiritComponent;
import metamagic.magic.SpiritAffinity;
import metamagic.world.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WorldGeneratorTest {

    @Test
    void generationIsSeedDeterministic() {
        World a = WorldGenerator.generate(42);
        World b = WorldGenerator.generate(42);
        assertEquals(a.region().name(), b.region().name());
        assertEquals(a.region().settlementCell(), b.region().settlementCell());
        for (int y = 0; y < a.region().height(); y++) {
            for (int x = 0; x < a.region().width(); x++) {
                assertEquals(a.region().cellAt(x, y).majorTerrain(), b.region().cellAt(x, y).majorTerrain(),
                        "terrain mismatch at " + x + "," + y);
            }
        }
        // start maps match in entity names (per-cell deterministic generation, §12)
        var startA = a.requireMap(a.require(a.currentPlayerCharacterId()).getComponent(metamagic.entity.components.PositionComponent.class).mapId());
        var startB = b.requireMap(b.require(b.currentPlayerCharacterId()).getComponent(metamagic.entity.components.PositionComponent.class).mapId());
        assertEquals(startA.name(), startB.name());
        assertEquals(names(a, startA.id()), names(b, startB.id()));
    }

    @Test
    void differentSeedsDiffer() {
        World a = WorldGenerator.generate(42);
        World b = WorldGenerator.generate(7);
        boolean differs = false;
        outer:
        for (int y = 0; y < a.region().height(); y++) {
            for (int x = 0; x < a.region().width(); x++) {
                if (a.region().cellAt(x, y).majorTerrain() != b.region().cellAt(x, y).majorTerrain()) { differs = true; break outer; }
            }
        }
        assertTrue(differs, "different seeds should (almost surely) produce different terrain");
    }

    @Test
    void waterSpiritsGatherNearWater() {
        World world = WorldGenerator.generate(42);
        boolean foundWaterSpiritNearWater = false;
        for (int y = 0; y < world.region().height() && !foundWaterSpiritNearWater; y++) {
            for (int x = 0; x < world.region().width(); x++) {
                RegionCell cell = world.region().cellAt(x, y);
                if (cell.majorTerrain() != Terrain.WATER && cell.majorTerrain() != Terrain.DEEP_WATER) continue;
                LocalMap map = WorldGenerator.generateLocalMap(world, x, y);
                for (Entity e : world.entitiesOnMap(map.id())) {
                    SpiritComponent sc = e.getComponent(SpiritComponent.class);
                    if (sc == null || sc.affinity() != SpiritAffinity.WATER) continue;
                    var pos = e.getComponent(metamagic.entity.components.PositionComponent.class);
                    if (pos == null) continue;
                    // within a few tiles of a water tile (§11)
                    for (int dy = -3; dy <= 3; dy++)
                        for (int dx = -3; dx <= 3; dx++)
                            if (map.terrainAt(pos.pos().moved(dx, dy)).isWater()) foundWaterSpiritNearWater = true;
                }
                if (foundWaterSpiritNearWater) break;
            }
        }
        assertTrue(foundWaterSpiritNearWater, "expected a water spirit near water somewhere in seed 42");
    }

    @Test
    void battlefieldHasBrokenSwordAndHatred() {
        World world = WorldGenerator.generate(42);
        Pos battlefield = null;
        for (int y = 0; y < world.region().height(); y++)
            for (int x = 0; x < world.region().width(); x++)
                if (world.region().cellAt(x, y).history().stream().anyMatch(h -> h.contains("battlefield")))
                    battlefield = new Pos(x, y);
        assertNotNull(battlefield, "generator should place an old battlefield (§11)");
        LocalMap map = WorldGenerator.generateLocalMap(world, battlefield.x(), battlefield.y());
        List<Entity> swordEntities = world.entitiesOnMap(map.id()).stream()
                .filter(e -> e.name().contains("sword")).toList();
        assertFalse(swordEntities.isEmpty(), "battlefield should hold the remnant sword");
        assertTrue(swordEntities.stream().anyMatch(e -> e.getComponent(metamagic.entity.components.MatterComponent.class).hasTag(Tags.BROKEN)));
        assertTrue(world.entitiesOnMap(map.id()).stream()
                .map(e -> e.getComponent(SpiritComponent.class))
                .filter(java.util.Objects::nonNull)
                .anyMatch(sc -> sc.affinity() == SpiritAffinity.HATRED),
                "hatred spirit expected at battlefield");
    }

    private List<String> names(World world, String mapId) {
        return world.entitiesOnMap(mapId).stream().map(Entity::name).sorted().toList();
    }
}
