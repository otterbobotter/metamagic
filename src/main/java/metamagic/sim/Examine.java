package metamagic.sim;

import metamagic.entity.Entity;
import metamagic.entity.EntityId;
import metamagic.entity.Tags;
import metamagic.entity.components.ActorComponent;
import metamagic.entity.components.ItemComponent;
import metamagic.entity.components.MatterComponent;
import metamagic.entity.components.PlantComponent;
import metamagic.entity.components.SpiritComponent;
import metamagic.foundation.Foundations;
import metamagic.foundation.KnowledgeEntry;
import metamagic.foundation.SovereigntySource;
import metamagic.world.World;

import java.util.List;
import java.util.Map;

/**
 * Ordinary examination (§41): what a person standing there can perceive, in prose.
 * Template descriptions lead; then only observable features, each as its own
 * sentence. Internal tags are never listed. Hidden metaphysics (expiry, bound
 * spirits as such, other people's claims) are withheld — what shows instead is
 * the observable phenomenon. Firsthand knowledge (§16) enriches, grammatically.
 */
public final class Examine {
    private Examine() {}

    /** Observable features worth a sentence, in fixed order. Anything not listed is simply not mentioned. */
    private static final List<Map.Entry<String, String>> FEATURE_SENTENCES = List.of(
            Map.entry(Tags.BROKEN, "It is broken."),
            Map.entry(Tags.DAMAGED, "It is damaged, but still in one piece."),
            Map.entry(Tags.FLAMMABLE, "It looks like it would catch fire readily."),
            Map.entry(Tags.SHARP, "It has a sharp edge."),
            Map.entry(Tags.WATER_FILLED, "Something sloshes inside it."),
            Map.entry(Tags.LIVING, "It is alive."),
            Map.entry(Tags.WRITTEN, "There is writing on it."),
            Map.entry(Tags.ANIMOUS, "At times it moves when nothing is touching it.")
    );

    public static String describe(World world, EntityId observerId, EntityId targetId) {
        Entity target = world.require(targetId);
        StringBuilder sb = new StringBuilder();
        sb.append(target.name()).append('.');

        ItemComponent item = target.getComponent(ItemComponent.class);
        if (item != null && !item.observableDescription().isBlank()) {
            sb.append(' ').append(ensureSentence(item.observableDescription()));
        }

        MatterComponent matter = target.getComponent(MatterComponent.class);
        if (matter != null) {
            sb.append(' ').append(massSentence(matter.massKg()));
            for (Map.Entry<String, String> feature : FEATURE_SENTENCES) {
                if (matter.hasTag(feature.getKey())) {
                    sb.append(' ').append(feature.getValue());
                }
            }
            if (matter.hasTag(Tags.EXPIRED)) sb.append(" Whatever it was, it is finished now.");
        }

        PlantComponent plant = target.getComponent(PlantComponent.class);
        if (plant != null) {
            sb.append(switch (plant.growthStage()) {
                case 0 -> " It is young and still growing.";
                case 1 -> " It is growing steadily.";
                default -> " It stands established.";
            });
        }

        SpiritComponent spirit = target.getComponent(SpiritComponent.class);
        if (spirit != null && spirit.boundHostId() == null) {
            sb.append(" A spirit is perceptible here, for those who know to look.");
        }

        boolean yours = world.claimsOver(targetId).stream()
                .anyMatch(c -> c.holderId().equals(observerId) && c.source() == SovereigntySource.DIRECT_OWNERSHIP);
        if (yours) sb.append(" It is yours.");

        ActorComponent observerActor = world.entity(observerId)
                .map(e -> e.getComponent(ActorComponent.class)).orElse(null);
        if (observerActor != null && observerActor.holds(targetId)) sb.append(" You are holding it.");

        List<KnowledgeEntry> known = world.knowledgeAbout(observerId, targetId).stream()
                .filter(k -> !k.detail().isBlank()).toList();
        if (!known.isEmpty()) {
            String detail = known.get(known.size() - 1).detail().strip();
            if (detail.endsWith(".")) detail = detail.substring(0, detail.length() - 1);
            sb.append(" You remember: ").append(Character.toLowerCase(detail.charAt(0))).append(detail.substring(1)).append('.');
        }
        if (Foundations.familiarityOf(world, observerId, targetId).ordinal() >= 2) {
            sb.append(" You know this thing well.");
        }
        return sb.toString();
    }

    private static String ensureSentence(String text) {
        String t = text.strip();
        return (t.endsWith(".") || t.endsWith("!") || t.endsWith("?")) ? t : t + ".";
    }

    private static String massSentence(double kg) {
        if (kg <= 0) return "It weighs nothing.";
        if (kg < 0.1) return "It weighs almost nothing.";
        if (kg < 1) return "It is light in the hand.";
        if (kg < 10) return "It weighs a few kilograms.";
        if (kg < 100) return "It is heavy, some tens of kilograms.";
        return "It is extremely heavy.";
    }
}
