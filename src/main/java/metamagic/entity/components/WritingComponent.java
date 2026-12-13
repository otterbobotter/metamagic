package metamagic.entity.components;

import metamagic.entity.Component;

import java.io.Serializable;

/**
 * Text written on an object (§39 writing; §2 contract magic reads agreements
 * from such text). Signers are recorded as entities: a written agreement's
 * magical weight comes from who signed, under what circumstances (§2).
 */
public final class WritingComponent implements Component, Serializable {
    private static final long serialVersionUID = 1L;
    private String text;
    private final java.util.List<metamagic.entity.EntityId> signerIds = new java.util.ArrayList<>();

    public WritingComponent(String text) { this.text = text; }
    public String text() { return text; }
    public void setText(String text) {
        if (!this.text.equals(text)) signerIds.clear();
        this.text = text;
    }
    public java.util.List<metamagic.entity.EntityId> signerIds() { return java.util.List.copyOf(signerIds); }
    public void addSigner(metamagic.entity.EntityId signer) { if (!signerIds.contains(signer)) signerIds.add(signer); }
}
