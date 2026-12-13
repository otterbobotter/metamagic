package metamagic.foundation;

/**
 * Kinds of Connection (§17, inspired by Pact): metaphysical strings between
 * entities representing relationships, associations, and shared histories.
 * Ownership is deliberately NOT here — it is Sovereignty (§19), and transferring
 * ownership must leave other Connections untouched (§23).
 */
public enum ConnectionKind {
    CREATED_BY,      // creator <-> creation
    HELD_BY,         // holder <-> held object (physical, transient)
    SHARED_HISTORY,  // two entities that have been through something together
    FAMILIARITY,     // long acquaintance (not legally ownership)
    SPIRIT_HOST,     // spirit <-> object it inhabits (§2 subjugation)
    OFFERING_TO,     // offered thing <-> receiving spirit
    CONTRACT,        // parties bound by a written agreement (§2 contract magic)
    OATH,            // spoken commitment
    WITNESSED,       // observer <-> event/entity they witnessed
    INHABITS,        // inverse reading of SPIRIT_HOST for the host side
    KINDRED_SPIRIT;  // same-affinity resonance (abstract, informational)
}
