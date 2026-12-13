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
    private final GameUI ui = new GameUI(sim, null);
    private final Canvas source = new Canvas();

    private void type(String keys) { type(ui, keys); }

    private void type(GameUI target, String keys) {
        keys.chars().forEach(c -> target.onKey(new KeyEvent(source, KeyEvent.KEY_PRESSED, 0, 0,
                c == ' ' || c == 27 || c == 10 ? c : 0, (char)c)));
    }

    @Test void navigationAndTypingAreFreeButSubmittingAndReadingSpendTime() {
        Entity paper = EntityFactory.place(world, EntityFactory.paper(world), pos.mapId(), pos.x(), pos.y());
        type("x\033i\033?\033`\033shello\033");
        assertEquals(0, world.seconds());
        type(",wDear friend");
        assertEquals(2, world.seconds());
        type("\n");
        assertEquals("Dear friend", paper.getComponent(WritingComponent.class).text());
        assertEquals(8, world.seconds());
        type("r");
        assertEquals(10, world.seconds());
        type("hhh\033wignore\033");
        assertEquals(new Pos(29,18), pos.pos());
        assertEquals(10, world.seconds());
        type(".h");
        assertEquals(18, world.seconds());
    }

    @Test void interruptAndFinishWaitWithInvalidInputAndUnrelatedKeys() {
        type(" 0m\n -1\n 9999999999999999999h\n 12h\033");
        assertEquals(0, world.seconds());
        type(" 2h\n");
        assertEquals(30, world.seconds());
        type("hjki.");
        assertEquals(30, world.seconds());
        assertEquals(new Pos(29,18), pos.pos());
        type(" \033");
        assertEquals(60, world.seconds());
        type(" 1h\n\n");
        assertEquals(3660, world.seconds());
        assertEquals(61, world.now());
    }

    @Test void interruptedWritingLeavesOriginalTextIntact() {
        Entity book = EntityFactory.place(world, EntityFactory.book(world, "Old", "Original"), pos.mapId(), pos.x(), pos.y());
        type(",w" + "a".repeat(90) + "\n");
        assertEquals(2, sim.turns().remaining());
        type("\033");
        assertEquals(32, world.seconds());
        assertEquals("Original", book.getComponent(WritingComponent.class).text());
        type("w" + "b".repeat(90) + "\n\n");
        assertEquals(64, world.seconds());
        assertEquals("b".repeat(90), book.getComponent(WritingComponent.class).text());
    }

    @Test void chooseBeyondFirstPageWriteReadAndDropOnlySelectedSheet() {
        Entity first = EntityFactory.paper(world);
        for (int i = 0; i < 16; i++) {
            EntityFactory.place(world, i == 0 ? first : EntityFactory.paper(world), pos.mapId(), pos.x(), pos.y());
            type(",");
        }
        var held = player.getComponent(ActorComponent.class);
        assertEquals(16, held.heldIds().size());
        type("i" + "j".repeat(15) + "wLast sheet\nr");
        long before = world.seconds();
        type("jj");
        assertEquals(before, world.seconds());
        type("\033d\033");
        assertEquals(15, held.heldIds().size());
        assertFalse(first.hasComponent(WritingComponent.class));
        assertTrue(held.holds(first.id()));
        assertTrue(world.entitiesAt(pos.mapId(), pos.pos()).stream().anyMatch(e ->
                e.hasComponent(WritingComponent.class) && e.getComponent(WritingComponent.class).text().equals("Last sheet")));
        assertEquals(0, sim.turns().remaining());
    }

    @Test void chooseIngredientsRejectDuplicateAndRefreshAfterRemoval() {
        Entity a = EntityFactory.rock(world), b = EntityFactory.paper(world), c = EntityFactory.rock(world);
        for (Entity item : java.util.List.of(a,b,c)) {
            EntityFactory.place(world, item, pos.mapId(), pos.x(), pos.y());
            type(",");
        }
        type("i1cc");
        assertTrue(world.entity(a.id()).isPresent());
        type("jjc\033");
        assertTrue(world.entity(a.id()).isPresent());
        assertTrue(world.entity(c.id()).isPresent());
        type("1cjjc\nx\033");
        assertTrue(world.entity(a.id()).isEmpty());
        assertTrue(world.entity(c.id()).isEmpty());
        assertTrue(player.getComponent(ActorComponent.class).holds(b.id()));
        assertEquals(0, sim.turns().remaining());
    }

    @Test void adjacentPickupAndUppercaseBreakDoNotMovePlayer() {
        Entity chair = EntityFactory.place(world, EntityFactory.woodenChair(world), pos.mapId(), 15, 17);
        world.moveEntity(player, pos.mapId(), 15, 18);
        type("x,iB");
        assertTrue(player.getComponent(ActorComponent.class).holds(chair.id()));
        assertTrue(chair.getComponent(MatterComponent.class).hasTag(Tags.BROKEN));
        type("\033");
        Entity vessel = EntityFactory.place(world, EntityFactory.vessel(world), pos.mapId(), 15, 18);
        type("xB");
        assertTrue(vessel.getComponent(MatterComponent.class).hasTag(Tags.BROKEN));
        assertEquals(new Pos(15,18), pos.pos());
        type("b");
        assertEquals(new Pos(14,19), pos.pos());
    }

    @Test void unreachableSelectionDoesNotTakeAnotherItem() {
        world.moveEntity(player, pos.mapId(), 15, 18);
        EntityFactory.place(world, EntityFactory.rock(world), pos.mapId(), 15, 17);
        EntityFactory.place(world, EntityFactory.paper(world), pos.mapId(), 15, 16);
        type("xx,");
        assertTrue(player.getComponent(ActorComponent.class).heldIds().isEmpty());
    }

    @Test void descriptionsFollowVisibleChangesWithoutRepeatingNamesOrStaleDetails() {
        var bram = world.entities().stream().filter(e -> e.name().equals("Bram the Carter")).findFirst().orElseThrow();
        assertEquals("Bram the Carter is here.", Examine.describe(world, player.id(), bram.id()));
        Entity paper = EntityFactory.place(world, EntityFactory.paper(world), pos.mapId(), pos.x(), pos.y());
        type(",wHello\n");
        String description = Examine.describe(world, player.id(), paper.id());
        assertFalse(description.contains("blank"));
        assertTrue(description.contains("writing"));
        type("iB");
        assertTrue(Examine.describe(world, player.id(), paper.id()).contains("pieces"));
    }

    @Test void crossSmallItemsAndViewFullNamesWithoutSpendingTime() {
        world.moveEntity(player, pos.mapId(), 15, 18);
        String name = "An unusually long name that cannot fit on one inventory line";
        Entity item = EntityFactory.place(world, EntityFactory.sword(world, name, false), pos.mapId(), 16, 18);
        EntityFactory.place(world, EntityFactory.table(world), pos.mapId(), 17, 18);
        type("ll");
        assertEquals(new Pos(16,18), pos.pos());
        assertEquals(4, world.seconds(), "a committed blocked step also takes time");
        type(",i1");
        var rows = ui.packLines(java.util.List.of(item.id()));
        assertTrue(rows.size() > 1);
        assertTrue(rows.stream().allMatch(row -> row.selected() && row.text().length() <= 23));
        assertEquals(name, rows.stream().map(row -> row.text().substring(3))
                .collect(java.util.stream.Collectors.joining(" ")));
        type("\n");
        assertEquals(6, world.seconds());
        type("d");
        assertTrue(player.getComponent(ActorComponent.class).holds(item.id()), "name viewer is modal");
        type("\033d");
        assertFalse(player.getComponent(ActorComponent.class).holds(item.id()));
        assertEquals(7, world.seconds());
    }

    @Test void aNewCharacterCanRecoverPossessionsButDoesNotInheritKnowledge() {
        Entity diary = EntityFactory.place(world, EntityFactory.book(world, "Diary", "Secret"),
                pos.mapId(), pos.x(), pos.y());
        type(",r\033");
        assertFalse(world.knowledgeBy(player.id()).isEmpty());
        player.addComponent(new LongevityComponent(1));
        type(" 5m\n\n");
        assertEquals(60, world.seconds());
        assertFalse(player.hasComponent(ActorComponent.class));
        assertTrue(world.entitiesAt(pos.mapId(),pos.pos()).contains(diary));
        type("h,s");
        assertEquals(60, world.seconds());
        type("N");
        var next = sim.player();
        assertNotEquals(player.id(), next.id());
        assertTrue(world.knowledgeBy(next.id()).isEmpty());
        assertTrue(next.getComponent(ActorComponent.class).heldIds().isEmpty());
        assertTrue(world.entity(player.id()).isPresent());
        type("N");
        assertSame(next, sim.player());
        type("xx,r");
        assertTrue(next.getComponent(ActorComponent.class).holds(diary.id()));
        assertTrue(world.knowledgeAbout(next.id(),diary.id()).stream().anyMatch(k -> k.detail().contains("Secret")));
    }

    @Test void walkFromSpawnToWildSaplingPlantWaitAndReturn() {
        World w = WorldGenerator.generate(81);
        Simulation simulation = new Simulation(w);
        GameUI game = new GameUI(simulation, null);
        var position = simulation.player().getComponent(PositionComponent.class);
        var start = position.mapId();
        type(game, "l".repeat(29) + "n");
        assertNotEquals(start, position.mapId());
        var sapling = w.entitiesAt(position.mapId(), position.pos()).stream()
                .filter(e -> e.hasComponent(PlantComponent.class)).findFirst().orElseThrow();
        var plant = sapling.getComponent(PlantComponent.class);
        type(game, ",");
        assertFalse(plant.rooted());
        type(game, "p");
        assertTrue(plant.rooted());
        type(game, "yhhhh");
        assertEquals(start, position.mapId());
        type(game, " 3h\n\n");
        assertEquals(1, plant.growthStage());
        type(game, " 23h\n\n");
        assertEquals(2, plant.growthStage());
        type(game, "llll");
        assertEquals(sapling.getComponent(PositionComponent.class).mapId(), position.mapId());
        assertEquals(new Pos(2,18), position.pos());
        type(game, "n");
        assertEquals(new Pos(2,18), position.pos());
    }
}
