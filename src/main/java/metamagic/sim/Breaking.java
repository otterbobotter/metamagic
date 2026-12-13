package metamagic.sim;

import metamagic.entity.Entity;
import metamagic.entity.EntityId;
import metamagic.entity.Tags;
import metamagic.entity.components.ActorComponent;
import metamagic.entity.components.MatterComponent;
import metamagic.entity.components.SpiritComponent;
import metamagic.world.World;
import metamagic.foundation.Foundations;
import metamagic.entity.components.TransitionComponent;

import java.util.ArrayList;
import java.util.List;

/**
 * Whether a breaking attempt can physically work (§39 ordinary actions).
 *
 * <p>This is a deliberately small, deterministic capability model — not a
 * physics simulation. Resistance comes from the target's hardest material
 * plus its bulk; power comes from the actor's body plus the best implement
 * actually held (the target itself never counts). Three honest outcomes:
 * cannot (nothing changes), damage (object marked damaged, remains itself),
 * break (object breaks). Thresholds are **[provisional]** tuning to be
 * playtested, but the gating itself is real: bare hands do not break iron.
 */
public final class Breaking {
    private Breaking() {}

    public enum Outcome { CANNOT, DAMAGE, BREAK }

    public record Assessment(Outcome outcome, int resistance, int power, String message) {}

    public static Assessment assess(World world, EntityId actorId, EntityId targetId) {
        Entity actor = world.require(actorId);
        Entity target = world.require(targetId);

        if (!actor.hasComponent(ActorComponent.class) || target.hasComponent(ActorComponent.class)
                || target.hasComponent(TransitionComponent.class))
            return new Assessment(Outcome.CANNOT, 0, 0, "Choose a loose object.");
        if (!Foundations.usable(world, target))
            return new Assessment(Outcome.CANNOT, 0, 0, "There is nothing left to break.");
        MatterComponent targetMatter = target.getComponent(MatterComponent.class);
        if (target.hasComponent(SpiritComponent.class) && target.getComponent(SpiritComponent.class).boundHostId() == null) {
            return new Assessment(Outcome.CANNOT, 0, 0,
                    "You cannot break apart a spirit. It is not made of anything for hands to grip.");
        }
        if (targetMatter == null) {
            return new Assessment(Outcome.CANNOT, 0, 0, "There is nothing solid there to break.");
        }

        int resistance = resistance(targetMatter);
        int power = power(world, actorId, targetId);
        if (power >= resistance) {
            return new Assessment(Outcome.BREAK, resistance, power, "");
        }
        if (!targetMatter.hasTag(Tags.DAMAGED) && power >= resistance - 2) {
            return new Assessment(Outcome.DAMAGE, resistance, power,
                    "You strike at the " + target.name() + ", but it holds together — damaged, not broken.");
        }
        boolean bareHands = heldBonus(world, actor, targetId) == 0;
        return new Assessment(Outcome.CANNOT, resistance, power,
                (bareHands ? "Your bare hands cannot break the " : "You cannot break the ")
                        + target.name() + ".");
    }

    static int resistance(MatterComponent matter) {
        int base = 2; // default material
        if (matter.hasTag(Tags.PAPER) || matter.hasTag(Tags.CLOTH)) base = Math.max(base, 0);
        if (matter.hasTag(Tags.LEATHER)) base = Math.max(base, 1);
        if (matter.hasTag(Tags.WOOD) || matter.hasTag(Tags.BONE)) base = Math.max(base, 2);
        if (matter.hasTag(Tags.CERAMIC) || matter.hasTag(Tags.GLASS)) base = Math.max(base, 3);
        if (matter.hasTag(Tags.STONE)) base = Math.max(base, 6);
        if (matter.hasTag(Tags.IRON) || matter.hasTag(Tags.METAL)) base = Math.max(base, 8);
        // paper/cloth-only things should be easy even though default is 2:
        if (matter.tags().stream().allMatch(t -> t.equals(Tags.PAPER) || t.equals(Tags.CLOTH)
                || t.equals(Tags.FLAMMABLE) || t.equals(Tags.BREAKABLE) || t.equals(Tags.WRITTEN)
                || t.equals(Tags.BOOK) || t.equals(Tags.LIGHT))) {
            base = 0;
        }
        double mass = matter.massKg();
        if (mass >= 100) base += 3;
        else if (mass >= 25) base += 2;
        else if (mass >= 10) base += 1;
        if (matter.hasTag(Tags.DAMAGED)) base = Math.max(0, base - 2); // provisional structural weakening
        return base;
    }

    static int power(World world, EntityId actorId, EntityId targetId) {
        Entity actor = world.require(actorId);
        MatterComponent matter = actor.getComponent(MatterComponent.class);
        double mass = matter == null ? 0 : matter.massKg();
        int base = mass >= 40 ? 3 : mass >= 15 ? 2 : 1;
        return base + heldBonus(world, actor, targetId);
    }

    static int heldBonus(World world, Entity actor, EntityId excludeTargetId) {
        ActorComponent ac = actor.getComponent(ActorComponent.class);
        if (ac == null) return 0;
        List<Integer> bonuses = new ArrayList<>();
        for (EntityId heldId : ac.heldIds()) {
            if (heldId.equals(excludeTargetId)) continue; // the victim is not its own tool
            Entity held = world.entity(heldId).orElse(null);
            if (!Foundations.usable(world, held)) continue;
            MatterComponent m = held.getComponent(MatterComponent.class);
            if (m == null) continue;
            int b = 0;
            if (m.hasTag(Tags.WEAPON)) b = Math.max(b, 3);
            if (m.hasTag(Tags.STONE)) b = Math.max(b, 3); // a heavy rock in the hand
            if (m.hasTag(Tags.TOOL)) b = Math.max(b, 2);
            if (m.hasTag(Tags.SHARP)) b = Math.max(b, 1);
            if (b > 0) bonuses.add(b);
        }
        if (bonuses.isEmpty()) return 0;
        bonuses.sort(java.util.Comparator.reverseOrder());
        int bonus = bonuses.get(0);
        if (bonuses.size() > 1) bonus += 1; // a second useful implement helps a little
        return bonus;
    }

    /** Physical description of a successful break, by material. Describes the world; nothing else. */
    public static String breakDescription(Entity target) {
        MatterComponent m = target.getComponent(MatterComponent.class);
        if (m == null) return "It breaks apart.";
        if (m.hasTag(Tags.WOOD)) return "The wood splinters and gives way.";
        if (m.hasTag(Tags.IRON) || m.hasTag(Tags.METAL) || m.hasTag(Tags.WEAPON)) return "It snaps with a ringing crack.";
        if (m.hasTag(Tags.STONE) || m.hasTag(Tags.CERAMIC) || m.hasTag(Tags.GLASS)) return "It shatters.";
        if (m.hasTag(Tags.PAPER) || m.hasTag(Tags.CLOTH)) return "It tears apart.";
        return "It breaks apart.";
    }
}
