package tw.com.c_trec.rtmr.mixin;

import jp.ngt.rtm.block.BlockScaffold;
import tw.com.c_trec.rtmr.util.EntityPerfIndex;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12 RTM conveyors (BlockScaffold / BlockScaffoldStairs with conveyorSpeed != 0): Forge isEntityInsideMaterial /
 * modifyAcceleration inside Entity#handleWaterMovement. Runs after the 1.20 water state update (the same point of the
 * entity tick): pushes the entity and, when a conveyor counted as water, sets the 1.12 in-water state
 * (handleWaterMovement: splash when entering, fallDistance 0, extinguish).
 */
@Mixin(Entity.class)
public abstract class ConveyorEntityMixin {
    @Shadow
    protected boolean wasTouchingWater;

    @Shadow
    protected boolean firstTick;

    @Shadow
    protected abstract void doWaterSplashEffect();

    @Shadow
    public abstract void resetFallDistance();

    @Shadow
    public abstract void clearFire();

    @Inject(method = "updateInWaterStateAndDoWaterCurrentPushing()V", at = @At("RETURN"))
    private void rtm$conveyor(CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        boolean inWater = this.wasTouchingWater;
        boolean conveyor;
        if (EntityPerfIndex.TIME) {
            long t0 = System.nanoTime();
            conveyor = BlockScaffold.handleConveyors(self);
            EntityPerfIndex.CONVEYOR_NS[self.level().isClientSide ? 1 : 0].add(System.nanoTime() - t0);
            EntityPerfIndex.CONVEYOR_CALLS[self.level().isClientSide ? 1 : 0].increment();
        } else {
            conveyor = BlockScaffold.handleConveyors(self);
        }
        if (conveyor) {
            if (!inWater && !this.firstTick) {
                this.doWaterSplashEffect();
            }
            this.resetFallDistance();
            this.wasTouchingWater = true;
            this.clearFire();
        }
    }
}
