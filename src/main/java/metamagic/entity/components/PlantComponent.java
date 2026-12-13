package metamagic.entity.components;

import metamagic.entity.Component;

import java.io.Serializable;

/** Growth over world time (§12: a player-planted tree keeps growing while absent). */
public final class PlantComponent implements Component, Serializable {
    private static final long serialVersionUID = 1L;
    private final long plantedTick;
    private Long lastGrowthMinute;
    private int growthStage; // 0 sapling, 1 young, 2 mature

    public PlantComponent(long plantedTick) {
        this.plantedTick = plantedTick;
        this.growthStage = 0;
    }
    public long lastGrowthMinute() { return lastGrowthMinute == null ? plantedTick : lastGrowthMinute; }
    public void grownThrough(long minute) { lastGrowthMinute = minute; }
    public long plantedTick() { return plantedTick; }
    public int growthStage() { return growthStage; }
    public void setGrowthStage(int growthStage) { this.growthStage = growthStage; }
}
