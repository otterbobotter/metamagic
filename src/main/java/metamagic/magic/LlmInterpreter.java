package metamagic.magic;

import metamagic.entity.EntityId;
import metamagic.world.World;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Optional language-model interpreter (§20/§45: AI where semantic judgment is
 * genuinely hard; experimental, never the only path). Speaks the OpenAI-style
 * chat-completions shape to a configurable endpoint — a hosted API or a local
 * model server (e.g. Ollama's OpenAI-compatible endpoint) both work.
 *
 * <p>Safety properties (see docs/AI_INTERPRETATION.md):
 * <ul>
 *   <li>Unconfigured or unreachable ⇒ falls back to {@link RuleBasedInterpreter}; the game never blocks on AI.</li>
 *   <li>Model output is parsed into <em>proposals only</em> and still passes {@link InterpretationValidator}.</li>
 *   <li>Requests have hard timeouts and are produced only on meaningful actions, never per tick.</li>
 *   <li>Every prompt/response pair is debug-logged (§49).</li>
 * </ul>
 * Parsing is intentionally minimal (regex over the instructed JSON) because a
 * full JSON dependency is not justified yet; parse failure ⇒ rule fallback.
 */
public final class LlmInterpreter implements Interpreter {
    private final String endpoint; // nullable = unconfigured
    private final String apiKey;
    private final String model;
    private final Interpreter fallback;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    public LlmInterpreter(String endpoint, String apiKey, String model, Interpreter fallback) {
        this.endpoint = endpoint;
        this.apiKey = apiKey == null ? "" : apiKey;
        this.model = model == null || model.isBlank() ? "local-model" : model;
        this.fallback = fallback;
    }

    public static LlmInterpreter fromEnvironment() {
        return new LlmInterpreter(
                System.getenv("METAMAGIC_AI_ENDPOINT"),
                System.getenv("METAMAGIC_AI_API_KEY"),
                System.getenv("METAMAGIC_AI_MODEL"),
                new RuleBasedInterpreter());
    }

    public boolean isConfigured() { return endpoint != null && !endpoint.isBlank(); }

    @Override
    public Interpretation interpret(InterpretationRequest request, World world) {
        if (!isConfigured()) {
            world.debug("AI unconfigured; rule-based interpretation used");
            return Interpretation.withSource(fallback.interpret(request, world), "llm-unconfigured-fallback-rules");
        }
        try {
            String prompt = request.promptText();
            String body = "{\"model\":\"" + esc(model) + "\",\"messages\":[{\"role\":\"user\",\"content\":\"" + esc(prompt) + "\"}]}";
            HttpRequest http = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> resp = client.send(http, HttpResponse.BodyHandlers.ofString());
            world.debug("AI request to " + endpoint + " -> HTTP " + resp.statusCode());
            if (resp.statusCode() != 200) throw new IllegalStateException("HTTP " + resp.statusCode());
            Interpretation parsed = parse(resp.body(), request, world);
            if (parsed == null) throw new IllegalStateException("unparseable AI response");
            world.debug("AI interpretation: " + parsed.summary());
            return parsed;
        } catch (Exception e) {
            world.debug("AI interpretation failed (" + e.getMessage() + "); rule-based fallback used");
            return Interpretation.withSource(fallback.interpret(request, world), "llm-fallback-rules");
        }
    }

    /** Visible for testing: parse the instructed JSON shape out of a chat-completion response body. */
    static Interpretation parse(String responseBody, InterpretationRequest request, World world) {
        // The model content is JSON-escaped inside the envelope; search the whole body —
        // escaped quotes still contain the substrings we need ("meaning" etc. may be \\\" in raw form,
        // so normalize backslash-quote first).
        String s = responseBody.replace("\\\"", "\"").replace("\\n", "\n");
        List<String> meanings = stringsAfter(s, "\"meaning\"");
        if (meanings.isEmpty()) meanings = stringsAfter(s, "\"meanings\"");
        if (meanings.isEmpty()) {
            // last resort: "meanings":["a","b"]
            Matcher m = Pattern.compile("\"meanings\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(s);
            if (m.find()) meanings = quotedStrings(m.group(1));
        }
        if (meanings.isEmpty()) return null;

        Interpretation.Builder b = new Interpretation.Builder();
        meanings.forEach(b::meaning);
        Matcher rm = Pattern.compile("\"affinity\"\\s*:\\s*\"([A-Z]+)\"[^}]*?\"disposition\"\\s*:\\s*\"([A-Z]+)\"").matcher(s);
        while (rm.find()) {
            SpiritAffinity aff = safeAffinity(rm.group(1));
            if (aff != null) {
                EntityId representative = request.presentSpiritIds().stream()
                        .filter(id -> world.entity(id).map(e -> {
                            var sc = e.getComponent(metamagic.entity.components.SpiritComponent.class);
                            return sc != null && sc.affinity() == aff;
                        }).orElse(false))
                        .findFirst().orElse(null);
                b.resonate(representative, aff, safeDisposition(rm.group(2)), "AI-evaluated resonance");
            }
        }
        Matcher pm = Pattern.compile("\"kind\"\\s*:\\s*\"([A-Z_]+)\"[^}]*?(?:\"detail\"\\s*:\\s*\"([^\"]*)\")?").matcher(s);
        while (pm.find()) {
            try {
                var kind = FoundationProposal.Kind.valueOf(pm.group(1));
                b.propose(new FoundationProposal(kind, request.actorId(),
                        kind == FoundationProposal.Kind.CONSUME_OFFERING && !request.offeringIds().isEmpty() ? request.offeringIds().get(0) : null,
                        null, 0, pm.group(2) == null ? "" : pm.group(2)));
            } catch (IllegalArgumentException ignored) {
                // Model invented a kind: the validator/laws win by dropping it here and debug-logging.
                world.debug("AI proposed unknown proposal kind: " + pm.group(1));
            }
        }
        b.summary("AI interpretation (source=llm); proposals remain subject to validation.");
        return withSource(b.build());
    }

    private static Interpretation withSource(Interpretation base) {
        return Interpretation.withSource(base, "llm");
    }

    private static List<String> stringsAfter(String s, String key) {
        Matcher m = Pattern.compile(Pattern.quote(key) + "\"?\\s*:\\s*\"([^\"]+)\"").matcher(s);
        List<String> out = new ArrayList<>();
        while (m.find()) out.add(m.group(1));
        return out;
    }

    private static List<String> quotedStrings(String s) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("\"([^\"]+)\"").matcher(s);
        while (m.find()) out.add(m.group(1));
        return out;
    }

    private static SpiritAffinity safeAffinity(String s) {
        try { return SpiritAffinity.valueOf(s); } catch (Exception e) { return null; }
    }
    private static Interpretation.Disposition safeDisposition(String s) {
        try { return Interpretation.Disposition.valueOf(s); } catch (Exception e) { return Interpretation.Disposition.NEUTRAL; }
    }
    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }
}
