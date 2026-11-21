package tw.com.c_trec.rtmr.entity.ai;

import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * port: 1.12 {@code net.minecraft.entity.ai.EntityAIBase} names on a 1.20 {@link Goal}, so the RTM AI tasks keep
 * their 1.12 code. canUse = shouldExecute, canContinueToUse = shouldContinueExecuting (1.12 default: shouldExecute),
 * start = startExecuting, stop = resetTask, tick = updateTask, isInterruptable = isInterruptible.
 * <ul>
 *   <li>mutex bits (1.12 setMutexBits): 1 = {@link Goal.Flag#MOVE}, 2 = {@link Goal.Flag#LOOK},
 *       4 = {@link Goal.Flag#JUMP}; two goals conflict when they share a flag, as 1.12 tasks did when their bits
 *       overlapped (the priority / interruptible rules of 1.20 GoalSelector are the 1.12 EntityAITasks ones).</li>
 *   <li>1.12 EntityAITasks called updateTask every tick: {@link #requiresUpdateEveryTick()} is true (1.20 otherwise
 *       ticks a running goal every second tick).</li>
 * </ul>
 */
public abstract class LegacyEntityAIBase extends Goal {
    private int mutexBits;

    /** 1.12 shouldExecute */
    public abstract boolean shouldExecute();

    /** 1.12 shouldContinueExecuting */
    public boolean shouldContinueExecuting() {
        return this.shouldExecute();
    }

    /** 1.12 isInterruptible */
    public boolean isInterruptible() {
        return true;
    }

    /** 1.12 startExecuting */
    public void startExecuting() {
    }

    /** 1.12 resetTask */
    public void resetTask() {
    }

    /** 1.12 updateTask */
    public void updateTask() {
    }

    /** 1.12 setMutexBits */
    public void setMutexBits(int bits) {
        this.mutexBits = bits;
        EnumSet<Goal.Flag> flags = EnumSet.noneOf(Goal.Flag.class);
        if ((bits & 1) != 0) flags.add(Goal.Flag.MOVE);
        if ((bits & 2) != 0) flags.add(Goal.Flag.LOOK);
        if ((bits & 4) != 0) flags.add(Goal.Flag.JUMP);
        this.setFlags(flags);
    }

    /** 1.12 getMutexBits */
    public int getMutexBits() {
        return this.mutexBits;
    }

    @Override
    public final boolean canUse() {
        return this.shouldExecute();
    }

    @Override
    public final boolean canContinueToUse() {
        return this.shouldContinueExecuting();
    }

    @Override
    public final boolean isInterruptable() {
        return this.isInterruptible();
    }

    @Override
    public final void start() {
        this.startExecuting();
    }

    @Override
    public final void stop() {
        this.resetTask();
    }

    @Override
    public final void tick() {
        this.updateTask();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }
}
