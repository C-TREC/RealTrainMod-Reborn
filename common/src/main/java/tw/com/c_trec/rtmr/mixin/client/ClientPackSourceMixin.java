package tw.com.c_trec.rtmr.mixin.client;

import tw.com.c_trec.rtmr.compat.pack.RTMPackSource;
import net.minecraft.client.resources.ClientPackSource;
import net.minecraft.server.packs.repository.BuiltInPackSource;
import net.minecraft.server.packs.repository.Pack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/** Registers the RTM add-on pack bridge next to the vanilla client packs. */
@Mixin(BuiltInPackSource.class)
public abstract class ClientPackSourceMixin {
    @Inject(method = "loadPacks", at = @At("TAIL"))
    private void rtm$addAddonPacks(Consumer<Pack> consumer, CallbackInfo ci) {
        if ((Object) this instanceof ClientPackSource) {
            RTMPackSource.addTo(consumer);
        }
    }
}
