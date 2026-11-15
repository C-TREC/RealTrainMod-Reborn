package jp.ngt.rtm.mixin;

import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/**
 * 1.12 NGTLib registered its recipes (RTM workbench recipes, magazine refill) into the vanilla recipe registry; here
 * they are added to the vanilla recipe manager after each data pack load (see
 * {@link jp.ngt.ngtlib.item.craft.RecipeManager#addToVanilla}). Clients get them with the recipe sync packet.
 */
@Mixin(RecipeManager.class)
public abstract class RecipeManagerMixin {
    @Shadow
    private Map<RecipeType<?>, Map<ResourceLocation, RecipeHolder<?>>> recipes;
    @Shadow
    private Map<ResourceLocation, RecipeHolder<?>> byName;

    @SuppressWarnings("unchecked")
    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("TAIL"))
    private void rtm$addLegacyRecipes(Map<ResourceLocation, JsonElement> map, ResourceManager resourceManager, ProfilerFiller profiler, CallbackInfo ci) {
        Map<RecipeType<?>, Map<ResourceLocation, RecipeHolder<?>>>[] r = new Map[]{this.recipes};
        Map<ResourceLocation, RecipeHolder<?>>[] n = new Map[]{this.byName};
        jp.ngt.ngtlib.item.craft.RecipeManager.INSTANCE.addToVanilla(r, n);
        this.recipes = r[0];
        this.byName = n[0];
    }
}
