package metamagic.ui;

import metamagic.entity.*;
import metamagic.entity.components.*;
import metamagic.sim.*;
import metamagic.world.*;
import org.junit.jupiter.api.Test;

import java.awt.Canvas;
import java.awt.event.KeyEvent;
import static org.junit.jupiter.api.Assertions.*;

class GameUITest {
    private final World world = WorldGenerator.generate(42);
    private final Simulation sim = new Simulation(world);
    private final Entity player = sim.player();
    private final PositionComponent pos = player.getComponent(PositionComponent.class);
    private final GameUI ui = new GameUI(sim, null, GameUI.DEFAULT_TICK_MS);
    private final Canvas source = new Canvas();

    private void type(String keys) {
        keys.chars().forEach(c -> ui.onKey(new KeyEvent(source, KeyEvent.KEY_PRESSED, 0, 0,
                c == ' ' || c == 27 || c == 10 ? c : 0, (char)c)));
    }

    private void frozen() {
        long before = world.now();
        ui.tick();
        assertEquals(before, world.now());
    }

    @Test void pausesAreModalAndRespectManualPause() {
        Entity paper = EntityFactory.place(world, EntityFactory.paper(world), pos.mapId(), pos.x(), pos.y());
        type(",wDear friend");
        frozen();
        type("\n");
        assertEquals("Dear friend", paper.getComponent(WritingComponent.class).text());
        ui.tick();
        assertEquals(1, world.now());
        type("rhhh");
        frozen();
        assertEquals(new Pos(29,18), pos.pos());
        type("\033");
        for (String key : new String[]{"shello", "wignore", "x", "i", "?", "`"}) {
            type(key);
            frozen();
            type("\033");
            assertFalse(ui.stopped(), key);
        }
        type(" r\033");
        frozen();
        type(" ");
        ui.tick();
        assertEquals(2, world.now());
    }
}
