package metamagic.entity.components;

import metamagic.entity.Component;

import java.io.Serializable;

/**
 * Physical/object presentation: ASCII glyph and whether it blocks movement
 * (furniture, walls-as-objects). Distinct from Matter tags, which carry meaning.
 */
public final class ItemComponent implements Component, Serializable {
    private static final long serialVersionUID = 1L;
    private final char glyph;
    private final boolean blocksMovement;
    private final String observableDescription;

    public ItemComponent(char glyph, boolean blocksMovement, String observableDescription) {
        this.glyph = glyph;
        this.blocksMovement = blocksMovement;
        this.observableDescription = observableDescription;
    }
    public char glyph() { return glyph; }
    public boolean blocksMovement() { return blocksMovement; }
    public String observableDescription() { return observableDescription; }
}
