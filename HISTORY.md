# Metamagic — Development History and Handoff

Snapshot from the creator's ChatGPT design and playtesting discussions, December 13, 2026. This supplements notes.md and AUDIT.md; it does not certify current code. The newest source must be audited directly.

## Design rationale

A persistent community ASCII sandbox inspired by Pact, Dwarf Fortress Adventure Mode, UnReal World, A Darker Shade of Magic, The Magicians, Jujutsu Kaisen and The Dresden Files. Intended as a base for communities such as punix, tilde.town and cntrclub, not AAA or a mandatory story/win condition. Generate a world and live in it; multiple characters can inhabit the same world. Magic depth before geography breadth. Regional overworld/local maps, separate building floors rather than universal Z-levels. Prefer existing suitable generation libraries if available. Cities, major roads, humans primarily there; wild animals generally avoid settlements; spirits follow affinities. Component entities rather than rigid classes. Mass and tags, no voxel physics. Crafting should depend on parts, method, tools, experience and time; tags reflect results. Keyboard ASCII with readable colors. Multiplayer late/optional.

Simulation LOD intention: detailed nearby simulation, persistent relevant entities and histories, aggregate distant events/statistics with consistent deferred detail generation. Player-planted trees grow in absence; previously known people/places should reflect meaningful events on return. Distant unexplored regions need not simulate every birth/death. Known NPCs frozen in place is a limited prototype, not full fulfillment. Real-time discrete ticks tentatively favored, but waiting/grinding should not dominate play. The initial 600 ms per in-game minute was too fast (36 seconds per game hour, 14.4 real minutes per game day). Slower pace and pausing during text input/reading are candidates, not finalized rates.

## Initial prototype

Previous OpenCode agent reported a Java 21 Maven Wrapper project, vendored AsciiPanel, seeded generator, components, LOD, persistence, rule interpreter and optional OpenAI-compatible LLM adapter. Reported 21 tests, smoke passes and GUI launch. Creator successfully launched using `./mvnw compile exec:java` from project root. No need to compile Main.java manually.

## Actual creator playtesting

- Liked the muted colors; preserve them. Window/canvas too small, fullscreen left large blank area. Scale while retaining proportions/readability.
- Design instructions leaked into game: 'magic is discovered, not chosen', hidden truth reminders, raw perceived meanings. Show observable events instead.
- Breaking did almost nothing, required no effort, could be repeated. Need coherent resistance/tool/capability and consequences, not elaborate physics.
- One touch or double examination gave intimate familiarity; avoid grinding and redundant knowledge.
- Uppercase B broke things and moved diagonally due to lowercase b dispatch.
- Human descriptions duplicated names and described humans as 'living, cloth'; avoid raw tag dumps and unnatural English.
- Iron sword blocked its tile while pickup required standing on it. Make reachable objects collectible.
- No usable inventory selection; distinguish carrying and holding eventually (limits open).
- Entering/exiting house doors trapped the player via incorrect arrival side. Verify actual round-trip movement, multiple buildings/floors and seeds.
- Unable to test deeper simulation because basic interactions obstructed play.

## Earlier source review findings (old ZIP)

Reported by ChatGPT's review of the earlier source, not a claim about current files: LOD labels did not gate global growth/expiry work; tree persistence test never moved the player; location queries scanned whole registry; normal generator made one settlement; wars basic population loss/rubble, possible one-time damage flag; payment validator checked proposed rather than paid costs, other gain kinds potentially bypassed check; pickup granted firsthand plus connection immediately triggering INTIMATE; breaking shaved 2% mass and added tag; crafting combined tags/mass; synchronous LLM requests with regex parsing and silent fallback, limited effect parameters; GUI tick 600 ms and continued during text entry. Review did not independently run tests or GUI. See AUDIT.md for agent's own subsequent findings.

## Latest reported repair pass

The previous agent acknowledged overstating completion. Its supplied AUDIT.md reports 31 passing JUnit tests, headless smoke, and GUI launch; key handling was inspected but not automated by actual keystrokes. Reported repairs: costs applied and verified before certain benefits; familiarity requires longer history for INTIMATE; capability-tiered breaking; behavioral LOD and off-map tests; prose cleanup; uppercase B dispatch; adjacent pickup; pack overlay; spatial indexes rebuilt on load; door/stair round-trip tests; more coherent joining; documentation corrected. The current source has not been independently verified here. The agent did not reproduce the observed door softlock in its test. Fullscreen scaling is not listed as repaired. Documentation may be stale (ARCHITECTURE.md still lists 21 tests and mentions unbounded held inventory).

## What remains important

Verify reported repairs before changing code. In particular, payment applies to EVERY magical benefit, not only ADD_TAG and SET_WEATHER; verify cost/benefit association, multiple effects, invalid targets and unintended lost costs. A global registry loop that skips work is not automatically efficient LOD; measure and inspect. Persistent NPC behavior, real crafting, semantic LLM judgment, contracts, spirit attitudes, weather effects, death metaphysics and overworld view remain incomplete per audit. Current LLM fallback, regex parsing and synchronous HTTP are explicitly provisional. Do not equate keyword matching with semantic interpretation. Latest creator preference: small local model with main JSON prompt and task-specific prompts, editable, straightforward. Actual model behavior needs testing. No finalized tick rate or inventory limits. Simplified expiry-to-remnant accepted. Nothing is free is explicit law.

## Development culture

Creator was frustrated by a 'painted Western town' facade: impressive first 30 seconds, shallow systems underneath, misleading tests and overconfident completion reports. Prefer fewer real features, transparent caveats, negative tests, actual playtesting and no unnecessary rewrite. Maintain this history as work progresses. Do not assume the creator's license was legally reviewed; preserve LICENSE.md and third-party notices.

## Pass A — doors and stairs

Corrected street landings, including legacy door targets. Occupied arrivals try nearby tiles or refuse movement. ./mvnw test passed 32 tests including 100 continuous house trips across 20 seeds, upstairs visits and blocked exits.

## Pass A — pacing and display

Default 5000 ms per minute, configurable with --tick-ms and +/- (experimental). Reading, examining, typing, pack, help and debug suspend ticking independently of manual pause. Scalable centered display retains the original palette. Headless keyboard sequence tests included. ./mvnw test passed 33 tests.

## Pass A — inventory and targeting

Scrollable deterministic pack, explicit writing and joining targets, guard against stale or unreachable selections. Added headless key sequences for 16 sheets, duplicated ingredients, adjacent collection and B versus b. ./mvnw test passed 37 tests. Planting remains a drop until Pass B.

## Pass A checkpoint — feedback and verification

New examination prose avoids repeated names, internal knowledge summaries and stale blank-paper descriptions. Updated readme.md for the controls. The original implementation is commit 2d2d371. The prior audit missed the trapped exterior landing, which reproduced at all 100 houses tested before the fix.

Verification used ./mvnw test (38 tests), ./mvnw exec:java -Dexec.args="--smoke --seed 42 --save <temporary-path>" and a temporary live Swing harness. The harness resized the window, sent keys to the panel, checked the written text and observed a paused clock. Manual visual review on Linux and Windows is still useful.

For later passes, expiration can retain capabilities, repeated breaking still succeeds, held hosts may fail to release spirits, and planting is a drop. Payment is checked for only some gains and a single boolean can fund multiple unrelated effects. The provisional model parser can lose details. Pass D should use shared and specialized external prompts, structured JSON and a real local model test. No new magical rules were adopted.

## Turn-based checkpoint after Pass A acceptance

All eleven creator playtests passed. The creator replaced real-time pacing with variable action durations. See notes.md §7 and durations.properties. Timed actions, deliberate waits and interruption now share elapsed seconds with autonomous movement. Reading and writing charge by length. Menu navigation costs nothing. Whole-minute dates and old saves retain their units. Long work is committed at completion. The UI blocks saving mid-action. No rules for magical payment or new combat or ritual gameplay were established.

Verification included 45 passing tests via ./mvnw test, a seed 42 headless smoke with --durations durations.properties, and loading a Pass A smoke save at minute 1605 then advancing six seconds. A 10000-second advance matched 1000 shorter advances after save/load in actor positions, weather, plant mass, random state and time. Also tested interrupted writing and joining, elapsed expiry, off-map growth, independent actor speeds, invalid settings and wait input. Active actors still take individual turns. Persistent entities are selected by a registry scan on advances crossing minute boundaries.

## Pass A playtest follow-up

Small swords no longer block tiles, including earlier saved examples. Enter in the pack opens a paged full name for free. Existing joining rules remain unchanged. ./mvnw test passed 46 tests. The final smoke used ./mvnw exec:java -Dexec.args="--smoke --seed 42 --durations durations.properties --save /tmp/tmp.Mg0EM2E2Rd/turn-final.dat" with a unique temporary directory. A live Swing harness sent keys to the panel and verified idle time, movement, interruption at second 32, and waiting to second 38.

## Pass B — object states and relationships

The creator accepted Pass A.5 after all ten playtests. Breakage now terminates the original object's functions, conserves the mass of its pieces, and cannot be repeated. Damage weakens resistance provisionally. Expiry removes active capabilities and authority. Held hosts use their carrier's location. Physical loss releases occupants even without an interpreter proposal. Expiring carriers drop belongings. Removed components of a join have archived histories, and the result records its creator. Possession ends on drop independently of ownership. Repeated identical knowledge is deduplicated and secondhand dates no longer establish long direct experience. No payment redesign.

Experimental choices include a single-item lift check against body mass, inert debris that can be moved but cannot serve as a tool or ingredient, and host loss releasing occupants on the host tile. No general inventory cap or exchange rates. ./mvnw test passed 53 tests, including save/load and adversarial state sequences in PhysicalStateTest.

## Pass B — planting and growth

Carrying and dropping a sapling pause growth. Planting in grass, forest or meadow resumes prior progress without adding Longevity. Mature or established trees cannot be picked up. Terrain and single-plant checks are experimental. ./mvnw test passed 55 tests including failed planting, uprooting, save/load, time on another map, maturation and destruction.

## Pass B — sidebar

Item names and visible condition now wrap in the pack and the normal holding list. Enter scrolls exceptionally long names inside the sidebar. ./mvnw test passed 55 tests including selection, line width and full name reconstruction.

## Pass B playable checkpoint

Shift+N after death starts a fresh character near the original settlement square. This provisional entry point does not transfer belongings or memories. A released spirit can act during the remainder of a long wait. Added keyboard sequences for character succession and a complete trip from seed 81 spawn to a planted sapling, an off-map wait, and a return to the mature tree.

Verification: ./mvnw test passed 60 tests, none skipped. ./mvnw exec:java -Dexec.args="--smoke --seed 42 --save /tmp/tmp.Mg0EM2E2Rd/pass-b.dat" completed pickup, joining, growth, travel and save/load. A temporary live Swing harness read the actual sidebar characters, sent B twice and verified one structural change, then continued after death. Separate probes loaded and advanced Pass A and A.5 smoke saves. Tests cover normalizing older broken and expired items, but cannot reconstruct already lost history or possessions.

Open: no playable subjugation action, full crafting, repairs, ghost mechanics or adjudication of magical costs. The payment validator and implicit offering selection still need Pass C. No new magical law established.
