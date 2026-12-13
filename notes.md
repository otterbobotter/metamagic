# Metamagic — Project Design Document

## Instructions for the Development Agent

This document describes the intended design of Metamagic.

- Treat established design decisions as requirements.
- Treat provisional decisions as subject to experimentation.
- Do not silently invent fundamental magical laws.
- Undecided mechanics should remain flexible until tested or discussed.
- Technical implementation decisions are largely delegated to the development agent.
- Prioritize working systems over unnecessary abstractions.
- Avoid implementing features merely because they are technically possible.
- Keep computational requirements reasonable.
- Update this document when significant design decisions are made.

The project creator primarily handles game design, magical theory, lore, and creative direction. The development agent handles approximately 80% of the programming.

---

# A. Vision & MVP Scope

## 1. First Playable Milestone

A small, procedurally generated ASCII sandbox in which the player can explore, interact with objects, encounter NPCs, and experiment with magic.

Magic takes priority over world complexity. The initial world only needs enough content to support meaningful magical experimentation.

Consider existing Java world-generation libraries before attempting to develop a complex generator from scratch.

This is a systemic sandbox, not necessarily a roguelike.

## 2. Initial Magical Systems

Four magical traditions should initially exist.

### Weather Manipulation

Basic manipulation of local weather conditions.

Specific rituals, requirements, limitations, and costs remain undecided.

### Spirit Subjugation

Minor spirits can be captured and placed inside objects, granting those objects some degree of autonomy.

Practitioners may specialize in subjugating particular types of spirits rather than spirits generally.

For example, a practitioner might specialize in capturing water spirits.

### Shamanism

A practitioner communicates a desired outcome through speech, drawings, demonstrations, or other actions.

The practitioner provides an offering.

Spirits interpret the request and independently determine whether performing the requested action is worth the offering.

AI may be useful for interpreting these requests and determining spiritual responses.

### Contract Magic

Written agreements signed by participating parties carry magical weight.

The meaning, circumstances, and commitments established by a contract can produce magical consequences.

AI may be useful for interpreting contractual language and intent.

The exact mechanics of these four traditions remain undecided.

## 3. Inspirations

- Pact: Spirits, Connections, Interpretation, rituals, and magical laws.
- Dwarf Fortress Adventure Mode: Procedural generation, exploration, persistence, and systemic simulation.
- UnReal World: Environmental interaction and ordinary physical activities.
- A Darker Shade of Magic: Magical traditions and worldbuilding.
- The Magicians: Technical, complex, and circumstantial magic.
- Jujutsu Kaisen: Supernatural lore and magical agreements.
- The Dresden Files: Spirits, supernatural entities, and magical practices.

These are inspirations, not requirements to reproduce their mechanics directly.

## 4. Players and Platforms

- Java-based cross-platform application.
- Linux and Windows are the primary supported platforms.
- macOS compatibility is acceptable but is not a development priority.
- Intended for personal use and eventual community participation.

## 5. Gameplay Objectives

Metamagic is a pure sandbox.

There is no predefined victory condition, mandatory storyline, or final objective.

Players generate a world and carve out a place within it.

The game should theoretically remain playable indefinitely.

Different generated worlds should provide different experiences.

Multiple characters can be played within the same persistent world.

World persistence must be independent of character persistence.

## 6. Ambition and Scope

Metamagic is a community-oriented project, not a commercial AAA game.

It is intended to provide a foundation for communities such as punix, tilde.town, and cntrclub to experiment with, modify, and expand.

Priorities include:

- Extensibility.
- Magical depth.
- Interesting interactions.
- Community contributions.
- Reasonable computational requirements.

Graphical sophistication is not a priority.

---

# B. Core Simulation Loop

## 7. Time Model

**Creator decision, superseding real-time simulation.** The world advances
in turns measured by elapsed simulated time. Six seconds is a useful
reference for a short action. It imposes no fixed round, action slots or
movement allowance. Movement, attacks, speech, writing, crafting, rituals
and other actions each take an appropriate duration. Exact durations are
provisional, configurable and may vary with individual capabilities.

Players, people, animals and spirits share the same timeline. Short actions
accumulate. Other participants can act during a longer action. Environmental
processes, aging, Longevity and all levels of simulation use elapsed world
time. Skip empty intervals and calculate deferred changes from timestamps.

Thinking, typing and navigating menus cost no time. Deliberate waiting and
interrupting long actions are required. The current experiment keeps time
already spent and applies effects on completion. Ritual costs and other
magical consequences of interruption remain open design questions.

## 8. World Model

Use a regional world model.

The world consists of:

- An overworld containing major geographical features and settlements.
- Detailed local maps entered from the overworld.
- Two-dimensional tile-based environments.
- Buildings with separate accessible floors.

Buildings may contain multiple stories connected through stairs or similar transitions.

Do not implement a universal three-dimensional Z-level simulation like Dwarf Fortress.

Building floors can be represented as separate interconnected maps.

World size is independent of screen size.

## 9. Determinism

World generation should be inspired by Dwarf Fortress.

Seeded generation is a desirable technical option, although strict reproducibility is not a finalized requirement.

Magic should not succeed or fail because of arbitrary random success rolls.

AI-based Interpretation may introduce variability, but outcomes should be influenced by actual circumstances.

Unpredictability is acceptable. Meaningless randomness is not the intended basis of magic.

## 10. Entity Model

Use a component-based entity architecture.

Entities consist of properties, components, relationships, and capabilities rather than rigid inheritance hierarchies.

An ordinary object may acquire new capabilities through magic without becoming an entirely different Java class.

For example, a rock inhabited by a spirit might acquire autonomy or awareness.

Players, NPCs, spirits, and ordinary objects should operate within the same underlying simulation wherever practical.

## 11. Initial World Contents

### Geography

- Mountains.
- Rivers.
- Lakes.
- Forests.
- Other major geographical features.

### Settlements

- Cities.
- Buildings.
- Interiors.
- Major roads.
- Ordinary objects distributed throughout appropriate environments.

### Humans

Humans primarily inhabit cities.

Some humans travel along major roads.

### Animals

Wild animals generally avoid human settlements.

### Spirits

Spirits exist throughout the world.

They are attracted to environments, objects, and circumstances corresponding to their nature.

Examples:

- Water spirits may gather around lakes and rivers.
- Growth spirits may gather in forests regenerating after fires.
- Spirits associated with hatred may gather around places with relevant histories or circumstances.

Spirit distribution should reflect the nature and history of the environment.

## 12. Autonomous World Simulation

The world functions independently of the player.

However, use Simulation Level of Detail (Simulation LOD) to reduce computational requirements.

### Active Simulation

Nearby entities receive detailed individual simulation.

### Persistent Simulation

Entities that players have previously encountered or affected retain their identities, histories, and relevant changes.

They do not necessarily require continuous full simulation.

### Abstract Simulation

Distant and unexplored regions simulate aggregate statistics and major events without individually simulating every inhabitant.

Examples of abstract information include:

- Population.
- Birth and death statistics.
- Wars.
- Political changes.
- Major historical events.
- Environmental changes.

When the player approaches a region, generate its details consistently with its accumulated history.

### Player Interaction Priority

Player interactions increase the importance of an entity.

A tree planted by the player must continue growing while the player is absent.

A previously encountered NPC must remain consistent with their history.

If the player leaves a city before a war and later returns, the consequences of that war should be reflected in the city.

An unexplored city experiencing war does not need to individually simulate every soldier.

It may instead track the war and its aggregate consequences until detailed simulation becomes necessary.

News of distant events may reach the player without requiring those regions to be fully simulated.

---

# C. The Six Foundations

The six foundations are:

1. Matter
2. Information
3. Connection
4. Longevity
5. Sovereignty
6. Interpretation

These foundations are not necessarily independent.

They influence, overlap with, and depend upon one another.

## 13. Foundation Representation

Different foundations require different representations.

| Foundation | Representation |
|------------|----------------|
| Matter | Numerical mass and descriptive tags |
| Information | Knowledge and control over knowledge |
| Connection | Relationships between entities |
| Longevity | Expiration timestamp |
| Sovereignty | Contextual authority over entities |
| Interpretation | Meaning attributed to circumstances by spirits |

Matter and Longevity have straightforward numerical representations.

Information, Connection, Sovereignty, and Interpretation are considerably more subjective.

Do not arbitrarily reduce these four foundations to numerical statistics without sufficient justification.

AI may assist in evaluating subjective foundations.

The exact implementation remains undecided.

## 14. Foundation Conversion

Conversions between foundations are imperfect.

Conversion loss is intended to prevent infinite magical power loops.

AI may assist in determining conversions involving subjective foundations.

However, AI-based conversion is an experimental approach rather than a finalized implementation requirement.

Numerical operations should use conventional programming where appropriate.

There is currently no established universal conversion table or mathematical formula.

Do not invent one and treat it as an established fundamental law.

## 15. Matter

Matter consists of:

- Numerical mass.
- Descriptive tags.

Approximately 200 standardized tags are envisioned initially.

This number is flexible.

Some tags have mechanical significance.

Some tags have magical significance.

Some tags merely describe an object.

Example:

{
    "name": "Wooden Chair",
    "mass": 5.2,
    "tags": [
        "wooden",
        "oak",
        "furniture",
        "crafted",
        "flammable"
    ]
}

Avoid:

- Detailed material physics.
- Molecular composition simulation.
- Voxel models.
- Unnecessary physical statistics.
- Expensive calculations that do not contribute meaningfully to gameplay.

## 16. Information

Information is effectively a form of Sovereignty derived from knowledge.

Knowing something more intimately than others grants greater magical influence over it.

Controlling what others know about something can also grant influence.

Learning about an object increases the observer's Information, not the object's Information.

Firsthand experience is generally more valuable than theoretical knowledge.

For example, someone who has possessed an object for centuries may know its exact weight, imperfections, and history.

Their combination of Information, Connection, and Sovereignty would generally outweigh someone who has merely read extensively about that object.

False beliefs are considered Interpretation or a lack of Information.

Information alone does not automatically outweigh other foundations.

## 17. Connection

Connections are metaphysical strings between entities, heavily inspired by Pact.

Connections represent:

- Relationships.
- Associations.
- Shared histories.
- Other meaningful links between entities.

An entity may possess numerous Connections simultaneously.

Connections may differ in significance and strength.

Connections are subject to magical manipulation.

Examples include:

- A creator and their creation.
- An owner and their possession.
- Two individuals with a shared history.
- A spirit and its host.

The precise implementation and rules for manipulating Connections remain undecided.

## 18. Longevity

Longevity is the predetermined point in time when something ceases to exist as what it currently is.

It is not merely durability, age, or physical health.

A golf ball has a point in time when it will cease being a golf ball.

This might occur through gradual degradation, destruction, or some other circumstance.

The particular circumstance causing expiration is secondary.

Magically altering Longevity alters the circumstances leading toward expiration.

For example:

A golf ball has 20 years of remaining Longevity.

A practitioner sacrifices half of its remaining Longevity to improve its ability to bounce.

The golf ball now has 10 years of remaining Longevity.

The circumstances leading toward its eventual expiration are accelerated accordingly.

This might manifest through increased wear, degradation, or other circumstances.

The world should accommodate changes to Longevity rather than simply deleting entities when their expiration timestamp is reached.

Longevity is closer to manipulating fate than manipulating durability.

An entity's expiration date is normally hidden from the player.

It may be discovered through appropriate magical investigation.

How the simulation enforces altered expiration dates remains undecided.

## 19. Sovereignty

Sovereignty represents the authority an entity possesses over another entity, object, or place.

Sovereignty can arise through:

- Ownership.
- Creation.
- Possession.
- Familiarity.
- Information.
- Connections.
- Institutional authority.
- Magical agreements.

Multiple entities can simultaneously possess Sovereignty over the same object.

Direct relationships generally carry more weight than indirect institutional authority.

For example, a king possesses some Sovereignty over a sword within his kingdom.

However, the sword's maker or wielder generally possesses greater Sovereignty over it.

A magical practice specifically concerned with establishing complete ownership could change this balance.

There is no universal hierarchy that determines Sovereignty independently of circumstances.

## 20. Interpretation

Interpretation describes how spirits understand what someone is doing.

Spirits respond to the perceived meaning of an action rather than merely its physical consequences.

Other people's beliefs and perceptions influence how spirits interpret circumstances.

Interpretation is itself a form of Connection.

Spirits observe actions and resonate with what they perceive those actions to represent.

Identical physical actions can therefore produce different magical consequences.

For example, breaking a sword might represent:

- Surrender.
- Sacrifice.
- Destruction.
- Liberation.

The surrounding circumstances and perceived meaning influence which spirits resonate with the action.

AI is a strong candidate for evaluating Interpretation.

## 21. Backlash

Practitioners are responsible for their own magical actions.

Backlash may result from violating fundamental laws or adverse reactions from spirits.

Backlash cannot simply be redirected onto another individual.

Another individual may manipulate circumstances to increase the likelihood of a practitioner making a mistake.

However, responsibility for the practitioner's actions remains with the practitioner.

The precise manifestations and severity of backlash remain undecided.

## 22. Contradictory and Invalid Foundations

Certain foundations depend upon the existence of other foundations.

For example:

- Sovereignty cannot exist over something that no longer exists as that entity.
- Interpretation cannot exist without an observer, including spirits.

When an entity ceases to exist, its associated foundations generally diminish.

For example, a broken object may possess fewer or weaker Connections than it previously possessed.

However, destruction may itself be extremely significant.

In such circumstances, the significance or Interpretation of destruction may preserve or strengthen certain foundations.

The precise mechanics for resolving contradictory Connections remain undecided.

## 23. Property Transfer

Property can be transferred between entities.

When ownership is transferred:

- The previous owner loses some Sovereignty.
- The recipient gains some Sovereignty.
- Existing Connections remain untouched.

An object's history is not erased when its ownership changes.

The full range of transferable physical and metaphysical properties remains undecided.

## 24. Conservation

Foundations may diminish or degrade when their associated entity expires.

Significant events may instead strengthen particular foundations.

Conversions are lossy.

Straightforward infinite conversion loops should not be possible.

A complete universal conservation law has not yet been established.

---

# D. Magic Systems and Discovery

## 25. Initial Magical Traditions

The initial magical traditions are:

- Weather manipulation.
- Spirit subjugation.
- Shamanism.
- Contract magic.

See Section 2 for descriptions.

## 26. Mechanical Differences

Individual magical traditions possess their own requirements, processes, and methods of manipulating the foundations.

All traditions operate under the same underlying fundamental laws.

Different traditions should be capable of interacting in unexpected ways.

Such interactions should not require exceptions to the fundamental laws.

The individual mechanics of each tradition remain undecided.

## 27. Discovery

Players discover magic through:

- Experimentation.
- Observation.
- Books.
- NPCs.
- Other interactions with the world.

Magic should not primarily be represented by an unlocked ability menu.

Knowing how to perform magic should be meaningfully different from possessing a predefined spell.

Magic should emerge from actions and circumstances.

## 28. Individual Knowledge

Magical knowledge should be associated with individual characters rather than automatically becoming globally available after discovery.

Players themselves can retain knowledge between characters and share discoveries with other players.

The distinction between player knowledge and character knowledge requires further consideration.

## 29. Inventing Magic

Players should be capable of inventing new magical practices and traditions.

There must not be a dedicated "Create Magical Tradition" button.

Innovation should occur naturally through experimentation and discovering new applications of existing laws.

The player should be able to establish new practices without the game needing to explicitly classify them as new traditions.

## 30. Magical Classifications

Named magical traditions exist within the world.

Their names and classifications describe existing practices.

They should not act as artificial restrictions on what a player is capable of doing.

---

# E. World and Content

## 31. World Generation

Use procedural regional world generation inspired by Dwarf Fortress.

An existing suitable Java world-generation library is preferred if one is available.

The world should generate:

- Major geographical features.
- Settlements.
- Roads.
- Buildings.
- Relevant populations.
- Appropriate local environments.

World size and generation algorithms are delegated to the development agent.

Avoid excessive complexity in the initial generator.

## 32. Terrain

The world contains major geographical features alongside detailed local environments.

Buildings may contain multiple accessible floors.

A universal Z-level system is not desired.

The technical distinction between terrain and entities is delegated.

## 33. Creatures and NPCs

Humans primarily inhabit cities and major roads.

Animals generally avoid human activity.

Spirits inhabit environments corresponding to their affinities.

Specific NPC personalities, professions, creatures, and behaviors remain open for development.

## 34. Items and Objects

The world should contain a reasonable variety of ordinary objects, materials, tools, and interactable things.

Objects use the component-based entity architecture.

Physical representation primarily consists of mass and tags.

A fixed initial item list has not been established.

## 35. Crafting

Crafting consists of combining and manipulating components.

The resulting object's tags depend upon:

- Materials.
- Components.
- Construction method.
- Practitioner experience.
- Tools used.
- Time invested.

Identical materials do not necessarily produce identical objects.

Crafting should not require voxel modeling or excessively detailed physical simulation.

## 36. Death

Characters ordinarily die.

Under appropriate circumstances, they may become ghosts or spirits.

Becoming a spirit is exceptionally rare.

It requires an individual to fully and wholly embody something.

This transformation normally occurs before death but may occur at the moment of death.

Ghosts and spirits are not necessarily equivalent.

The precise metaphysical consequences of death remain undecided.

---

# F. Player Interaction and UI

## 37. Interface

Use an ASCII interface.

AsciiPanel is the proposed rendering library.

An initial resolution of 80 x 40 characters has been proposed.

Use comfortable, readable colors.

Avoid unnecessarily bright or visually uncomfortable color combinations.

Exact panel arrangement, screen layout, and font selection are delegated.

## 38. Input

Keyboard-based interaction.

Specific keybindings are delegated.

Mouse support is not currently required.

## 39. Ordinary Actions

Players should have access to as many reasonable ordinary actions as practical.

Potential actions include:

- Moving.
- Holding.
- Picking up.
- Dropping.
- Examining.
- Speaking.
- Writing.
- Reading.
- Breaking.
- Combining.
- Interacting with objects.

This is not an exhaustive or permanently restricted list.

The simulation should support expressive ordinary interactions wherever practical.

## 40. Speaking and Writing

Interactions should be as free-form as reasonably practical.

Free-text input is particularly relevant to:

- Shamanism.
- Contract magic.
- Interpretation.
- Other semantic magical interactions.

AI may assist with understanding language and intention.

Exact parsing and validation mechanisms remain undecided.

## 41. Examination

Ordinary examination should provide as much reasonably observable information as possible.

Magical properties and hidden metaphysical information should not automatically be displayed.

Characters must obtain such Information through appropriate magical practices.

## 42. Inventory

Status: Undecided.

The following mechanics have not been finalized:

- Inventory limits.
- Carrying capacity.
- Hands.
- Equipment slots.
- Containers.
- Holding versus carrying.

## 43. Feedback

Ordinary interactions should provide meaningful feedback.

Magical information should remain hidden unless appropriately obtained.

When a character successfully investigates something magically, the game should provide answers.

Opening an interface or examining an ordinary UI panel does not constitute magical investigation.

A separate developer-only debugging interface may be useful.

---

# G. Technical Architecture

## 44. Multiplayer

Multiplayer is a low-priority, optional feature.

It may never be implemented.

Community participation may instead consist of:

- Sharing discoveries.
- Sharing magical practices.
- Sharing worlds.
- Sharing stories.
- Modifying the game.
- Contributing new content.

Networking should not complicate early development.

Do not prioritize multiplayer over the core simulation.

## 45. Technology Stack

- Language: Java 21.
- Build system: Maven.
- Proposed rendering library: AsciiPanel.
- Interface: ASCII.
- Entity architecture: Component-based.
- AI integration: Experimental.

Specific dependency versions, fonts, AI models, and libraries are delegated.

AI integration should serve an actual mechanical purpose.

Do not include AI merely to advertise that the project uses AI.

## 46. Package Structure

Status: Delegated.

Choose an appropriate package structure.

Avoid unnecessary abstractions and excessive architectural complexity.

The simulation should remain independent of its rendering implementation wherever practical.

## 47. Persistence

Persistent worlds are required.

World state must survive character death and character changes.

The game must preserve:

- Meaningful player interactions.
- Relevant entity identities.
- Entity histories.
- Major world events.
- Changes to previously encountered environments.

Save formats and serialization mechanisms are delegated.

## 48. Testing

Status: Delegated.

Automated testing is desirable, particularly for:

- Fundamental laws.
- Foundation conversions.
- World persistence.
- Simulation consistency.
- Entity interactions.
- Accidental infinite loops.
- Violations of established magical laws.

Exact testing tools and coverage requirements are delegated.

Tests must not silently establish undecided magical mechanics as permanent rules.

## 49. Logging and Debugging

Status: Delegated.

Developer-facing tools may expose:

- Internal simulation state.
- Foundation information.
- Magical decisions.
- Spirit interpretations.
- Entity histories.
- AI inputs and outputs.

These tools should remain distinct from ordinary player-facing information.

## 50. Performance

The game should remain lightweight enough to run on relatively low-powered computers.

Performance should be achieved through:

- Selective simulation.
- Abstract regional simulation.
- Deferred detail generation.
- Simplified object representations.
- Avoidance of unnecessary calculations.

Do not implement detailed physical simulations unless they provide meaningful gameplay.

Specific world sizes, entity limits, and performance benchmarks remain undecided.

---

# H. Project Logistics

## 51. Maven

Maven is the selected build system.

Whether to use a globally installed Maven distribution or Maven Wrapper is delegated.

Permission to install additional system software has not been explicitly established.

## 52. Version Control and Licensing

The project uses the custom Metamagic-3302 License.

The full license is contained in LICENSE.md.

The license permits modification, redistribution, and incorporation into other projects, subject to its conditions.

It prohibits selling the original project or superficially modified versions.

It permits commercial use in substantially different projects containing significant original functionality or content.

Publicly distributed projects incorporating licensed material must include:

"metamagic-3302 is cool"

The repository location, remote repository, and Git workflow are delegated or undecided.

The custom license is source-available rather than a standard open-source license.

It has not been legally reviewed.

## 53. Design Documentation

notes.md functions as the living design document.

It should distinguish:

- Established requirements.
- Provisional decisions.
- Experimental mechanics.
- Undecided requirements.
- Delegated implementation decisions.

The development agent must not silently turn tentative ideas into permanent fundamental laws.

## 54. Development Workflow

Approximately 80% of coding is delegated to AI.

The project creator primarily handles:

- Magical theory.
- Game design.
- Lore.
- Creative direction.
- Evaluation of results.

The development agent primarily handles:

- Implementation.
- Technical architecture.
- Testing.
- Debugging.
- Maintenance.

Development should proceed iteratively.

Build enough of the simulation to experiment with an idea before committing to increasingly complex implementations.

There is no fixed development schedule.

## 55. Additional Design Principles

### Magic Is Not a Player Ability

Magic emerges from interactions with the world and its underlying laws.

Do not hardcode individual magical traditions as player abilities.

### Spirits Are Participants in Reality

Spirits inhabit the world, interpret actions, resonate with circumstances, and influence magical consequences.

They are not merely visual effects or explanations for hardcoded spells.

### History Matters

An object's history affects its Connection, Information, Sovereignty, and Interpretation.

Ownership changes must not erase that history.

### The World Exists Independently of the Player

The player is an inhabitant of the world, not its central purpose.

The world should continue to change independently of the player's immediate actions.

### Complexity Should Produce Gameplay

Do not implement detailed simulations merely because they are technically possible.

Complexity should contribute to interesting interactions or meaningful consequences.

### AI Should Have a Purpose

AI should be used where contextual judgment and semantic interpretation are difficult to achieve through conventional programming.

Its inclusion should be justified by functionality rather than novelty.

AI integration must remain consistent with the fundamental laws of the simulation.

---

# Outstanding Design Decisions

The following decisions remain unresolved.

They do not all need to be resolved before development begins.

## High Priority

- How AI evaluates subjective foundations consistently.
- How foundation conversion is implemented.
- How altered Longevity influences future circumstances.
- Exact mechanics of weather manipulation.
- Exact mechanics of spirit subjugation.
- Exact mechanics of shamanism.
- Exact mechanics of contract magic.
- How AI-generated decisions are validated against fundamental laws.

## Medium Priority

- How Connections are represented and manipulated.
- What specifically constitutes contradictory Connections.
- How contradictory foundations are resolved.
- What consequences backlash produces.
- The limits of transferable properties.
- Inventory and physical interaction mechanics.
- The distinction between ghosts and spirits.
- How magical knowledge is represented and retained.

## Low Priority

- Final screen layout.
- Final keybindings.
- Multiplayer implementation.
- Specific serialization formats.
- Final dependency selection.

---

# Central Objective

Metamagic is intended to be a persistent, explorable, community-extensible world in which magic is discovered through understanding reality rather than acquired through predefined abilities.

Individual magical traditions operate within shared fundamental laws.

The interaction between these traditions, ordinary actions, spirits, history, and interpretation should produce interesting and unexpected possibilities.

The objective is not to simulate everything.

The objective is to simulate enough that interesting things can happen naturally.

---

# Development Log — Delegated Decisions (2026-12-13)

Recorded per §53: these are implementation decisions made by the development
agent under delegated authority (§46, §51, §54). They are **not** new
fundamental laws. Items marked provisional/experimental remain subject to
playtesting and discussion.

- **Build:** Maven Wrapper (3.9.11) checked in; no system Maven needed (§51).
  Java release target 21 (§45). AsciiPanel is vendored from source (MIT,
  pinned commit `1dda637`, see `third_party/asciipanel/PROVENANCE.md`) because
  it has no stable Maven Central coordinate; runtime dependencies: none (§45).
- **License filename:** the license file is `LICENSE.md` (§52) — renamed from
  an initial `licence.md` draft to match this document and convention. Content unchanged.
- **Packages:** `metamagic.{core,entity(.components),foundation,world,magic,sim,ui,persistence}`
  (§46). Simulation is independent of rendering and runs fully headless.
- **Clock (revised after Pass A):** elapsed simulated seconds per action (§7).
  Persisted dates retain whole-minute precision, with seconds carried on the world.
- **Foundation representations (§13):** Matter = mass + tags; Longevity =
  absolute expiry tick (expiry transforms an entity into a history-bearing
  remnant, never deletes it); Information = per-observer `KnowledgeEntry`
  records with a qualitative derived `Familiarity`; Connection and Sovereignty
  = record lists in the world graph (qualitative `Strength`, no raw statistics).
- **World shapes [provisional]:** overworld 48×32 cells; detailed local maps
  56×36, generated deferred per cell with per-cell reseeding; settlement houses
  are walls on the outdoor map with door transitions into separate interior
  floor maps (one two-storey house included) (§8, no Z-levels).
- **LOD (§12):** ACTIVE = player's current map; PERSISTENT = player-touched
  entities anywhere (light sim: expiry + growth always, anywhere); ABSTRACT =
  region-cell statistics (population drift, rare wars) with consequences
  reflected on visit.
- **Inventory [provisional]:** unbounded held-set on `ActorComponent` until
  §42 is decided.
- **Plant growth [provisional]:** stage thresholds at 150 / 1500 ticks.
- **Interpretation pipeline (§20, §45):** ordinary actions → immutable
  request snapshot → interpreter (rule-based default; optional LLM via
  `METAMAGIC_AI_ENDPOINT`/`_API_KEY`/`_MODEL`, OpenAI-compatible, with rule
  fallback) → **proposals only** → `InterpretationValidator` (backlash
  non-redirection §21, lossy-conversion cost safeguard §14, sovereignty basis
  §19, observer requirement §22, spirit-binding contradiction §22) → applied
  effects + persistent interpretation records + debug log (§49). See
  `AI_INTERPRETATION.md`. Spirit presence radius 6 tiles; offering fitness
  rules and the minimal weather/liberation proposals are experimental (§54),
  not established tradition mechanics (§2/§25 remain undecided).
- **Persistence [provisional format]:** Java-serialization whole-world saves
  (`Ctrl+S`, `--load`); documented as version-fragile, to be replaced (§47).
- **UI (§37/§38):** AsciiPanel 80×40, map viewport 54×28 + status panel +
  log; keyboard-only (arrows/vi-keys); `?` help, `` ` `` developer debug
  overlay (separate from player-facing information, §43/§49). Display text is
  normalized to CP437 at the render choke point.
- **Testing (§48):** JUnit 5, 21 tests covering seed determinism, spirit
  distribution, ownership/history, longevity secrecy+expiry, context-dependent
  breaking meanings, validator rejections, shaman weather acceptance, LOD
  growth, abstract-war reflection, crafting, save/load, character-death
  persistence. Tests avoid asserting undecided mechanics as permanent rules
  where avoidable; provisional thresholds are labeled as such in code.

---

# Audit Correction (2026-12-13, later the same day)

After creator playtesting, an audit (`AUDIT.md`) found that parts of the
development log above — and the initial completion report — overstated the
implementation. Corrections now in effect:

- The "rule-based interpreter" is **keyword matching, not semantic
  Interpretation** (§20). No model judgment has been verified yet.
- **§14 payment is now verified as actually applied** (costs applied and
  effect-checked before gains validate), not merely proposed.
- **§12 LOD is now behavioral** in the tick loop (ACTIVE full / PERSISTENT
  expiry+growth only / ABSTRACT no per-entity sim with age-based catch-up).
- **Familiarity (§16):** INTIMATE now requires years of firsthand knowledge.
- **Breaking (§39)** is capability-gated (cannot / damage / break).
- "Crafting" is **joining only** with coherence rules; real crafting (§35)
  remains future work. Contracts have recorded text/signers but no
  consequences. Player-facing text no longer states design philosophy or
  internal meanings.
- `AUDIT.md` is the accurate implemented/partial/broken/unimplemented
  assessment and the prioritized repair plan. Trust it over earlier summaries.
