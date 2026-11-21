package tw.com.c_trec.rtmr.mixin;

import jp.ngt.ngtlib.util.NGTRegHandler;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NGT/RTM items keep the 1.12 translation key {@code "item." + unlocalizedName + ".name"} (see NGTRegHandler). */
@Mixin(Item.class)
public abstract class ItemDescriptionIdMixin {
    @Inject(method = "getDescriptionId()Ljava/lang/String;", at = @At("HEAD"), cancellable = true)
    private void rtm$legacyDescriptionId(CallbackInfoReturnable<String> cir) {
        String name = NGTRegHandler.getUnlocalizedName(this);
        if (name != null) {
            cir.setReturnValue(name + ".name");
        }
    }
}
