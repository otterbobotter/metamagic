# Metamagic — AI Interpretation design

How spirits decide what an action *means*, and where a language model may
help. Authority: `notes.md` §9, §13–14, §20–22, §45, §48–49 and the
"Outstanding High Priority" list. This document is the design thinking for
that open problem; the implementation lives in `metamagic.magic`.

## The problem in one paragraph

Spirits respond to perceived meaning (§20). The same physical act — breaking
a sword — can be surrender, sacrifice, destruction, or liberation depending
on circumstances. Judging that from context (words spoken, objects present,
history of the things involved, who is watching) is exactly the kind of
semantic, open-ended judgment that hand-written rules cover only partially.
But magic must not succeed/fail by dice (§9), must obey the fundamental laws
even when an AI suggests otherwise (§22, §48), and must keep working offline
on modest hardware (§50). So: **rules by default, AI as an optional judge of
meaning, laws enforced by code around both.**

## Flow

```
 ordinary action (speak / write / break / offer / combine ...)
        |
        v
 InterpretationRequest            immutable snapshot: actor, verbatim words,
        |                         physical summary, context tags, involved
        |                         entities, present spirits, offerings,
        |                         deterministic worldSummary text
        v
 Interpreter.interpret()          RuleBasedInterpreter  (default, deterministic, offline)
        |                         LlmInterpreter        (optional, falls back to rules)
        v
 Interpretation                   perceived meanings, per-spirit resonances
        |                         (disposition + note), foundation PROPOSALS
        v
 InterpretationValidator          the fundamental laws as code (§21 backlash,
        |                         §14 lossy conversion, §19 sovereignty basis,
        |                         §22 observer/contradictions) — rejects freely
        v
 InterpretationService.apply()    executes accepted proposals only
        |
        v
 InterpretationRecord + history + debug log    (§20 events are remembered; §49 audit)
```

Two hard rules:

1. **Interpreters propose; they never apply.** Neither the rule engine nor a
   model mutates the world. Proposals are a small closed vocabulary
   (`FoundationProposal.Kind`): sacrifice longevity, consume offering, add tag,
   set weather, bind/release spirit, add connection, transfer sovereignty,
   backlash (on the actor only).
2. **AI is never on the tick path.** Interpretation runs only on meaningful
   player actions (speak/write/break), never per tick, never for idle NPCs.
   An 8-second timeout with rule fallback means the game can't hang on a model.

## The request (what a model would see)

`InterpretationRequest.promptText()` is stable (it's also the cache key and
the debug-log format). It contains: the event kind and verbatim words,
context tags, and a *world summary* generated deterministically from state —
actor and location, weather, involved entities with the actor's familiarity
and last history episode, held offerings, and each present spirit's affinity
and nature description. Nothing is included that the simulation doesn't know;
the model judges, it doesn't invent scene details.

## Validation: how AI decisions are kept lawful

`InterpretationValidator` rejects, with a logged reason:

- **Redirected backlash** — target must be the practitioner (§21).
- **Free gains** — `ADD_TAG`/`SET_WEATHER` need a cost **actually paid** in
  the same interpretation: the service applies validated costs first and
  verifies the effect (a sacrifice measurably shortened a longevity; an
  offering actually left the world). A cost merely *proposed* pays for
  nothing. This is the lossy-conversion safeguard (§14), deliberately *not*
  a conversion table. (An earlier version checked only that a cost was
  proposed — see `AUDIT.md`.)
- **Weather without a weather/water spirit resonating** (§20).
- **Offering consumption without a POSITIVE spirit** (§20 — spirits decide
  whether an offering is worth it, §2 shamanism).
- **Sovereignty transfer without circumstantial basis** (claim, connection,
  or knowledge — §19).
- **Contradictions** — a spirit bound to two hosts; the registry is small
  today and meant to grow as §22 mechanics get designed.
- **No observer** — magical proposals need a present spirit (§22).

Rejected proposals are debug-logged (`REJECTED proposal: …`), which is also
the feedback loop for improving prompts/rules: you can *see* the laws bite.

## Rule-based interpreter (current default)

**This is keyword matching, not semantic Interpretation.** It is a
deterministic baseline that proves the plumbing (requests, validation,
application, records) and covers the most obvious cases. It does not
understand language; do not describe it — or this project — as having
working semantic Interpretation until a model (or much richer rules)
demonstrably judges novel phrasing correctly.

Deterministic keyword/context rules — a floor, not a ceiling:

- **Speech:** desired-outcome keywords map to affinities (rain/storm/wind →
  WEATHER; grow/heal → GROWTH; protect → PROTECTION; burn → FIRE; destroy/
  curse → HATRED; mend/craft → CRAFT). Each present spirit resonates by
  affinity match and offering fitness: fitting tag (e.g. a *container* for a
  weather spirit, food/wood for growth) or substantial mass (≥5 kg) →
  POSITIVE; thin offering → CURIOUS; none → NEUTRAL. A POSITIVE weather
  spirit + rain request proposes consuming an offering and setting rain.
  (All thresholds **[provisional]** experiments, §54.)
- **Breaking:** meaning from context — bound vessel or "liberation" tag →
  liberation. Physical destruction releases occupants independently of the judgment. Spoken surrender → surrender;
  sacrifice context → sacrifice; else destruction (§20). Resonances follow
  the perceived meaning.
- **Writing:** commitment vocabulary (agree/promise/swear/…) marks an
  agreement-in-progress; PROTECTION/HATRED spirits watch curiously. Contract
  *consequences* remain undecided in notes.md — text/signers/witnesses are
  recorded for future interpretation.
- **Backlash:** rules never generate it (manifestations undecided, §21); the
  validator guards the proposal type for when they are designed.

## Optional LLM interpreter

`LlmInterpreter` speaks OpenAI-style chat completions to any compatible
endpoint (hosted API *or* a local server such as Ollama's
`/v1/chat/completions`). Enable via environment:

```bash
export METAMAGIC_AI_ENDPOINT="http://localhost:11434/v1/chat/completions"
export METAMAGIC_AI_API_KEY="..."        # if your endpoint needs one
export METAMAGIC_AI_MODEL="llama3.1"     # sensible default: local-model
./mvnw exec:java
```

Behavior: unconfigured/unreachable/unparseable → rule-based fallback with the
source recorded (`llm-unconfigured-fallback-rules`, `llm-fallback-rules`) in
the world's interpretation history, so saves remember *how* each event was
judged. Parsed output is restricted to the proposal vocabulary and still goes
through the validator. Parsing is intentionally dependency-free (regex over
the instructed JSON); a structured-outputs/proper-JSON step is a future
upgrade once an endpoint is actually chosen.

## Consistency strategy (the open high-priority problem)

An LLM at temperature > 0 will judge similar scenes differently. Mitigations,
in order of value:

1. **Deterministic substrate:** everything after interpretation is code. The
   model influences *meaning and resonance*, never arithmetic.
2. **Cache by prompt:** identical requests (same world summary) can return
   the recorded judgment within a session/world — planned; the prompt text
   is already stable and hashable.
3. **Replay corpus:** debug logs already capture request summaries +
   interpretations + validator verdicts. Exporting them into a regression
   suite ("given this snapshot, meaning must be surrender") turns taste
   disputes into tests. This is the recommended next step before tuning any
   prompt.
4. **Low/zero temperature + pinned model** in configuration; record model id
   alongside the source string in `InterpretationRecord` when enabled.
5. **Human-in-the-loop via debug overlay:** `` ` `` in-game shows proposals,
   rejections, and the debug log — disagreements are visible immediately.

## What AI must never do

- Apply state changes directly, or invent new proposal kinds/laws.
- Roll dice for magical success (§9) — dispositions derive from circumstances.
- Speak for a spirit that isn't present (§22 observer rule, enforced).
- Silently expand its authority: new capabilities = new proposal kinds +
  validator rules + tests, reviewed like any law.
- Be required to play: the game is fully playable rule-based and offline.

## Planned next steps (in order)

1. Exportable debug bundle (requests + interpretations + verdicts) → replay tests.
2. Prompt-keyed cache; record model name in interpretation source.
3. Async evaluation for speech (acknowledge instantly, apply when the
   judgment arrives) once a real endpoint is in use — currently synchronous
   with fallback timeouts.
4. Contract interpretation: chunked long-text handling, signer/witness
   weighting, breach detection against the written text.
5. Spirit memory: dispositions feeding `SpiritComponent.dispositionNote` and
   future per-spirit attitudes, so repeated dealings matter (§17/§20).
