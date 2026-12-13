package metamagic.sim;

import metamagic.entity.Entity;
import metamagic.entity.EntityId;
import metamagic.entity.components.*;
import metamagic.sim.Actions.Result;
import metamagic.sim.Durations.Kind;
import metamagic.world.World;
import metamagic.foundation.Foundations;

import java.util.Set;
import java.util.function.Supplier;

/** One outstanding player action. The effect is resolved only after the final interval. */
public final class Turns {
    private final Simulation sim;
    private final World world;
    private record Work(Kind kind, EntityId actor, long remaining, Supplier<Result> finish) {}
    private Work pending;

    Turns(Simulation sim) {
        this.sim = sim;
        world = sim.world();
    }

    public long remaining() { return pending == null ? 0 : pending.remaining; }
    public Kind current() { return pending == null ? null : pending.kind; }
    public void interrupt() { pending = null; }

    public Result start(Kind kind, String text, Supplier<Result> finish) {
        return begin(kind, sim.durations().seconds(kind, text), finish);
    }

    private Result begin(Kind kind, long duration, Supplier<Result> finish) {
        if (pending != null) return Result.fail("Finish or stop what you're doing first.");
        if (sim.player() == null || !sim.player().hasComponent(ActorComponent.class))
            return Result.fail("You can no longer act.");
        pending = new Work(kind, sim.player().id(), duration, finish);
        return resume(false);
    }

    public Result resume(boolean finishAll) {
        if (pending == null) return Result.fail("There is nothing to continue.");
        Work work = pending;
        long step = finishAll ? work.remaining : Math.min(work.remaining, sim.durations().get(Kind.CHECKPOINT));
        sim.advance(step);
        pending = null;
        Entity actor = sim.player();
        if (actor == null || !actor.id().equals(work.actor) || !actor.hasComponent(ActorComponent.class))
            return Result.fail("You can no longer continue.");
        if (step == work.remaining) return work.finish.get();
        pending = new Work(work.kind, work.actor, work.remaining - step, work.finish);
        return Result.quiet();
    }

    public Result waitFor(long seconds) {
        if (seconds <= 0 || seconds > 86400) return Result.fail("Wait for one second to one day.");
        return begin(Kind.WAIT, seconds, () -> Result.ok("You wait."));
    }

    public Result move(int dx, int dy) {
        return start(Kind.MOVE, "", () -> {
            var p = sim.player().getComponent(PositionComponent.class);
            String before = p.mapId();
            Result result = Actions.move(world, sim, sim.player().id(), dx, dy);
            if (!before.equals(p.mapId())) sim.catchUpMap(p.mapId());
            return result;
        });
    }

    public Result speak(String words) {
        return start(Kind.SPEAK, words, () -> Actions.speak(world, sim, sim.player().id(), words));
    }

    private boolean available(EntityId id) {
        return Foundations.usable(world, world.entity(id).orElse(null));
    }

    public Result join(EntityId a, EntityId b) {
        if (a.equals(b)) return Result.fail("Choose two different objects.");
        return start(Kind.JOIN, "", () -> available(a) && available(b)
                ? Actions.combine(world, sim.player().id(), a, b)
                : Result.fail("The materials are no longer usable."));
    }

    public Result use(Kind kind, EntityId id, String text) {
        Entity target = world.entity(id).orElse(null);
        if (target == null) return Result.fail("That is gone.");
        if (kind == Kind.READ) {
            var writing = target.getComponent(WritingComponent.class);
            if (writing == null) return Result.fail("There is nothing written there.");
            text = writing.text();
        }
        String words = text;
        return start(kind, words, () -> {
            if (world.entity(id).isEmpty()) return Result.fail("That is gone.");
            if (!available(id) && kind != Kind.DROP && kind != Kind.TAKE && kind != Kind.LOOK)
                return Result.fail("That is no longer usable.");
            EntityId actor = sim.player().id();
            return switch (kind) {
                case TAKE -> Actions.pickUp(world, actor, id);
                case DROP -> Actions.drop(world, actor, id);
                case PLANT -> Actions.plant(world, actor, id);
                case BREAK -> Actions.breakAction(world, sim, actor, id, "", Set.of());
                case READ -> Actions.read(world, actor, id);
                case WRITE -> Actions.write(world, sim, actor, id, words);
                case LOOK -> Actions.examine(world, actor, id);
                default -> throw new IllegalArgumentException("Unsupported object action " + kind);
            };
        });
    }
}
