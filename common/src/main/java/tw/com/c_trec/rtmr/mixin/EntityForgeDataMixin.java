package tw.com.c_trec.rtmr.mixin;

import dev.architectury.platform.Platform;
import tw.com.c_trec.rtmr.compat.legacy.ForgeEntityData;
import tw.com.c_trec.rtmr.platform.RtmPlatform;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * port: Forge 1.12 {@code Entity#getEntityData()} (customEntityData), see {@link ForgeEntityData}.
 * Forge wrote it as "ForgeData" when it existed and read it back when the tag had it.
 * <p>
 * On Forge 1.20 the loader still has it ({@code Entity#getPersistentData}, saved / loaded as "ForgeData" by Forge
 * itself): RTM uses that one and stores nothing of its own there, so a second "ForgeData" write never replaces the
 * data other mods keep in it. Only Fabric keeps the compound here.
 */
@Mixin(Entity.class)
public abstract class EntityForgeDataMixin implements ForgeEntityData.Holder {
    @Unique
    private CompoundTag rtm$forgeData;

    @Override
    public CompoundTag rtm$getForgeData() {
        CompoundTag loader = RtmPlatform.loaderEntityData((Entity) (Object) this);
        if (loader != null) {
            return loader;
        }
        if (this.rtm$forgeData == null) {
            this.rtm$forgeData = new CompoundTag();
        }
        return this.rtm$forgeData;
    }

    @Inject(method = "saveWithoutId", at = @At("RETURN"))
    private void rtm$saveForgeData(CompoundTag tag, CallbackInfoReturnable<CompoundTag> cir) {
        if (this.rtm$forgeData != null && !Platform.isForge()) {
            cir.getReturnValue().put("ForgeData", this.rtm$forgeData);
        }
    }

    @Inject(method = "load", at = @At("HEAD"))
    private void rtm$loadForgeData(CompoundTag tag, CallbackInfo ci) {
        if (!Platform.isForge() && tag.contains("ForgeData", Tag.TAG_COMPOUND)) {
            this.rtm$forgeData = tag.getCompound("ForgeData");
        }
    }
}
