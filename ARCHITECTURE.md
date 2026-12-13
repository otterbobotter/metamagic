# Metamagic — Architecture (v0.1 base)

Companion to `notes.md` (the design document; the authority on *what* the game
is). This file records how the code is organized and which delegated
implementation decisions have been locked in. Nothing here silently promotes
an undecided mechanic in `notes.md` into a law — provisional choices are
marked **[provisional]**.

## Running

```bash
./mvnw test                                      # automated tests
./mvnw exec:java                                 # GUI (new random-seed world)
./mvnw exec:java -Dexec.args="--seed 42"         # GUI, specific seed
./mvnw exec:java -Dexec.args="--smoke --seed 42" # headless scripted session
./mvnw exec:java -Dexec.args="--load metamagic-save.dat"
```

Requires a JDK ≥ 21 (the build targets release 21). Maven is provided by the
Wrapper (`mvnw`, Maven 3.9.11) — no system install needed. Runtime has **no
external dependencies**: AsciiPanel is vendored under `third_party/asciipanel`
(MIT, pinned upstream commit `1dda637`; see its `PROVENANCE.md`).

**Controls:** arrows / `hjkl` (+ `yubn` diagonals) move · `i` pack · `x` examine nearby
(repeat cycles) · `,` take · `d` drop · `s` speak · `w` write (hold paper/a book)
· `r` read · `B` break · `c` combine two held things · `p` plant a held sapling ·
`.` short wait · Space enter duration · `Ctrl+S` save · `` ` `` debug overlay · `?` help.
Doors/stairs are walked onto. Walking off a local map's edge travels to the
neighbouring region cell.

## Layers

```
metamagic.ui.GameUI          Swing + AsciiPanel 80x40. Renders + forwards keys only.
metamagic.sim                Simulation (clock, events, LOD), Turns (timed actions), Actions (effects),
                             Examine (observable descriptions). No UI dependencies.
metamagic.magic              Interpretation seam: requests, rule-based interpreter,
                             optional LLM interpreter, laws validator, service.
metamagic.foundation         Foundations ops (ownership, longevity, breaking, binding),
                             Connection/Sovereignty/Knowledge records, Familiarity.
metamagic.world              World (registry+graphs+clock, serializable), Region/RegionCell
                             (abstract overworld), LocalMap/Terrain, WorldGenerator.
metamagic.entity(.components) Entity = id + name + components + history. Bags of components.
metamagic.persistence        FileWorldStore (provisional save format).
metamagic.core.Time          World.seconds() tracks elapsed seconds. World.now() returns complete minutes for existing dates.
```

The simulation never imports the UI; `Main --smoke` drives the whole game
headless, which is how the base is verified.

## Entities & components (§10)

Players, NPCs, spirits, chairs and trees are all `Entity`s. Capabilities are
components (`MatterComponent`, `LongevityComponent`, `PositionComponent`,
`ActorComponent`, `ItemComponent`, `SpiritComponent`, `AutonomousComponent`,
`PlantComponent`, `WritingComponent`, `TransitionComponent`). Example from
§10: binding a spirit to a rock adds `SpiritComponent` (to the spirit entity),
`AutonomousComponent` + tags (to the rock) and Connections — the rock stays a
rock, now able to wander off on its own. Add a capability = add a component +
teach `Simulation` what it does per tick.

**Foundations mapping (§13):**

| Foundation | Representation in code |
|---|---|
| Matter | `MatterComponent`: `massKg` + tag set (`entity.Tags`, ~45 starting tags of the ~200 envisioned) |
| Information | `KnowledgeEntry` list in World (observer → subject, kind FIRSTHAND/OBSERVED/READ/WAS_TOLD/…, detail). `Foundations.familiarityOf` derives a qualitative `Familiarity` (NONE→INTIMATE) — no raw number |
| Connection | `Connection` records in World graph (kind, qualitative `Strength`, timestamps, notes) |
| Longevity | `LongevityComponent`: absolute expiry tick, hidden from `Examine`; expiry transforms the entity into a remnant (history kept, connections weakened), never deletes it |
| Sovereignty | `SovereigntyClaim` list (holder, target, source incl. direct-vs-institutional, strength). Multiple holders allowed (§19) |
| Interpretation | `InterpretationRecord` history + live `Interpretation` objects from interpreters (§20) |

## World generation (§9, §11, §31)

Seeded, two-phase:

1. **Overworld (abstract):** 48×32 `RegionCell`s from value-noise elevation/
   moisture, a carved downhill river, one settlement near water, a west road,
   and *histories* placed on the map (a regenerating-after-fire forest, an old
   battlefield). Spirit affinities derive from terrain+history.
2. **Local maps (deferred):** a 56×36 detailed map is generated for a cell only
   when approached (`WorldGenerator.generateLocalMap`), reseeding the RNG from
   (seed, cell) so contents don't depend on visit order. Settlements get a
   plaza, well, houses with **separate interior maps** (one two-storey house
   proves multi-floor transition), street villagers, books teaching magic
   through text (§27), and a guardian spirit. Wilderness cells get trees,
   animals (spawned away from settlements), saplings, battlefield remnants,
   and spirits gathered at affinity-matching tiles.

## Simulation & LOD (§7, §12)

The UI submits player actions to `Turns`. `Durations` supplies provisional
seconds, character rates and autonomous intervals. `Actions` is the lower-level
effect layer. Calling its methods directly bypasses turn timing. Long work
pauses at checkpoints. The pending callback stays in memory and the UI
requires completion or interruption before saving. Attack and ritual timing
can be exercised with callbacks. Neither has a playable action yet.

`Simulation.advance(seconds)` jumps between due events, breaking ties by
expiry, growth, autonomous actions in entity ID order, weather and region.
The player effect resolves after events at the same instant. Committed
attempts can fail and still spend time. Nearby autonomous movement uses
periodic deadlines on the same clock, with optional individual intervals.
Inactive maps accrue no movement backlog. Growth uses elapsed minutes.
Short advances inside a minute use the map index. Crossing a minute scans
the registry once per advance to find persistent entities. Existing saved
dates keep their original minute units. `tick()` advances one simulated
minute for older scenarios. No Swing timer drives the world.

- **ACTIVE** (player's current map): full simulation — expiry, growth
  (**[provisional]** thresholds 150/1500 ticks), autonomous NPCs/animals
  wander, spirits drift toward affinity terrain, spirit-haunted objects stir,
  weather evolves, war damage is reflected in a returned-to settlement.
- **PERSISTENT** (player-touched, anywhere): expiry + growth only — no
  movement or behavior. The planted tree keeps growing (§12); the remembered
  villager stands still.
- **ABSTRACT** (everything else): no per-entity simulation. Age-based systems
  catch up in one step when an entity becomes active/persistent again
  (growth stage and expiry are computed from timestamps). Meanwhile region
  statistics evolve every 50 ticks: settlement populations drift; rare wars
  start and end, are recorded in cell history, and queue as *news* the player
  later hears. Detailed consequences (rubble) materialize when visited.

## Ordinary actions (§39) — no spell menu

`sim.Actions`: move (with transitions + edge travel), pick up / drop,
examine, read, write, speak, break (capability-tiered: cannot / damage /
break, by material resistance vs. held implements — `sim.Breaking`), combine
(**joining only**, not full crafting: coherent joins — shared material,
tool-work, or filling — keep ingredient materials + `crafted`, 95% mass,
min expiry, ingredient history; incoherent joins are refused).

`Examine` shows only the observable (§41): no hidden tags, no expiry, no
other people's claims, no "a spirit lives in this". Examination records observations separately (§16). The `` ` `` debug overlay (developers only, §49)
shows the hidden state.

## Physical state (Pass B)

Damage is reversible in principle, though no repair action is implemented.
The provisional resistance reduction applies once. Structural failure and
expiry use `Foundations.retire` to remove former functions and claims.
The same entity retains mass, material, history and weakened relationships.
Debris can be moved but cannot be used, joined or broken again.
`World.location` resolves a held object's carrier without adding another
map index entry. Loss of a host releases its occupants at that location.
A spirit released during an advance can take its next turn within that advance.

Drop ends possession without transferring ownership. A joined item has a
creation claim and ingredient IDs. `World.historyOf` includes archived
histories of removed ingredients. Repeated identical knowledge is deduplicated.
The provisional intimacy heuristic needs old direct experience and a sustained
link. The knowledge record alone does not capture every nuance of familiarity.

`PlantComponent` tracks time out of soil separately from Longevity.
Picking up a sapling pauses growth until planting. Growth resumes from the
previous stage. Grounded plants update by elapsed minutes, including off-map.

## Persistence (§47) **[provisional format]**

`FileWorldStore` serializes the whole `World` (Java serialization): entities,
histories, connections, claims, knowledge, maps, region, clock, interpretations.
Save with `Ctrl+S` → `metamagic-save.dat`; load with `--load`. This format is
**version-fragile by design for now**; replace with a versioned format before
worlds must survive across releases. World state is independent of characters:
a dead character leaves belongings on the ground. Shift+N starts a new character in the settlement after death.

## Known limitations / natural next experiments

- Overworld is travelled cell-to-cell through detailed maps; a zoomed-out
  overworld view doesn't exist yet.
- Abstract wars are rare by tuning (1/2500 per abstract tick per settlement);
  the reflection mechanism is proven by test, the pacing is not tuned.
- NPC life is wander-only; no professions, dialogue trees, or needs yet (§33 open).
- Trees are entities; forests don't spread. Weather has no effects beyond label.
- Contract magic: writing/parsing/signing exists, consequences don't (§2 undecided).
- Inventory: unbounded held-set (§42 undecided — marked provisional in ActorComponent).
