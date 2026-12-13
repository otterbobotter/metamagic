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
./mvnw exec:java                                 # play (new random world)
./mvnw exec:java -Dexec.args="--seed 42"         # play a specific seed
./mvnw exec:java -Dexec.args="--smoke --seed 42" # headless scripted session
./mvnw exec:java -Dexec.args="--load metamagic-save.dat"
```

**Controls:** arrows / `hjkl` move (walk off a map's edge to travel; walk onto
doors/stairs to change floors) · `x` examine · `,` take · `d` drop · `s` speak ·
`w` write (hold paper or a book) · `r` read · `B` break · `c` combine held
things · `p` plant a sapling · `space` pause · `Ctrl+S` save · `` ` `` debug
overlay · `?` help.

Try: find a weather spirit (faint colored letters drift where their nature
gathers — weather spirits haunt high, rocky, and wet places), hold a clay
vessel as an offering, stand close, and say *"spirits, bring rain"*. What
breaking a thing *means* — surrender, sacrifice, destruction, liberation —
depends on how and why you break it.

## Status

Early development. What exists: seeded regional world generation (abstract
overworld + deferred detailed local maps + building floors), component-based
entities, the six foundations as data (mass+tags, expiry timestamps,
knowledge/connection/sovereignty records), spirits that gather by affinity
and history, an independent world clock with three behavioral simulation
levels, persistent worlds that outlive characters, capability-gated ordinary
actions (breaking things you actually could break), and a keyword-based
spirit-resonance baseline with an optional LLM judge behind the same laws
validator. Several systems are honestly partial — contracts have no
consequences yet, "crafting" is only coherent joining, only weather
responds to shamanic requests. `AUDIT.md` is the accurate system-by-system
assessment; treat any rosier summary with suspicion. The exact mechanics of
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
