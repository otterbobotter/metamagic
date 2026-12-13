# Metamagic

Metamagic is an experimental ASCII-based world simulation written in Java. The project explores how multiple independent magic systems can exist and interact within a shared set of fundamental laws.

## Concept

Magic is not a predefined ability belonging to a player. It is a consequence of actions, circumstances, relationships, and the underlying laws of the world.

Players discover magic through experimentation, observation, books, and other inhabitants of the world.

## Foundations

Reality is governed by six foundations:

| Foundation | Description |
|---|---|
| Matter | Physical composition and properties. |
| Information | Knowledge and truths concerning something. |
| Connection | Relationships between things. |
| Longevity | Duration and persistence. |
| Sovereignty | Ownership and authority. |
| Interpretation | Meaning attributed to things and actions. |

## Fundamental Laws

- Conversion between foundations is imperfect.
- Magical reactions require sufficient foundations.
- Failed magical reactions can produce backlash.
- Properties can be transferred between entities.
- Contradictory connections cannot coexist.
- Acquiring knowledge increases the observer's Information.

## Magic Systems

Individual magic systems operate according to their own rules while remaining subject to the fundamental laws of reality.

Magic systems can interact, overlap, and influence one another. New applications of magic can be discovered without introducing new fundamental laws.

## Player Interaction

Players interact with the world through ordinary actions, such as holding objects, speaking, writing, moving, and breaking things.

These actions may produce magical consequences under appropriate circumstances.

## Technical Details

- **Language:** Java 21
- **Build system:** Maven (Wrapper included: `./mvnw`)
- **Rendering:** AsciiPanel (vendored, MIT — see `third_party/asciipanel/`)
- **Interface:** ASCII, 80 × 40
- **Architecture goal:** Multiplayer support (low priority — see `notes.md` §44)
- **Runtime dependencies:** none

## Running

Requires a JDK 21 or newer. No system Maven install needed.

```bash
./mvnw test                                      # tests
./mvnw compile exec:java                                 # play (new random world)
./mvnw compile exec:java -Dexec.args="--seed 42"         # play a specific seed
./mvnw compile exec:java -Dexec.args="--smoke --seed 42" # headless scripted session
./mvnw compile exec:java -Dexec.args="--load metamagic-save.dat"
```

### Pass B playtest

Run `./mvnw compile exec:java -Dexec.args="--seed 42"`. The clock advances
only when you act. Try three steps, then wait six seconds with `.`.
Open the pack or compose a message and take as long as you need. Submitting
speech or writing and opening a text to read spend simulated time.
Paging, selecting, and cancelling an unsubmitted action are free.

For a longer wait press Space, enter a duration such as `45s`, `5m` or
`2h`, then Enter. The current limit is one day per wait. Long actions
pause after 30 simulated seconds. Space spends another interval, Enter
finishes the remaining work and Esc stops it. Time spent stays spent.
Finish or stop before saving.

To tune the provisional values, edit [durations.properties](durations.properties)
and run `./mvnw compile exec:java -Dexec.args="--durations durations.properties"`.
Omitted entries use defaults. Changes take effect at launch. The old
`--tick-ms` option has been retired.

| Keys | Action |
|---|---|
| Arrows or hjkl, yubn | Walk, including diagonals. Walk onto doors and stairs. Step away and back if you arrive on a doorway. Walk off a map edge to travel. |
| x, then Enter, comma or uppercase B | Cycle nearby objects for free, then examine, take or break the selected one. Escape or move to finish looking. Lowercase b moves diagonally. |
| i | Open the pack. Up/down or k/j scroll through all items. Names wrap in the sidebar. Enter and arrows scroll exceptionally long names there. Use x to examine, d to drop, B to break, p to plant a sapling in soil. |
| c | Open the pack, press c on the first ingredient and c on a different one. Escape cancels. |
| r | Read the examined object, writing underfoot or held writing. Arrows turn pages. |
| s or w | Speak or write. Enter submits and Esc cancels. Writing replaces the previous text on the chosen surface. |
| Ctrl+S | Save to metamagic-save.dat unless a different --save path was given. |
| ? or backtick | Help or developer diagnostics. |
| Shift+N after death | Start another character in the same world, with an empty pack and separate memories. |

For a quick house trip, head northwest to the house with its door at (9,9).
The ground floor has a book, paper and a vessel. The stairs are on the left.
Try going upstairs and back, then walk out and continue south into the street.

#### Try planting on seed 81

Run `./mvnw compile exec:java -Dexec.args="--seed 81"` with the default durations.
From spawn, walk east 29 steps with lowercase L and southeast once with
lowercase N. Pick up the sapling with comma and plant it with `p`.
Walk northwest once with `y` and west four times with `h`. Wait three hours
(Space, `3h`, Enter, Enter), then another 23 hours. Walk east four steps.
The tree southeast of you should now be mature and block that tile.

Carrying and dropping a sapling pause growth. Plant in grass, meadow or
forest. The original lifespan continues even with the roots out of soil.

#### Try breakage

Take a sheet of paper, write on it, then break it with B in the pack.
Check that the pieces can't be written on, read, or broken again. Drop
them and walk over them. A damaged object may still function until it breaks.

**Known limitations.** Joining is still rudimentary. Spirit binding is
available to simulation tests only. The keyword weather experiment can
consume an unintended held item, and the magical payment validator has
known gaps. Carry only the intended offering when trying it. The optional
language model integration remains unverified.

## Status

Early development. What exists: seeded regional world generation (abstract
overworld + deferred detailed local maps + building floors), component-based
entities, the six foundations as data (mass+tags, expiry timestamps,
knowledge/connection/sovereignty records), spirits that gather by affinity
and history, a turn-based clock with three behavioral simulation
levels, persistent worlds that outlive characters, capability-gated ordinary
actions (breaking things you actually could break), and a keyword-based
spirit-resonance baseline with an optional LLM judge behind the same laws
validator. Several systems are honestly partial — contracts have no
consequences yet, "crafting" is only coherent joining, only weather
responds to shamanic requests. See `HISTORY.md` for checkpoint limitations.
`AUDIT.md` records the earlier review. The exact mechanics of
the four traditions are still being designed and tested.

- `notes.md` — the living design document (authority on design decisions)
- `ARCHITECTURE.md` — code organization and locked-in implementation choices
- `AI_INTERPRETATION.md` — how spirit interpretation (rules now, optional AI later) works

Additional design documentation can be found in `notes.md`.

## License

Custom **Metamagic-3302 License** — see `LICENSE.md`. In short: mess with it,
improve it, build substantially different things on it; don't just sell this
project or a superficial reskin of it; third-party material (AsciiPanel) keeps
its own license.

metamagic-3302 is cool


# Project Context

Before making significant changes, read:

- notes.md
- MAGIC.md
- HISTORY.md
- README.md
- LICENSE.md

These documents contain the project's design decisions,
magical theory, development history, and constraints.

The creator has delegated approximately 80% of programming
to AI while retaining control over game design and lore.

Do not invent fundamental magical laws.
Do not mistake placeholders for completed implementations.
Do not prioritize breadth over depth.
Test actual behavior, including failure conditions.

Maintain HISTORY.md with important decisions, implementation
changes, known limitations, and lessons learned so future
agent sessions can continue without losing context.
