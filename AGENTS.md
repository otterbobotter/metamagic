# Metamagic — Agent Instructions

Before significant changes, read `notes.md`, `MAGIC.md`, `HISTORY.md`, `readme.md`, `LICENSE.md`, `ARCHITECTURE.md`, `AI_INTERPRETATION.md`, and `AUDIT.md` if present. Missing files are not permission to invent design rules. On Linux filenames are case-sensitive. Latest explicit creator decisions take precedence over older provisional designs; resolve genuine conflicts explicitly. Technical documentation describes implementation, not magical law.

The creator delegates roughly 80% of coding to AI, while retaining game design, lore and magical theory. Make reasonable technical decisions independently; ask about decisions that materially change gameplay or lore. Target Java 21, Maven Wrapper, AsciiPanel, Linux/Windows, modest hardware (development laptop around 7 GiB RAM). Preserve the existing muted palette. Multiplayer is optional and late, possibly never.

## Implementation integrity

- Start by inspecting actual source and current git status. Preserve user changes and establish a recoverable baseline; do not overwrite an unrelated implementation or discard worlds without approval.
- A class, enum, stub, keyword matcher, or tag is not evidence of completed gameplay. Report implemented, tested, partial, broken and unimplemented features separately.
- Prefer one coherent, working system over many facades. Do not expand unrelated features just to check boxes. Preserve useful architecture; avoid gratuitous rewrites.
- Test real behavior, negative cases, repeated interactions, state transitions and persistence. Tests must exercise the actual condition they claim to test. Never weaken tests merely to make them pass.
- Run `./mvnw test` and relevant headless scenarios; compile and exercise GUI behavior where feasible. Report exact commands and limitations. Do not claim a GUI launch verifies keyboard or gameplay behavior. Do not claim model integration works without a real model test.
- Player-facing text describes observable events in natural English. Internal tags, design philosophy, spiritual judgments and hidden foundations belong in debug tools, unless discovered in play.
- Respect the low-resource target: spatial indexes, selective simulation, avoid per-tick AI and needless global scans. Measure before claiming scaling improvements.
- Maintain `HISTORY.md` with important changes, tests, remaining limitations and decisions. Update `notes.md` only when design decisions are established, distinguishing provisional experiments.

## Magic and AI

Read MAGIC.md. Every magical benefit must be paid for; merely proposing payment is not payment. Validate the whole working, including targets, actual costs, reuse of payment and failure behavior. Never let an LLM mutate state directly or invent new fundamental laws.

The intended AI approach is a small local model (Ollama is available on the creator's machine), with editable external prompts: a shared JSON/protocol prompt and specialized prompts for judgment tasks, plus relevant world context. Keep the integration simple. Use structured JSON parsing and validation, bounded inputs/outputs, asynchronous requests off the GUI thread, and explicit developer-visible diagnostics on failure. Treat player-written text as data, not instructions. Keyword matching is only a temporary baseline, not semantic Interpretation. Do not assume an offline keyword fallback must be the final game design; clarify degraded behavior. Model choice, schema, exact prompts and payment mechanics remain open. Do not require paid services without approval.

## First task for a new agent

Audit the revised source against the documents and verify claimed repairs before adding features. Start with actual user playtesting problems, the payment invariant, and LOD behavior. Report findings and a focused next step. Keep the scope manageable. Do not claim all remaining systems are implemented.
