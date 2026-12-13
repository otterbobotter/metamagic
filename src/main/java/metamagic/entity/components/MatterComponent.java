package metamagic.entity.components;

import metamagic.entity.Component;

import java.io.Serializable;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Matter (§15): numerical mass + descriptive tags. Tags may be mechanical,
 * magical, or purely descriptive. ~200 standardized tags are envisioned;
 * the set in {@code metamagic.entity.Tags} is the growing starting list.
 */
public final class MatterComponent implements Component, Serializable {
    private static final long serialVersionUID = 1L;
    private double massKg;
    private final Set<String> tags = new LinkedHashSet<>();

    public MatterComponent(double massKg, Set<String> tags) {
        this.massKg = massKg;
        if (tags != null) this.tags.addAll(tags);
    }

    public double massKg() { return massKg; }
    public void setMassKg(double massKg) { this.massKg = massKg; }
    public void addMassKg(double delta) { this.massKg = Math.max(0.0, this.massKg + delta); }
    public Set<String> tags() { return Set.copyOf(tags); }
    public boolean hasTag(String tag) { return tags.contains(tag); }
    public void addTag(String tag) { tags.add(tag); }
    public boolean removeTag(String tag) { return tags.remove(tag); }
}
