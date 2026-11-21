package tw.com.c_trec.rtmr.mixin.client;

import tw.com.c_trec.rtmr.compat.pack.LegacyLang;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;

/** Adds add-on pack .lang entries after the json lang files of the same language (packs override, as in 1.12). */
@Mixin(ClientLanguage.class)
public abstract class ClientLanguageMixin {
    @Inject(method = "appendFrom", at = @At("TAIL"))
    private static void rtm$legacyLang(String code, List<Resource> resources, Map<String, String> out, CallbackInfo ci) {
        out.putAll(LegacyLang.get(code));
    }
}
