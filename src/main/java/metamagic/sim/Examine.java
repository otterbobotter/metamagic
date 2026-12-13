package metamagic.sim;

import metamagic.entity.Entity;
import metamagic.entity.EntityId;
import metamagic.entity.Tags;
import metamagic.entity.components.ActorComponent;
import metamagic.entity.components.ItemComponent;
import metamagic.entity.components.MatterComponent;
import metamagic.entity.components.PlantComponent;
import metamagic.entity.components.SpiritComponent;
import metamagic.foundation.SovereigntySource;
import metamagic.world.World;

import java.util.List;
import java.util.Map;

/**
 * Ordinary examination (§41): what a person standing there can perceive, in prose.
 * Template descriptions lead; then only observable features, each as its own
 * sentence. Internal tags are never listed. Hidden metaphysics (expiry, bound
 * spirits as such, other people's claims) are withheld — what shows instead is
 * the observable phenomenon.
 */
public final class Examine {
    private Examine() {}

    /** Observable features worth a sentence, in fixed order. Anything not listed is simply not mentioned. */
    private static final List<Map.Entry<String, String>> FEATURE_SENTENCES = List.of(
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
        ActorComponent actor = target.getComponent(ActorComponent.class);
        if (actor != null && !actor.isAnimal()) {
            if (targetId.equals(observerId)) return "You look yourself over.";
            return target.name() + " is here.";
        }
        MatterComponent matter = target.getComponent(MatterComponent.class);
        if (matter != null && matter.hasTag(Tags.EXPIRED))
            return "Only the remains of " + target.name() + " are left.";
        ItemComponent item = target.getComponent(ItemComponent.class);
        String description = item == null || item.observableDescription().isBlank()
                ? target.name() : item.observableDescription();
        if (actor != null) return ensureSentence(description);
        if (target.hasComponent(SpiritComponent.class)) return ensureSentence(description);
        if (matter != null && matter.hasTag(Tags.BROKEN))
            description = "The " + target.name() + " lies in pieces.";
        else if (matter != null && matter.hasTag(Tags.WRITTEN) && !matter.hasTag(Tags.BOOK))
            description = "A sheet of paper.";
        StringBuilder sb = new StringBuilder(ensureSentence(description));
        if (matter != null) {
            sb.append(' ').append(massSentence(matter.massKg()));
            for (Map.Entry<String, String> feature : FEATURE_SENTENCES) {
                if (matter.hasTag(feature.getKey())) {
                    sb.append(' ').append(feature.getValue());
                }
            }
        }

        PlantComponent plant = target.getComponent(PlantComponent.class);
        if (plant != null) {
            if (!plant.rooted()) sb.append(" Its roots are bare.");
            else sb.append(switch (plant.growthStage()) {
                case 0 -> " Its roots are in the soil.";
                case 1 -> " It is growing steadily.";
                default -> " It stands established.";
            });
        }

        boolean yours = world.claimsOver(targetId).stream()
                .anyMatch(c -> c.holderId().equals(observerId) && c.source() == SovereigntySource.DIRECT_OWNERSHIP);
        if (yours) sb.append(" It is yours.");

        ActorComponent observerActor = world.entity(observerId)
                .map(e -> e.getComponent(ActorComponent.class)).orElse(null);
        if (observerActor != null && observerActor.holds(targetId)) sb.append(" You are holding it.");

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
