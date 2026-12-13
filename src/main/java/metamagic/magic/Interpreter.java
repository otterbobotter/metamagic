package metamagic.magic;

import metamagic.world.World;

/**
 * Interprets the meaning of an ordinary action and how spirits respond (§20).
 * This is the designated seam for AI (§45): {@link RuleBasedInterpreter} is the
 * deterministic offline implementation; {@link LlmInterpreter} can delegate
 * subjective judgment to a model. Either way, output is only proposals —
 * {@link InterpretationValidator} enforces the fundamental laws afterwards.
 */
public interface Interpreter {
    Interpretation interpret(InterpretationRequest request, World world);
}
