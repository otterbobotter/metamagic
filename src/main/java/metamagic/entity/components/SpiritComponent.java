package metamagic.entity.components;

import metamagic.entity.Component;
import metamagic.entity.EntityId;
import metamagic.magic.SpiritAffinity;

import java.io.Serializable;

/**
 * Presence of a spirit (§55: spirits are participants in reality, not effects).
 * Usually on its own entity; when subjugated into an object the same component
 * is added to that object and boundHostId points back here conceptually —
 * see Foundations.bindSpirit for the canonical operation.
 */
public final class SpiritComponent implements Component, Serializable {
    private static final long serialVersionUID = 1L;
    private final SpiritAffinity affinity;
    private final String natureDescription;
    private EntityId boundHostId; // nullable when free-roaming
    private String dispositionNote = "";

    public SpiritComponent(SpiritAffinity affinity, String natureDescription) {
        this.affinity = affinity;
        this.natureDescription = natureDescription;
    }
    public SpiritAffinity affinity() { return affinity; }
    public String natureDescription() { return natureDescription; }
    public EntityId boundHostId() { return boundHostId; }
    public void setBoundHostId(EntityId boundHostId) { this.boundHostId = boundHostId; }
    public boolean isBound() { return boundHostId != null; }
    public String dispositionNote() { return dispositionNote; }
    public void setDispositionNote(String note) { this.dispositionNote = note == null ? "" : note; }
}
