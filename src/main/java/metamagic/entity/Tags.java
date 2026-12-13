package metamagic.entity;

import java.util.Set;

/**
 * Standardized Matter tags (§15). Starting vocabulary only — §15 envisions
 * ~200 tags eventually; grow this set as content needs it. Some tags are
 * mechanical (flammable, sharp), some magical (spirit-inhabited), some
 * purely descriptive (oak, crafted). HIDDEN_TAGS are never shown by ordinary
 * examination (§41); they surface only via magical investigation or the
 * developer debug overlay (§49).
 */
public final class Tags {
    private Tags() {}

    // Materials & composition
    public static final String WOOD = "wood", OAK = "oak", STONE = "stone", IRON = "iron",
            METAL = "metal", CLOTH = "cloth", LEATHER = "leather", BONE = "bone",
            GLASS = "glass", CERAMIC = "ceramic", PAPER = "paper", WAX = "wax",
            WATER_FILLED = "water-filled", LIQUID = "liquid";

    // Form / function
    public static final String FURNITURE = "furniture", TABLE = "table", CHAIR = "chair",
            TOOL = "tool", WEAPON = "weapon", BLADE = "blade", CONTAINER = "container",
            BOOK = "book", WRITTEN = "written", FOOD = "food", PLANT = "plant",
            TREE = "tree", DOOR = "door", STAIRS = "stairs";

    // Mechanical descriptors
    public static final String CRAFTED = "crafted", FLAMMABLE = "flammable", SHARP = "sharp",
            HEAVY = "heavy", LIGHT = "light", BREAKABLE = "breakable", BROKEN = "broken", DAMAGED = "damaged",
            WATERPROOF = "waterproof", LIVING = "living", SPIRIT = "spirit";

    // Magical / metaphysical (hidden from ordinary examination)
    public static final String SPIRIT_INHABITED = "spirit-inhabited",
            OFFERED = "offered", CONSECRATED = "consecrated",
            EXPIRED = "expired", REMNANT = "remnant", ANIMOUS = "animous";

    public static final Set<String> HIDDEN = Set.of(
            SPIRIT_INHABITED, OFFERED, CONSECRATED, EXPIRED, ANIMOUS);
}
