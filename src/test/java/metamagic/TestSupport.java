package metamagic;

import metamagic.entity.Entity;
import metamagic.entity.EntityId;
import metamagic.entity.components.PositionComponent;
import metamagic.world.Pos;
import metamagic.world.World;

/** Shared helpers for simulation tests: find a legal tile next to the player. */
final class TestSupport {
    private TestSupport() {}

    static Pos freeAdjacentTo(World world, Entity actor) {
        PositionComponent ap = actor.getComponent(PositionComponent.class);
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) continue;
                Pos p = ap.pos().moved(dx, dy);
                var map = world.requireMap(ap.mapId());
                if (map.inBounds(p) && map.terrainAt(p).isWalkable() && world.entitiesAt(ap.mapId(), p).isEmpty()) {
                    return p;
                }
            }
        }
        throw new AssertionError("no free adjacent tile");
    }

    static EntityId placeNextTo(World world, Entity actor, Entity entity) {
        PositionComponent ap = actor.getComponent(PositionComponent.class);
        Pos p = freeAdjacentTo(world, actor);
        world.placeEntity(entity, ap.mapId(), p.x(), p.y());
        return entity.id();
    }
}
