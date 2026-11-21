package tw.com.c_trec.rtmr.mixin;

import tw.com.c_trec.rtmr.compat.world.convert.LegacyConverter;
import tw.com.c_trec.rtmr.compat.world.convert.LegacyWorld;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.io.File;

/** RTM world conversion of playerdata/*.dat (RTM item stacks, riding) before vanilla's player fixes */
@Mixin(PlayerDataStorage.class)
public abstract class PlayerDataStorageMixin {
    @Shadow
    @Final
    private File playerDir;

    @ModifyArg(method = "load", index = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/datafix/DataFixTypes;updateToCurrentVersion(Lcom/mojang/datafixers/DataFixer;Lnet/minecraft/nbt/CompoundTag;I)Lnet/minecraft/nbt/CompoundTag;"))
    private CompoundTag rtm$convertPlayer(CompoundTag tag) {
        LegacyWorld w = LegacyWorld.forRoot(this.playerDir.toPath().getParent());
        if (w.isLegacy()) LegacyConverter.prePlayer(w, tag);
        return tag;
    }

    /** after vanilla's player fixes: other-mod items whose 1.20.4 id those fixes would have changed */
    @ModifyArg(method = "load", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;load(Lnet/minecraft/nbt/CompoundTag;)V"))
    private CompoundTag rtm$convertPlayerAfterFixes(CompoundTag tag) {
        if (LegacyWorld.forRoot(this.playerDir.toPath().getParent()).isLegacy()) LegacyConverter.postStacks(tag);
        return tag;
    }
}
