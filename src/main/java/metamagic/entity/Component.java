package metamagic.entity;

import java.io.Serializable;

/**
 * Marker for components (§10). Entities are bags of components plus
 * relationships and history — no rigid class hierarchy. Adding a component
 * (e.g. a spirit inhabiting a rock) grants new capabilities without the
 * entity becoming a different Java class.
 */
public interface Component extends Serializable {
}
