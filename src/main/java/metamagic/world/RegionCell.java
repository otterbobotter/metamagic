package metamagic.world;

import metamagic.magic.SpiritAffinity;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * One cell of the overworld (§8, §11, §12). Distant cells exist only at this
 * abstract level — aggregate statistics, spirit affinities, and history —
 * until a player approaches and a detailed LocalMap is generated consistently
 * with the accumulated history (§12 Deferred detail generation).
 */
public final class RegionCell implements Serializable {
    private static final long serialVersionUID = 1L;
    private Terrain majorTerrain;
    private double elevation;
    private double moisture;
    private String settlementName; // nullable
    private int population;
    private boolean atWar;
    private boolean damaged;
    private final Set<SpiritAffinity> spiritAffinities = new LinkedHashSet<>();
    private final List<String> history = new ArrayList<>();

    public RegionCell(Terrain majorTerrain, double elevation, double moisture) {
        this.majorTerrain = majorTerrain;
        this.elevation = elevation;
        this.moisture = moisture;
    }
    public Terrain majorTerrain() { return majorTerrain; }
    public void setMajorTerrain(Terrain t) { this.majorTerrain = t; }
    public double elevation() { return elevation; }
    public double moisture() { return moisture; }
    public String settlementName() { return settlementName; }
    public boolean hasSettlement() { return settlementName != null; }
    public void setSettlement(String name, int population) { this.settlementName = name; this.population = population; }
    public int population() { return population; }
    public void setPopulation(int population) { this.population = population; }
    public void adjustPopulation(int delta) { this.population = Math.max(0, this.population + delta); }
    public boolean atWar() { return atWar; }
    public void setAtWar(boolean atWar) { this.atWar = atWar; }
    public boolean damaged() { return damaged; }
    public void setDamaged(boolean damaged) { this.damaged = damaged; }
    public Set<SpiritAffinity> spiritAffinities() { return Set.copyOf(spiritAffinities); }
    public void addSpiritAffinity(SpiritAffinity a) { spiritAffinities.add(a); }
    public List<String> history() { return List.copyOf(history); }
    public void addHistory(String event) { history.add(event); }
}
