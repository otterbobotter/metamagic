package metamagic.ui;

import asciiPanel.AsciiPanel;
import metamagic.core.Time;
import metamagic.entity.Entity;
import metamagic.entity.EntityId;
import metamagic.entity.Tags;
import metamagic.entity.components.*;
import metamagic.foundation.Foundations;
import metamagic.magic.SpiritAffinity;
import metamagic.persistence.FileWorldStore;
import metamagic.sim.Actions;
import metamagic.sim.Durations.Kind;
import metamagic.sim.Turns;
import metamagic.sim.Examine;
import metamagic.sim.Lod;
import metamagic.sim.Simulation;
import metamagic.world.*;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The 80×40 ASCII interface (§37). Layout: map viewport left (54×28), status /
 * examine panel right, message log along the bottom, one-line prompt for
 * speaking/writing. Keyboard only (§38). A '`' debug overlay exposes internal
 * foundation state for developers (§49) — it is not part of normal play (§43).
 * All simulation logic lives in {@code metamagic.sim}; this class only renders
 * and forwards keys, so the simulation stays usable headless.
 */
public final class GameUI {
    private static final int W = 80, H = 40;
    private static final int MAP_X = 1, MAP_Y = 2, MAP_W = 54, MAP_H = 28;
    private static final int RIGHT_X = 56, RIGHT_W = 23;
    private static final int LOG_Y = 31, LOG_H = 7;

    private static final Color BG = new Color(24, 24, 32);
    private static final Color FG = new Color(196, 196, 184);
    private static final Color DIM = new Color(140, 140, 132);
    private static final Color ACCENT = new Color(214, 178, 106);
    private static final Color DEBUG_FG = new Color(130, 210, 160);

    private enum Mode { NORMAL, SPEAK, WRITE, WAIT }

    private final Simulation sim;
    private final World world;
    private final AsciiPanel panel = new AsciiPanel(W, H) {
        @Override public void paint(Graphics g) {
            Graphics2D canvas = (Graphics2D) g.create();
            try {
                canvas.setColor(BG);
                canvas.fillRect(0, 0, getWidth(), getHeight());
                Dimension size = getPreferredSize();
                double scale = Math.min((double) getWidth() / size.width, (double) getHeight() / size.height);
                canvas.translate((getWidth() - size.width * scale) / 2, (getHeight() - size.height * scale) / 2);
                canvas.scale(scale, scale);
                canvas.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                super.paint(canvas);
            } finally {
                canvas.dispose();
            }
        }
    };
    private final List<String> log = new ArrayList<>();
    private final StringBuilder input = new StringBuilder();
    private final String savePath;
    private Mode mode = Mode.NORMAL;
    private boolean debug = false;
    private boolean help = false;
    private boolean looking;
    private List<String> reading = List.of();
    private int page;
    private static final int PAGE_LINES = MAP_H - 2;
    private final Turns turns;

    private EntityId examineTarget;
    private int examineIndex = -1;
    private boolean inventoryOpen = false;
    private int inventorySelected;
    private int nameOffset = -1;
    private static final int PACK_ROWS = 18;
    private EntityId ingredient;
    private EntityId writingOn;

    public GameUI(Simulation sim, String savePath) {
        turns = sim.turns();
        this.sim = sim;
        this.world = sim.world();
        this.savePath = savePath == null ? "metamagic-save.dat" : savePath;
        panel.setDefaultForegroundColor(FG);
        panel.setDefaultBackgroundColor(BG);
        panel.setFocusable(true);
        panel.addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) { onKey(e); }
        });
        addLog("Metamagic.");
        Pos sc = world.region().settlementCell();
        addLog("Region: " + world.region().name() + "; nearby settlement: "
                + world.region().cellAt(sc.x(), sc.y()).settlementName() + ".");
        addLog("Move: arrows / hjkl. Talk: s. Write: w (hold paper/a book). Press ? for help, ` for debug.");
    }

    public void show() {
        JFrame frame = new JFrame("Metamagic");
        frame.add(panel);
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.pack();
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.setSize(Math.min(screen.width, 1080), Math.min(screen.height, 1000));
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        panel.requestFocusInWindow();
        render();
    }

    private void report(Kind kind, Actions.Result result) {
        world.drainNews().forEach(this::addLog);
        result.messages().forEach(this::addLog);
        if (kind == Kind.READ && result.success() && turns.remaining() == 0) {
            reading = wrap(String.join(" ", result.messages()), MAP_W - 2);
            page = 0;
        }
    }

    private void use(Kind kind, EntityId id) {
        report(kind, turns.use(kind, id, ""));
    }

    // ------------------------------------------------------------------ input

    void onKey(KeyEvent e) {
        handleKey(e);
        render();
    }

    private void handleKey(KeyEvent e) {
        if (turns.remaining() > 0) {
            Kind kind = turns.current();
            switch (e.getKeyCode()) {
                case KeyEvent.VK_ESCAPE -> { turns.interrupt(); addLog("You stop."); }
                case KeyEvent.VK_ENTER -> report(kind, turns.resume(true));
                case KeyEvent.VK_SPACE -> report(kind, turns.resume(false));
                default -> addLog("Finish or stop first.");
            }
            return;
        }
        if (e.isControlDown() && e.getKeyCode() == KeyEvent.VK_S) {
            try {
                FileWorldStore.save(world, Path.of(savePath));
                addLog("World saved to " + savePath + ".");
            } catch (Exception ex) {
                addLog("Save failed: " + ex.getMessage());
            }
            return;
        }
        if (player() != null && !player().hasComponent(ActorComponent.class)) {
            if (e.getKeyChar() == 'N' && sim.startNextCharacter()) {
                inventoryOpen = looking = debug = help = false;
                reading = List.of();
                examineTarget = ingredient = writingOn = null;
                nameOffset = examineIndex = -1;
                log.clear();
                addLog("You arrive in the settlement.");
            }
            return;
        }
        if (mode != Mode.NORMAL) {
            onKeyInInputMode(e);
            return;
        }
        int key = e.getKeyCode();
        char ch = e.getKeyChar();
        if (!reading.isEmpty()) {
            if (key == KeyEvent.VK_ESCAPE || key == KeyEvent.VK_ENTER || ch == 'r') reading = List.of();
            else if (key == KeyEvent.VK_RIGHT || key == KeyEvent.VK_DOWN) page = Math.min(page + 1, (reading.size() - 1) / PAGE_LINES);
            else if (key == KeyEvent.VK_LEFT || key == KeyEvent.VK_UP) page = Math.max(0, page - 1);
            return;
        }
        if (help) {
            if (ch == '?' || key == KeyEvent.VK_ESCAPE) help = false;
            return;
        }
        if (inventoryOpen) { onKeyInInventory(e); return; }
        if (key == KeyEvent.VK_ESCAPE) {
            looking = debug = false;
            examineTarget = null;
            examineIndex = -1;
            return;
        }
        if (ch == 'N') return;
        if (ch == 'B') {
            doBreak();
            return;
        }
        int dx = 0, dy = 0;
        boolean moving = true;
        switch (e.getKeyCode()) {
            case KeyEvent.VK_UP -> dy = -1;
            case KeyEvent.VK_DOWN -> dy = 1;
            case KeyEvent.VK_LEFT -> dx = -1;
            case KeyEvent.VK_RIGHT -> dx = 1;
            case KeyEvent.VK_SPACE -> { mode = Mode.WAIT; input.setLength(0); moving = false; }
            case KeyEvent.VK_ENTER -> {
                if (looking && examineTarget != null) use(Kind.LOOK, examineTarget);
                moving = false;
            }
            default -> {
                moving = false;
                char c = e.getKeyChar();
                switch (Character.toLowerCase(c)) {
                    case 'h' -> { dx = -1; moving = true; }
                    case 'l' -> { dx = 1; moving = true; }
                    case 'k' -> { dy = -1; moving = true; }
                    case 'j' -> { dy = 1; moving = true; }
                    case 'y' -> { dx = -1; dy = -1; moving = true; }
                    case 'u' -> { dx = 1; dy = -1; moving = true; }
                    case 'b' -> { dx = -1; dy = 1; moving = true; }
                    case 'n' -> { dx = 1; dy = 1; moving = true; }
                    case '.' -> report(Kind.WAIT, turns.waitFor(sim.durations().get(Kind.WAIT)));
                    case ',' -> doPickUp();
                    case 'x' -> cycleExamine();
                    case 'd', 'w', 'p' -> heldAction(Character.toLowerCase(c));
                    case 'r' -> doRead();
                    case 'c', 'i' -> openPack();
                    case 's' -> { mode = Mode.SPEAK; input.setLength(0); }
                    case '`' -> debug = !debug;
                    case '?' -> help = !help;
                    default -> { }
                }
            }
        }
        Entity player = sim.player();
        if (moving && player != null) {
            looking = false;
            report(Kind.MOVE, turns.move(dx, dy));
            examineIndex = -1;
            examineTarget = null;
        }
    }

    private List<EntityId> heldItems() {
        var actor = player().getComponent(ActorComponent.class);
        if (actor == null) return List.of();
        return actor.heldIds().stream().filter(id -> world.entity(id).isPresent())
                .sorted(java.util.Comparator.comparingLong(EntityId::value)).toList();
    }

    private void openPack() {
        inventoryOpen = true;
        inventorySelected = Math.max(0, examineTarget == null ? 0 : heldItems().indexOf(examineTarget));
        looking = false;
        examineTarget = ingredient = null;
    }

    private void onKeyInInventory(KeyEvent e) {
        char c = e.getKeyChar();
        if (nameOffset >= 0) {
            switch (e.getKeyCode()) {
                case KeyEvent.VK_ESCAPE, KeyEvent.VK_ENTER -> nameOffset = -1;
                case KeyEvent.VK_DOWN, KeyEvent.VK_RIGHT -> nameOffset += PACK_ROWS;
                case KeyEvent.VK_UP, KeyEvent.VK_LEFT -> nameOffset = Math.max(0, nameOffset - PACK_ROWS);
                default -> { }
            }
            return;
        }
        if (c == 'i' || e.getKeyCode() == KeyEvent.VK_ESCAPE) {
            inventoryOpen = false;
            ingredient = null;
            return;
        }
        List<EntityId> held = heldItems();
        if (held.isEmpty()) return;
        if (e.getKeyCode() == KeyEvent.VK_UP || c == 'k') inventorySelected = Math.max(0, inventorySelected - 1);
        else if (e.getKeyCode() == KeyEvent.VK_DOWN || c == 'j') inventorySelected = Math.min(held.size() - 1, inventorySelected + 1);
        else if (c >= '1' && c <= '9' && c - '1' < held.size()) {
            inventorySelected = c - '1';
            return;
        }
        EntityId id = held.get(inventorySelected);
        if (e.getKeyCode() == KeyEvent.VK_ENTER) {
            nameOffset = 0;
            return;
        }
        if (ingredient != null && c != 'c' && c != 'x') return;
        switch (c) {
            case 'x' -> use(Kind.LOOK, id);
            case 'B' -> use(Kind.BREAK, id);
            case 'r' -> read(id);
            case 'd', 'p', 'w' -> useHeld(c, id);
            case 'c' -> {
                if (held.size() < 2) addLog("You need two objects to join.");
                else if (ingredient == null) ingredient = id;
                else if (id.equals(ingredient)) addLog("Choose a different object.");
                else {
                    report(Kind.JOIN, turns.join(ingredient, id));
                    ingredient = null;
                }
            }
            default -> { }
        }
    }

    private boolean eligible(char action, Entity item) {
        return switch (action) {
            case 'w' -> Actions.writable(item);
            case 'p' -> item.hasComponent(PlantComponent.class) && !item.getComponent(PlantComponent.class).rooted();
            case 'r' -> item.hasComponent(WritingComponent.class);
            default -> true;
        };
    }

    private void heldAction(char action) {
        var choices = heldItems().stream().filter(id -> eligible(action, world.require(id))).toList();
        if (choices.size() == 1) useHeld(action, choices.getFirst());
        else if (choices.isEmpty()) addLog(switch (action) {
            case 'w' -> "You have nothing to write on.";
            case 'p' -> "You have no sapling to plant.";
            case 'r' -> "You have nothing to read.";
            default -> "Your hands are empty.";
        });
        else {
            openPack();
            addLog("Choose an item and press " + action + ".");
        }
    }

    private void useHeld(char action, EntityId id) {
        if (!eligible(action, world.require(id))) {
            addLog(action == 'w' ? "You cannot write on that." : "That is not a sapling.");
            return;
        }
        if (action == 'w') {
            writingOn = id;
            mode = Mode.WRITE;
            input.setLength(0);
            addLog("Writing on " + world.require(id).name() + ". Enter replaces the text. Esc cancels.");
        } else if (action == 'r') read(id);
        else use(action == 'p' ? Kind.PLANT : Kind.DROP, id);
    }

    private void onKeyInInputMode(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.VK_ESCAPE) { mode = Mode.NORMAL; input.setLength(0); return; }
        if (e.getKeyCode() == KeyEvent.VK_ENTER) {
            String text = input.toString().trim();
            Mode was = mode;
            mode = Mode.NORMAL;
            input.setLength(0);
            if (text.isEmpty()) return;
            if (was == Mode.WAIT) {
                try {
                    int factor = text.endsWith("h") ? 3600 : text.endsWith("m") ? 60 : 1;
                    int amount = Integer.parseInt(text.replaceFirst("[smh]$", ""));
                    report(Kind.WAIT, turns.waitFor((long) amount * factor));
                } catch (NumberFormatException invalid) {
                    addLog("Enter seconds, minutes or hours, for example 30s, 5m or 2h.");
                }
            } else if (was == Mode.SPEAK) report(Kind.SPEAK, turns.speak(text));
            else report(Kind.WRITE, turns.use(Kind.WRITE, writingOn, text));
            return;
        }
        if (e.getKeyCode() == KeyEvent.VK_BACK_SPACE) {
            if (input.length() > 0) input.deleteCharAt(input.length() - 1);
            return;
        }
        char c = e.getKeyChar();
        if (c != KeyEvent.CHAR_UNDEFINED && !Character.isISOControl(c) && input.length() < 90) input.append(c);
    }

    private Entity player() { return sim.player(); }

    private void doPickUp() {
        Entity p = player();
        if (p == null) return;
        PositionComponent pos = p.getComponent(PositionComponent.class);
        if (pos == null) return;
        // Nearest takeable thing within reach (Chebyshev 1), including adjacent tiles —
        // blocking objects cannot be stood on, so adjacent pickup is the normal case.
        List<Entity> candidates = new ArrayList<>();
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                Pos tile = pos.pos().moved(dx, dy);
                for (Entity e : world.entitiesAt(pos.mapId(), tile)) {
                    if (e.id().equals(p.id())) continue;
                    if (e.hasComponent(TransitionComponent.class)) continue;
                    if (e.hasComponent(SpiritComponent.class) && e.getComponent(SpiritComponent.class).boundHostId() == null) continue;
                    if (e.hasComponent(ActorComponent.class)) continue;
                    candidates.add(e);
                }
            }
        }
        candidates.sort(Comparator
                .comparingInt((Entity e) -> {
                    PositionComponent ep = e.getComponent(PositionComponent.class);
                    return ep == null ? 99 : Math.max(Math.abs(ep.x() - pos.x()), Math.abs(ep.y() - pos.y()));
                })
                .thenComparingLong(e -> e.id().value()));
        if (candidates.isEmpty()) {
            addLog("Nothing within reach to take.");
            return;
        }
        Entity chosen = candidates.getFirst();
        if (looking) {
            chosen = candidates.stream().filter(e -> e.id().equals(examineTarget)).findFirst().orElse(null);
            if (chosen == null) { addLog("You cannot take that from here."); return; }
        }
        use(Kind.TAKE, chosen.id());
        looking = false;
        examineTarget = null;
    }

    private void read(EntityId target) {
        use(Kind.READ, target);
    }

    private void doRead() {
        if (looking && examineTarget != null) {
            read(examineTarget);
            if (!reading.isEmpty()) {
                looking = false;
                examineTarget = null;
            }
            return;
        }
        var pos = player().getComponent(PositionComponent.class);
        for (Entity e : world.entitiesAt(pos.mapId(), pos.pos())) {
            if (e.hasComponent(WritingComponent.class)) { read(e.id()); return; }
        }
        heldAction('r');
    }

    private void doBreak() {
        Entity p = player();
        if (p == null) return;
        EntityId target = examineTarget;
        if (target == null) {
            PositionComponent pos = p.getComponent(PositionComponent.class);
            if (pos == null) return;
            for (Entity e : world.entitiesAt(pos.mapId(), pos.pos())) {
                if (!e.id().equals(p.id()) && !e.hasComponent(TransitionComponent.class)) { target = e.id(); break; }
            }
        }
        if (target != null && (world.require(target).hasComponent(ActorComponent.class)
                || world.require(target).hasComponent(TransitionComponent.class))) {
            addLog("Choose an object you can break.");
            return;
        }
        if (target == null) { addLog("Nothing here to break. Examine something first (x), then B."); return; }
        use(Kind.BREAK, target);
        examineTarget = target;
        looking = true;
    }

    private void cycleExamine() {
        Entity p = player();
        if (p == null) return;
        PositionComponent pos = p.getComponent(PositionComponent.class);
        if (pos == null) return;
        List<Entity> nearby = new ArrayList<>();
        for (Entity e : world.entitiesOnMap(pos.mapId())) {
            if (e.id().equals(p.id())) continue;
            PositionComponent ep = e.getComponent(PositionComponent.class);
            if (ep == null) continue;
            int d = Math.max(Math.abs(ep.x() - pos.x()), Math.abs(ep.y() - pos.y()));
            if (d <= 2) nearby.add(e);
        }
        nearby.sort(Comparator.comparingInt((Entity e) -> {
            PositionComponent ep = e.getComponent(PositionComponent.class);
            return Math.abs(ep.x() - pos.x()) + Math.abs(ep.y() - pos.y());
        }).thenComparingLong(e -> e.id().value()));
        if (nearby.isEmpty()) { addLog("Nothing nearby to examine."); examineTarget = null; return; }
        looking = true;
        examineIndex = (examineIndex + 1) % nearby.size();
        examineTarget = nearby.get(examineIndex).id();
        addLog(world.require(examineTarget).name() + " (Enter to examine)");
    }

    private void addLog(String message) {
        for (String line : message.split("\n")) {
            for (String wrapped : wrap(line, W - 2)) {
                log.add(wrapped);
                while (log.size() > 200) log.remove(0);
            }
        }
    }

    // ------------------------------------------------------------------ render

    private void render() {
        if (examineTarget != null && world.entity(examineTarget).isEmpty()) {
            examineTarget = null;
            looking = false;
        }
        panel.clear(' ', FG, BG);
        Entity p = player();
        PositionComponent pp = p == null ? null : p.getComponent(PositionComponent.class);
        LocalMap map = pp == null ? null : world.requireMap(pp.mapId());

        // top bar
        String title = "METAMAGIC" + (debug ? " [DEBUG]" : "");
        String where = map == null ? "?" : map.name();
        String clock = Time.formatClock(world.seconds());
        String weather = map == null ? "?" : map.weather().label();
        writeClipped(title + "  " + where + "  " + clock + "  " + weather,
                1, 0, W - 2, ACCENT);
        hline(0, 1, W - 1, DIM);

        if (!reading.isEmpty()) {
            int first = page * PAGE_LINES;
            for (int i = first; i < Math.min(first + PAGE_LINES, reading.size()); i++)
                writeClipped(reading.get(i), MAP_X, MAP_Y + i - first, MAP_W, FG);
            writeClipped("Page " + (page + 1) + "/" + ((reading.size()-1)/PAGE_LINES+1)
                    + "  Arrows turn pages  Esc closes", MAP_X, MAP_Y + MAP_H - 1, MAP_W, ACCENT);
        } else if (map != null && pp != null) renderMap(map, pp);
        renderRight(p, map);
        renderLog();
        renderBottom();
        panel.repaint();
    }

    private void renderMap(LocalMap map, PositionComponent pp) {
        int camX = clamp(pp.x() - MAP_W / 2, 0, Math.max(0, map.width() - MAP_W));
        int camY = clamp(pp.y() - MAP_H / 2, 0, Math.max(0, map.height() - MAP_H));
        for (int sy = 0; sy < MAP_H; sy++) {
            for (int sx = 0; sx < MAP_W; sx++) {
                Pos wp = new Pos(camX + sx, camY + sy);
                if (!map.inBounds(wp)) continue;
                Terrain t = map.terrainAt(wp);
                char c = t.glyph();
                Color fg = terrainColor(t);
                Color bg = BG;
                Entity best = pickRenderEntity(map.id(), wp);
                if (best != null) {
                    ItemComponent item = best.getComponent(ItemComponent.class);
                    if (item != null) c = item.glyph();
                    fg = entityColor(best);
                    if (best.equals(player()) && best.hasComponent(ActorComponent.class)) { c = '@'; fg = Color.WHITE; }
                }
                panel.write(c, MAP_X + sx, MAP_Y + sy, fg, bg);
            }
        }
        // frame
        for (int x = MAP_X - 1; x < MAP_X + MAP_W; x++) {
            panel.write('-', x, MAP_Y - 1, DIM, BG);
            panel.write('-', x, MAP_Y + MAP_H, DIM, BG);
        }
    }

    private Entity pickRenderEntity(String mapId, Pos pos) {
        Entity chosen = null;
        int bestPriority = -1;
        for (Entity e : world.entitiesAt(mapId, pos)) {
            int priority;
            if (e.equals(player())) priority = 100;
            else if (e.hasComponent(SpiritComponent.class)) priority = 80;
            else if (e.hasComponent(ActorComponent.class)) priority = 70;
            else if (e.hasComponent(TransitionComponent.class)) priority = 10;
            else {
                ItemComponent item = e.getComponent(ItemComponent.class);
                priority = item != null && item.blocksMovement() ? 50 : 30;
            }
            if (priority > bestPriority) { bestPriority = priority; chosen = e; }
        }
        return chosen;
    }

    private Color entityColor(Entity e) {
        SpiritComponent sc = e.getComponent(SpiritComponent.class);
        if (sc != null) return affinityColor(sc.affinity());
        if (e.hasComponent(ActorComponent.class)) {
            ActorComponent ac = e.getComponent(ActorComponent.class);
            return ac.isPlayerCharacter() ? Color.WHITE : new Color(210, 190, 150);
        }
        MatterComponent m = e.getComponent(MatterComponent.class);
        if (m != null && m.hasTag(Tags.SPIRIT_INHABITED)) return new Color(170, 220, 180);
        ItemComponent item = e.getComponent(ItemComponent.class);
        if (item != null && item.glyph() == '+') return new Color(190, 160, 100);
        return new Color(196, 196, 184);
    }

    private Color terrainColor(Terrain t) {
        return switch (t) {
            case DEEP_WATER -> new Color(70, 110, 170);
            case WATER -> new Color(95, 140, 190);
            case SAND -> new Color(196, 178, 120);
            case GRASS -> new Color(120, 165, 95);
            case MEADOW -> new Color(150, 180, 105);
            case FOREST -> new Color(80, 130, 75);
            case ROCK -> new Color(150, 150, 150);
            case MOUNTAIN -> new Color(190, 190, 195);
            case ROAD -> new Color(180, 160, 120);
            case FLOOR_WOOD -> new Color(165, 125, 80);
            case FLOOR_STONE -> new Color(155, 155, 160);
            case WALL -> new Color(170, 170, 175);
        };
    }

    private Color affinityColor(SpiritAffinity a) {
        return switch (a) {
            case WATER -> new Color(110, 170, 220);
            case GROWTH -> new Color(130, 210, 130);
            case FIRE -> new Color(225, 140, 90);
            case WEATHER -> new Color(180, 190, 210);
            case PROTECTION -> new Color(220, 200, 130);
            case HATRED -> new Color(200, 100, 110);
            case DECAY -> new Color(150, 160, 110);
            case CRAFT -> new Color(200, 170, 120);
        };
    }

    private void renderRight(Entity p, LocalMap map) {
        int x = RIGHT_X;
        int y = MAP_Y;
        if (inventoryOpen && p != null) {
            renderInventory(x, y);
            return;
        }
        if (help) {
            y = writePanelLines(x, y, RIGHT_W, List.of(
                    "HELP", "",
                    "Move: arrows / hjkl (+yubn diagonals)",
                    "x select, Enter examine",
                    ", take  d drop  r read",
                    "s speak...  w write... (hold paper/book)",
                    "B break examined / at feet",
                    "c combine two held things",
                    "p plant a held sapling",
                    ". wait   Space wait...",
                    "Ctrl+S save world",
                    "` debug overlay  ? close help",
                    "i pack / inventory",
                    "",
                    "Travel: walk off a map's edge.",
                    "Doors and stairs are walked onto."
            ), ACCENT);
            return;
        }
        if (p == null) { writeClipped("No character.", x, y, RIGHT_W, FG); return; }
        y = writeClipped(p.name(), x, y, RIGHT_W, ACCENT); y++;
        y = writeClipped(map == null ? "" : map.name(), x, y, RIGHT_W, FG); y++;
        y = writeClipped(Time.formatClock(world.seconds()), x, y, RIGHT_W, DIM); y++;
        y = writeClipped("weather: " + (map == null ? "?" : map.weather().label()), x, y, RIGHT_W, DIM); y += 2;

        y = writeClipped("Holding:", x, y, RIGHT_W, DIM); y++;
        ActorComponent ac = p.getComponent(ActorComponent.class);
        if (ac == null || ac.heldIds().isEmpty()) {
            y = writeClipped("(nothing — , takes)", x, y, RIGHT_W, FG); y++;
        } else {
            int limit = y + 6;
            for (EntityId id : heldItems()) {
                var lines = wrap("- " + itemName(world.require(id)), RIGHT_W);
                if (y + lines.size() > limit) {
                    writeClipped("i for full pack", x, y++, RIGHT_W, DIM);
                    break;
                }
                for (String line : lines) writeClipped(line, x, y++, RIGHT_W, FG);
            }
        }
        y += 1;

        if (debug) {
            y = renderDebug(p, x, y);
        } else {
            y = writeClipped("Look:", x, y, RIGHT_W, DIM); y++;
            String look;
            if (examineTarget != null) {
                look = Examine.describe(world, p.id(), examineTarget);
            } else {
                look = "Press x to examine nearby things.";
            }
            for (String line : wrap(look, RIGHT_W)) {
                if (y >= MAP_Y + MAP_H) break;
                y = writeClipped(line, x, y, RIGHT_W, FG); y++;
            }
        }
    }

    private String itemName(Entity e) {
        var matter = e.getComponent(MatterComponent.class);
        if (matter != null) {
            if (matter.hasTag(Tags.EXPIRED)) return "remains of " + e.name();
            if (matter.hasTag(Tags.BROKEN)) return "pieces of " + e.name();
            if (matter.hasTag(Tags.DAMAGED)) return "damaged " + e.name();
        }
        return e.name();
    }

    record PackLine(String text, boolean selected) {}

    List<PackLine> packLines(List<EntityId> held) {
        // Start at the selection and fit whole neighbours around it.
        List<PackLine> rows = new ArrayList<>();
        if (held.isEmpty()) return rows;
        for (int i = inventorySelected; i >= 0; i--) {
            boolean selected = i == inventorySelected;
            var lines = packItem(held.get(i), i, selected);
            if (selected && lines.size() > PACK_ROWS) {
                rows.addAll(lines.subList(0, PACK_ROWS - 1));
                rows.add(new PackLine("Enter for more...", true));
                return rows;
            }
            if (rows.size() + lines.size() > PACK_ROWS) break;
            rows.addAll(0, lines);
        }
        for (int i = inventorySelected + 1; i < held.size(); i++) {
            var lines = packItem(held.get(i), i, false);
            if (rows.size() + lines.size() > PACK_ROWS) break;
            rows.addAll(lines);
        }
        return rows;
    }

    private List<PackLine> packItem(EntityId id, int index, boolean selected) {
        String prefix = (selected ? ">" : " ") + (index + 1) + " ";
        List<PackLine> lines = new ArrayList<>();
        for (String part : wrap(sanitizeForPanel(itemName(world.require(id))), RIGHT_W - prefix.length())) {
            lines.add(new PackLine(prefix + part, selected));
            prefix = " ".repeat(prefix.length());
        }
        return lines;
    }

    private void renderInventory(int x, int y) {
        List<EntityId> held = heldItems();
        inventorySelected = clamp(inventorySelected, 0, Math.max(0, held.size() - 1));
        writeClipped("Pack   " + held.size() + " held", x, y++, RIGHT_W, ACCENT);
        if (held.isEmpty()) writeClipped("(empty)", x, y++, RIGHT_W, FG);
        else if (nameOffset >= 0) {
            var lines = wrap(sanitizeForPanel(itemName(world.require(held.get(inventorySelected)))), RIGHT_W);
            int last = (lines.size() - 1) / PACK_ROWS;
            nameOffset = Math.min(nameOffset, last * PACK_ROWS);
            for (int i = nameOffset; i < Math.min(lines.size(), nameOffset + PACK_ROWS); i++)
                writeClipped(lines.get(i), x, y++, RIGHT_W, ACCENT);
            writeClipped("Arrows  " + (1 + nameOffset / PACK_ROWS) + "/" + (1 + last), x, y + 1, RIGHT_W, DIM);
            writeClipped("Esc back to pack", x, y + 2, RIGHT_W, DIM);
            return;
        }
        for (PackLine line : packLines(held))
            writeClipped(line.text(), x, y++, RIGHT_W, line.selected() ? ACCENT : FG);
        y++;
        if (ingredient != null) {
            writeClipped("Joining item " + (1 + held.indexOf(ingredient)), x, y++, RIGHT_W, ACCENT);
            writeClipped("c on second item", x, y++, RIGHT_W, FG);
        } else {
            writeClipped("x look  d drop  B break", x, y++, RIGHT_W, FG);
            writeClipped("w write  r read", x, y++, RIGHT_W, FG);
            writeClipped("c join   p plant", x, y++, RIGHT_W, FG);
        }
        writeClipped("Esc close", x, y, RIGHT_W, DIM);
    }

    private int renderDebug(Entity p, int x, int y) {
        Color dc = DEBUG_FG;
        y = writeClipped("[DEBUG — developer only]", x, y, RIGHT_W, dc); y++;
        y = writeClipped("seed " + world.seed() + " tick " + world.now(), x, y, RIGHT_W, dc); y++;
        int active = 0, persistent = 0, abstractCount = 0;
        for (Entity e : world.entities()) {
            switch (sim.lodOf(e)) {
                case ACTIVE -> active++;
                case PERSISTENT -> persistent++;
                case ABSTRACT -> abstractCount++;
            }
        }
        y = writeClipped("LOD A/P/Ab: " + active + "/" + persistent + "/" + abstractCount, x, y, RIGHT_W, dc); y++;
        y = writeClipped("entities " + world.entityCount() + " maps " + world.maps().size(), x, y, RIGHT_W, dc); y++;
        y = writeClipped("interp: " + sim.interpretations().interpreter().getClass().getSimpleName(), x, y, RIGHT_W, dc); y += 1;

        EntityId target = examineTarget;
        if (target == null) {
            PositionComponent pp = p.getComponent(PositionComponent.class);
            if (pp != null) {
                var here = world.entitiesAt(pp.mapId(), pp.pos()).stream()
                        .filter(e -> !e.id().equals(p.id())).findFirst();
                target = here.map(Entity::id).orElse(null);
            }
        }
        if (target != null) {
            Entity t = world.entity(target).orElse(null);
            if (t != null) {
                y = writeClipped("target: " + t.name() + " " + t.id(), x, y, RIGHT_W, dc); y++;
                MatterComponent m = t.getComponent(MatterComponent.class);
                if (m != null) {
                    y = writeClipped("mass " + String.format("%.2f", m.massKg()) + "kg", x, y, RIGHT_W, dc); y++;
                    for (String line : wrap("tags: " + String.join(" ", m.tags()), RIGHT_W)) {
                        y = writeClipped(line, x, y, RIGHT_W, dc); if (++y > MAP_Y + MAP_H) return y;
                    }
                }
                LongevityComponent lv = t.getComponent(LongevityComponent.class);
                if (lv != null) {
                    y = writeClipped("longevity left: " + Time.describeDurationTicks(lv.remainingTicks(world.now())), x, y, RIGHT_W, dc); y++;
                }
                y = writeClipped("familiarity(yours): " + Foundations.familiarityOf(world, p.id(), target).name(), x, y, RIGHT_W, dc); y++;
                for (var claim : world.claimsOver(target)) {
                    Entity holder = world.entity(claim.holderId()).orElse(null);
                    y = writeClipped("sovereign: " + (holder == null ? claim.holderId().toString() : holder.name())
                            + " via " + claim.source() + " (" + claim.strength() + ")", x, y, RIGHT_W, dc);
                    y++; if (y >= MAP_Y + MAP_H) return y;
                }
                for (var conn : world.connectionsInvolving(target)) {
                    y = writeClipped("conn: " + conn, x, y, RIGHT_W, dc);
                    y++; if (y >= MAP_Y + MAP_H) return y;
                }
                SpiritComponent sc = t.getComponent(SpiritComponent.class);
                if (sc != null) {
                    y = writeClipped("spirit affinity: " + sc.affinity() + (sc.isBound() ? " bound->" + sc.boundHostId() : " free"), x, y, RIGHT_W, dc); y++;
                }
            }
        }
        if (y < MAP_Y + MAP_H) {
            y += 1;
            var debugLog = world.debugLog();
            for (int i = Math.max(0, debugLog.size() - 6); i < debugLog.size() && y < MAP_Y + MAP_H; i++) {
                for (String line : wrap(debugLog.get(i), RIGHT_W)) {
                    if (y >= MAP_Y + MAP_H) break;
                    y = writeClipped(line, x, y, RIGHT_W, dc); y++;
                }
            }
        }
        return y;
    }

    private void renderLog() {
        hline(0, LOG_Y - 1, W - 1, DIM);
        int from = Math.max(0, log.size() - LOG_H);
        int y = LOG_Y;
        for (int i = from; i < log.size(); i++) {
            writeClipped(log.get(i), 1, y++, W - 2, FG);
        }
    }

    private void renderBottom() {
        String bottom;
        if (player() != null && !player().hasComponent(ActorComponent.class))
            bottom = "Your life has ended.  N start a new character in this world   Ctrl+S save";
        else if (turns.remaining() > 0) bottom = turns.remaining() + "s left   Space continue   Enter finish   Esc stop";
        else if (mode == Mode.WAIT) bottom = "Wait (30s, 5m, 2h): " + input + "_   Enter confirm   Esc cancel";
        else if (!reading.isEmpty()) bottom = "Arrows turn pages   Esc close";
        else if (mode == Mode.SPEAK) bottom = "Speak: " + input + "_   (Enter to say, Esc to cancel)";
        else if (mode == Mode.WRITE) bottom = "Write: " + input + "_   (Enter to write, Esc to cancel)";
        else if (nameOffset >= 0) bottom = "Arrows scroll name   Esc back to pack";
        else if (inventoryOpen) bottom = "Up/down or 1-9 select   Enter full name   x examine   Esc close";
        else if (looking) bottom = "x next  Enter examine  , take  B break  r read  Esc close";
        else bottom = "Arrows move  x look  , take  i pack  s speak  . wait  Space wait...  ? help";
        if (mode != Mode.NORMAL && bottom.length() > W - 2)
            bottom = "... " + input.substring(Math.max(0, input.length() - 51)) + "_  Enter OK  Esc cancel";
        writeClipped(bottom, 1, H - 1, W - 2, DIM);
    }

    // ---------------------------------------------------------------- helpers

    private int writeClipped(String s, int x, int y, int maxWidth, Color fg) {
        if (y >= H || y < 0) return y + 1;
        String clean = sanitizeForPanel(s);
        String clipped = clean.length() > maxWidth ? clean.substring(0, maxWidth) : clean;
        panel.write(clipped, x, y, fg, BG);
        return y + 1;
    }

    /**
     * AsciiPanel is CP437: characters must be < 256 and most Latin-1 punctuation
     * renders as the wrong glyph. Normalize everything at this single choke point
     * so any string (log lines, examinations, debug text) is safe to display.
     */
    static String sanitizeForPanel(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '—', '–' -> out.append('-');
                case '‘', '’', '‚' -> out.append('\'');
                case '“', '”' -> out.append('"');
                case '…' -> out.append("...");
                case '·' -> out.append('|');
                case '§' -> out.append("s.");
                case '×' -> out.append('x');
                default -> out.append(c < 256 ? c : '-');
            }
        }
        return out.toString();
    }

    private int writePanelLines(int x, int y, int width, List<String> lines, Color fg) {
        for (String line : lines) {
            for (String wrapped : wrap(line, width)) {
                if (y >= MAP_Y + MAP_H) return y;
                y = writeClipped(wrapped, x, y, width, fg);
            }
        }
        return y;
    }

    private void hline(int x0, int y, int x1, Color fg) {
        for (int x = x0; x <= x1 && x < W; x++) panel.write('-', x, y, fg, BG);
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    static List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isBlank()) { out.add(""); return out; }
        String[] words = text.split("\\s+");
        StringBuilder line = new StringBuilder();
        for (String word : words) {
            if (word.length() > width) {
                if (!line.isEmpty()) { out.add(line.toString()); line.setLength(0); }
                while (word.length() > width) { out.add(word.substring(0, width)); word = word.substring(width); }
                line.append(word);
            } else if (line.isEmpty()) {
                line.append(word);
            } else if (line.length() + 1 + word.length() <= width) {
                line.append(' ').append(word);
            } else {
                out.add(line.toString());
                line.setLength(0);
                line.append(word);
            }
        }
        if (!line.isEmpty() || out.isEmpty()) out.add(line.toString());
        return out;
    }
}
