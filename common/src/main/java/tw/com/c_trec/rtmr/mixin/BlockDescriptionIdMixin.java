package tw.com.c_trec.rtmr.mixin;

import jp.ngt.ngtlib.util.NGTRegHandler;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NGT/RTM blocks keep the 1.12 translation key {@code "tile." + unlocalizedName + ".name"} (see NGTRegHandler). */
@Mixin(Block.class)
public abstract class BlockDescriptionIdMixin {
    @Inject(method = "getDescriptionId", at = @At("HEAD"), cancellable = true)
    private void rtm$legacyDescriptionId(CallbackInfoReturnable<String> cir) {
        String name = NGTRegHandler.getUnlocalizedName(this);
        if (name != null) {
            cir.setReturnValue(name + ".name");
        }
    }
}
