# Metamagic — Audit (2026-12-13)

Requested by the project creator after playtesting found that the v0.1
completion report overstated what was implemented. This document is the
accurate assessment. `notes.md` remains the design authority; this file
describes the gap between design and code.

Verdict up front: the previous report ("a working simulation base",
"systems implemented and functioning") was misleading. What exists is a
compiling, partially playable skeleton with real foundations underneath —
entity/component model, seeded generation, persistence, tick clock — dressed
in several named-but-shallow systems. A class name was too often treated as
an implementation. The repairs below fix the enumerated defects in the
existing systems; anything marked Partial/Placeholder below stays partial
until a dedicated pass deepens it.

Player-facing text must describe the world, not the design philosophy.
Internal evaluations belong in the debug overlay / debug log unless the
character obtained that information in play (§43). Two previous string
classes violated this and are removed by the repair pass: design-philosophy
log lines, and perceived meanings printed straight to the player.

---

## 1. Assessment by system

### Genuinely implemented (verified by behavior)

| System | Evidence |
|---|---|
| Seeded world generation | Same seed → same overworld + same starting-map contents; different seeds differ (`WorldGeneratorTest`). |
| Component entity model (§10) | Spirit binding adds capabilities via components; no per-kind classes. Behavior-tested. |
| Ownership transfer (§23) | Previous owner loses ownership claim, recipient gains one; other claims and Connections untouched; history appended. Tested. |
| Longevity secrecy + expiry (§18) | Expiry tick never shown by ordinary examination; expiry transforms entity to remnant with history, connections weakened, never deletes. Tested. |
| Independent tick clock (§7) | World advances by timer; player movement does not drive time. |
| Save/load (§47) | Whole-world round-trip preserves entities, histories, clock, settlement. Tested. |
| Character-independent persistence (§5) | Expired character becomes remnant; new character in same world sees prior history. Tested. |
| Building floor transitions (§8) | Doors/stairs are separate maps joined by transitions; round-trip now covered by test (see Repair log). |

### Partially implemented (exists, shallow — do not mistake for done)

| System | What's real | What's missing |
|---|---|---|
| **Simulation LOD (§12)** | Three labels; growth/expiry ran everywhere; autonomous behavior only ran on the player's map. | The tick loop never consulted `lodOf` except debug counting. No behavioral difference between PERSISTENT and ABSTRACT. |
| **Knowledge / Information (§16)** | Entries accumulate (pickup = firsthand, examine = observed, read = read, overheard speech). | `familiarityOf` granted INTIMATE after a single pickup (firsthand + the HELD_BY connection pickup itself creates). |
| **Breaking (§20/§39)** | Any reachable object could be broken; physical tags/history applied. | No capability check whatsoever: bare hands vs. stone well succeeded identically to bare hands vs. wooden chair. Fixed 2% mass shave. |
| **Crafting (§35)** | Two held things could be merged: tags unioned, mass ×0.9, history recorded. | No coherence rules — rock+paper "crafted" as readily as tool+material. It is joining, not crafting. |
| **Spirits (§11/§20)** | Affinity-tagged entities; drift toward matching terrain; resonance dispositions from rules; recorded interpretations. | No memory/attitude between encounters; no behaviors beyond drift; subjugation = bind primitive only. |
| **Shamanism (§2)** | Speak request → affinity match + offering fitness → weather proposal. | Only weather has an effect. Other requests produce resonance text only. This is a keyword baseline, **not** semantic Interpretation (see AI below). |
| **Contracts (§2)** | Writing on paper/books, signers recorded, commitment vocabulary noticed. | No consequences whatsoever. No breach concept. |
| **Weather (§2)** | Per-map weather state evolves; an accepted request can set rain/storm. | No effects (rain does nothing to plants/fire/etc.). No weather tradition mechanics. |
| **NPCs/animals (§11)** | Wander autonomously; hear speech within radius (knowledge entries). | No professions, needs, goals, dialogue, or settlement avoidance after spawn. |
| **Inventory (§42)** | Held-set exists; right panel lists up to 6 held names. | No interface: no way to inspect/drop a chosen item except first-held. Limits undecided (§42) — holding model itself is provisional by design. |
| **Abstract simulation (§12)** | Settlement populations drift; rare wars recorded + news queued; damage reflected on return. | War frequency is a guess (1/2500 per abstract tick); reflected damage is generic rubble. |

### Broken (wrong behavior, not merely shallow)

1. **Validator payment (§14).** `InterpretationValidator` computed
   `hasCost = proposals.anyMatch(isCost)` — a *proposal* of payment, whether
   or not it was ever applied, qualified gains. An expensive-sounding lie
   paid for real weather. This is the most serious defect found: it violates
   the lossy-conversion law the validator exists to enforce.
2. **Familiarity (§16).** One pickup → INTIMATE (see above).
3. **Breaking (§39).** No capability consideration (see Partial).
4. **Pickup reach (UI).** Blocking objects must be stood *adjacent* to
   collect (Actions allowed reach 1), but the `,` key only searched the
   player's own tile — for blocking items, an impossible tile. Softlock-adjacent.
5. **`B` key (UI).** `toLowerCase` dispatch made case `'B'` unreachable,
   while a trailing uppercase check also fired break — pressing `B` moved
   diagonally *and* broke things (§ standards: failure conditions matter).
6. **Entity search.** `World.entitiesAt` scanned the whole registry on every
   call (movement, rendering, AI ticks). No spatial index.
7. **Examine text (§41).** Raw tag dump ("Appears: sharp, crafted, weapon…")
   plus ungrammatical assembly ("It seems a few kilograms"). Tags are
   internal vocabulary, not prose.
8. **Design leakage (player text).** Welcome/log lines and outcome messages
   stated design philosophy and printed internal perceived meanings
   ("It carries the meaning of … perceived as destruction"), and one rule
   summary told the player contract mechanics "are undecided". All removed
   from player-facing text by the repair pass; meanings remain in debug log
   and interpretation records.
9. **Building softlock risk.** Transition arrival tiles were not guaranteed
   free, and multi-floor round-trips had no test. Round-trip behavior is now
   test-covered; arrival-tile freedom is asserted in tests. (No reproducible
   softlock was found in the round-trip test; the risk was untested paths,
   now pinned down.)

### Placeholder (named, not implemented — previously reported too warmly)

- **Semantic Interpretation / LLM judgments.** `RuleBasedInterpreter` is
  keyword matching. Calling Interpretation "implemented" was wrong. The
  LLM adapter is an interface + fallback plumbing with an unproven model
  path; no model judgment has ever been verified to work.
- **Contract magic** consequences; **spirit-subjugation tradition** beyond
  the bind/release primitive; **weather manipulation tradition** beyond one
  rain request; **shamanism** beyond weather.
- **Death metaphysics (§36):** expiry-to-remnant exists; ghosts/spirits-from-death do not.
- **Multiplayer (§44):** not implemented; explicitly low priority in notes.md. Not a defect, but must not be implied.
- **Overworld view:** travel is cell-to-cell through detailed maps; there is
  no playable overworld screen.

### Misleading tests identified

- `plantedTreeKeepsGrowingWhilePlayerElsewhere` — never moved the player;
  proved growth-while-ticking, not persistence-while-absent.
- `lodClassification` — asserted enum labels only; labeled ≠ simulated.
- `speechWithoutResonantSpiritDoesNothingMagical` — depended on seed 24
  spawn contents rather than constructing the condition.
- Several tests asserted the implementation's own formulas (crafting mass
  ×0.9, validator proposal-presence) rather than the design behavior
  (payment actually made; familiarity over time). Passing tests of this
  kind are confirmation, not verification.

---

## 2. Prioritized repair plan

**P0 — correctness of existing systems (this repair pass):**

1. Validator: gains require payment *actually applied* in the same
   interpretation (costs applied and verified first; sacrifice must move
   an expiry, consumption must remove a held offering). Offerings must be
   among what the actor actually holds; sacrifices must target actor /
   offering / involved entities.
2. Familiarity: INTIMATE requires firsthand knowledge held over a year
   plus a direct relationship — a single pickup is FAMILIAR at most.
3. Breaking: deterministic capability tiers (cannot / damage / break) from
   material resistance vs. actor power (body + held implement). Liberation
   of a bound spirit only on actual structural break.
4. LOD made behavioral: ACTIVE = full behavior; PERSISTENT = expiry +
   growth only (no movement); ABSTRACT = no per-entity simulation
   (age-based catch-up on becoming active/persistent). Tests must place
   the player on a *different map* and assert these differences.
5. Examine rewritten as prose (no tag dumps, grammatical), knowledge
   rendered as sentences.
6. Player-text cleanup: no design philosophy, no internal meanings, no
   "undecided mechanics" in dialogue/results. Meanings stay in debug.
7. UI: `B` fires break only; `,` takes the nearest reachable thing within
   reach 1 (including adjacent blockers); `i` inventory overlay (list all
   held, examine/drop by selection within the overlay).
8. Spatial index in World (position index + per-map index), maintained at
   every position/clear/remove; `entitiesAt`/`entitiesOnMap` use it;
   rebuilt after load. No registry scans for position queries.
9. Building transition round-trips (door + two floors) covered by tests
   using real movement actions.
10. Docs corrected: README/ARCHITECTURE/AI doc claims downgraded to match
    this audit (keyword interpreter ≠ semantic Interpretation; crafting =
    joining; LOD/crafting/contracts labeled partial).

**P1 — deepen one system at a time (not in this pass, deliberately):**
crafting as materials+method (needs a materials model, not tag union);
contract consequences; spirit memory/attitudes; NPC goals; weather effects.

**P2 — explicitly undecided in notes.md, untouched:** conversion tables,
tradition mechanics beyond current experiments, ghosts/death (§36),
inventory limits (§42), multiplayer (§44).

## 3. Repair log

All P0 items below were repaired in the existing architecture (no rewrite),
in this pass. Verification: 31 JUnit tests green (was 21; the 10 net-new and
the rewritten tests target the behaviors named), headless smoke passes, GUI
launches without exceptions. GUI *key handling* (B, inventory overlay, comma
pickup) was verified by code inspection against the dispatch path and by
launch, **not** by automated keystroke play — do not read more into that
than it is.

1. **Validator actual payment (§14).** `InterpretationValidator` split into
   `validateCosts` / `validateRest(actualPaymentMade)`;
   `InterpretationService` applies costs first and verifies effect
   (sacrifice shortened a longevity; offering actually consumed; offerings
   must be held by the actor; sacrifices must involve actor/offering/involved
   entities). Tests: `proposedButUnpaidCostDoesNotQualifyAGain`,
   `unpaidOfferingCannotBuyWeatherThroughTheService`,
   `validatorRejectsRedirectedBacklash`.
2. **Familiarity (§16).** INTIMATE now requires firsthand + >1 year +
   direct claim/connection. Tests:
   `pickingUpBuildsFirsthandInformation` (exactly FAMILIAR),
   `intimateFamiliarityRequiresYearsOfFirsthandKnowledge`.
3. **Breaking capability (§39).** New `sim.Breaking`: resistance by hardest
   material + bulk vs. power from body + best held implement (target never
   counts as its own tool). Outcomes: cannot / damage (DAMAGED tag, still
   itself) / break. Liberation only on structural break. Tests:
   `bareHandsCannotBreakIronSword`, `heldRockOnlyDamagesIronSword`,
   `boundSpiritIsFreedOnlyWhenVesselActuallyBreaks`.
4. **LOD behavioral (§12).** Tick loop branches per entity on `lodOf`:
   ACTIVE full, PERSISTENT expiry+growth only, ABSTRACT skipped (age-based
   catch-up on wake). Tests actually move the player to another map:
   `plantedTreeKeepsGrowingWhilePlayerElsewhere` (asserts different map +
   PERSISTENT), `persistentEntitiesDoNotBehaveWhileAway` (position frozen),
   `abstractEntitiesDoNotGrowUntilVisited` (no growth, then catch-up).
5. **Examine prose (§41).** Rewritten: template sentence, mass sentence,
   curated observable feature sentences only (no tag lists), knowledge as a
   grammatical "You remember: …" sentence. Verified in smoke output and
   `longevitySacrifice…StaysHidden` / spirit-binding tests.
6. **Player-text cleanup (§43).** Removed design-philosophy log lines,
   "perceived meaning" outcome lines, and summary leakage from speak/write/
   break results. Meanings remain in interpretation records + debug log.
   Tests assert records carry meanings while messages do not
   (`samePhysicalBreakingDifferentMeaningByCircumstances`,
   `boundSpiritIsFreedOnlyWhenVesselActuallyBreaks`).
7. **UI keys.** Uppercase `B` handled before lowercase vi-dispatch (break
   only; `b` remains down-left). `,` takes nearest takeable thing within
   reach 1 including adjacent blockers. `i` opens a pack overlay listing all
   held items with examine (`1-9`) and drop-selected (`d`). *Verification
   limit stated above applies to this item.*
8. **Spatial index.** `World` maintains position + per-map indexes through
   `placeEntity/moveEntity/clearPosition` (all production call sites migrated;
   transient, rebuilt on load). Test: `spatialIndexTracksEveryMove`.
9. **Building round-trips (§8).** `doorAndStairsRoundTripsDoNotSoftlock`
   walks door→interior→out and stairs up/down with real movement actions
   and asserts free movement afterward. No softlock reproduced; the paths
   are now pinned by test.
10. **Crafting honesty (§35).** Renamed in docs/code to joining: coherence
    rules (shared material / tool-work / filling), materials+form survival,
    refusal leaves ingredients untouched. Test:
    `incoherentJoinIsRefusedAndCoherentJoinKeepsMaterials`. Real crafting
    remains P1, explicitly unimplemented.
11. **Docs corrected.** README, ARCHITECTURE.md, AI_INTERPRETATION.md, and
    the notes.md development log now match this audit (keyword baseline ≠
    semantic Interpretation; LOD/crafting/contracts labeled partial).

Still partial/placeholder after this pass (unchanged, by design — P1/P2):
contract consequences, spirit memory, NPC goals, weather effects, real
crafting, death metaphysics (§36), LLM semantic judgment (unproven),
multiplayer (§44), overworld screen. See §1.
