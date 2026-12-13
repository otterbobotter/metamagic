package metamagic.entity.components;

import metamagic.entity.Component;

import java.io.Serializable;

/**
 * Longevity (§18): the predetermined tick at which this entity ceases to exist
 * <em>as what it currently is</em>. Hidden from ordinary examination (§41);
 * reaching expiry does not silently delete the entity — the simulation
 * transforms/remembers its remnants and history.
 */
public final class LongevityComponent implements Component, Serializable {
    private static final long serialVersionUID = 1L;
    private long expiryTick;

    public LongevityComponent(long expiryTick) { this.expiryTick = expiryTick; }

    public long expiryTick() { return expiryTick; }
    public void setExpiryTick(long expiryTick) { this.expiryTick = expiryTick; }
    public long remainingTicks(long nowTick) { return Math.max(0, expiryTick - nowTick); }
    public boolean expiredAt(long nowTick) { return nowTick >= expiryTick; }
}
