# Metamagic — Magical Theory

Companion to notes.md. This records creator decisions and clarifications; implementation details and illustrative examples are not additional laws.

## Foundations

**Matter:** numerical mass plus descriptive tags. Around 200 standardized tags is an initial aspiration, not a quota. Some tags have physical or magical meaning; others are descriptive. No detailed physics, molecular or voxel simulation.

**Information:** a form of Sovereignty through knowing something better than others or controlling what is known about it. Acquiring knowledge changes the observer, not the subject. False belief is Interpretation or lack of Information. Firsthand experience outweighs mere book learning in many circumstances. Long possession builds knowledge of weight, imperfections and history alongside Connections and Sovereignty. Touching or repeatedly examining an object is not intimate familiarity; genuinely new knowledge and experience matter. No fixed quantitative formula has been approved.

**Connection:** metaphysical strings joining things, inspired by Pact. Relationships, associations and histories matter. Many can coexist. They can be manipulated; exact strength, decay and contradiction rules remain open. Ownership transfer preserves existing Connections.

**Longevity:** hidden absolute expiration date when an entity ceases to be what it currently is. Originally conceived as fate: shortening a golf ball's remaining lifespan to improve bounce brings its eventual failure sooner. Latest creator clarification explicitly accepts simplified implementation: at expiry the object becomes unusable garbage/remnant; no elaborate causal story is required. Preserve history where relevant. Do not expose expiry through ordinary examination.

**Sovereignty:** authority over something, arising through ownership, creation, use, experience, Information, Connections and institutional authority. Multiple claims can coexist. A king has some authority over a sword in his realm, but its maker or wielder generally has more; magic explicitly establishing total ownership may change this. Transfer of ownership reduces the previous owner's Sovereignty and increases the recipient's, without erasing Connections. Sovereignty cannot exist over something that no longer exists as that entity.

**Interpretation:** how spirits understand an action and resonate with what they think it means. Other observers' beliefs influence spiritual interpretation. It is itself a kind of Connection. Breaking a sword may be surrender, sacrifice, destruction or liberation, depending on context. Interpretation needs an observer, including spirits. Do not confuse the model's output with something the player automatically knows.

## Fundamental laws and limits

- Nothing is free: every magical benefit requires payment. Payment may involve foundations, offerings or obligations where the tradition permits. Exact exchange rules and comparative values are not settled. A proposed, invalid or unpaid cost cannot buy a benefit. Lossy conversions should prevent infinite power loops; no universal conversion table is approved.
- Earlier design discussed needing two or more strong foundations; exact criteria remain unresolved, especially with qualitative foundations. Do not hardcode an arbitrary threshold as canon.
- Backlash may arise from law violations or adverse spirit reactions. The practitioner bears responsibility; it cannot simply be redirected onto another person. Others may manipulate circumstances to induce mistakes. Specific consequences remain undecided.
- Expiration generally diminishes associated foundations. A particularly significant destruction or its Interpretation may strengthen or preserve relationships instead. Full conservation rules and range of transferable properties remain open.
- Magic should be learnable rather than arbitrary dice rolls. Different interpretations can produce different outcomes for meaningful reasons. AI judgment is experimental, not authority to break laws.

## Spirits and traditions

Spirits exist throughout the world and are drawn to things corresponding to their nature: water near lakes, growth in a forest regenerating after fire, hatred near sites of relevant history. They are participants, not merely labels for spells.

Initial traditions (not a finalized spell list):

1. Weather manipulation: basic local weather control; mechanics and costs open.
2. Spirit subjugation: capture minor spirits and place them within objects to grant some autonomy. Practitioners may specialize in particular spirit affinities. Binding primitive alone does not constitute a full tradition.
3. Shamanism: show, draw or speak the desired result, provide an offering, and spirits decide whether the task is worth it. Interpretation and trade matter. A rain-only keyword demo is not the full system.
4. Contracts: written agreements signed by the parties carry magical weight. Language and commitments matter; breach and consequences remain open.

Characters ordinarily die; under special circumstances they may become ghosts or spirits. Becoming a spirit is rare and requires wholly embodying something, usually before death but possibly at death. Exact mechanics undecided.

## Discovery and implementation

The player uses ordinary actions, not an unlocked spell menu. Books, NPCs, observation and experimentation can teach magic. Players can invent new traditions through combinations of existing laws; no 'create tradition' button. Traditions have names, but classification is not a restriction. Character knowledge and player knowledge differ.

Use a small model to judge subjective tasks where useful. Shared JSON instructions and specialized editable prompts plus relevant actual world context; Java applies validated effects. Never permit invented entities or arbitrary state mutation. Do not silently use keyword matching as if it were semantic judgment. Keep diagnostics separate from immersion. No model is selected yet; exact prompts and response schema should be tested experimentally.
