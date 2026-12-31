package tw.com.c_trec.rtmr.forge.mixin;

import jp.ngt.rtm.RTMConfig;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.forge.compat.projectred.SignalWire;
import tw.com.c_trec.rtmr.forge.compat.projectred.SignalWireTile;

import java.util.Collection;
import java.util.List;

/** CB Multipart's block entity: a changed ProjectRed signal is saved with the chunk, see {@link tw.com.c_trec.rtmr.forge.compat.projectred.ProjectRedWires}. */
@Pseudo
@Mixin(targets = "codechicken.multipart.block.TileMultipart", remap = false)
public abstract class MultipartTileMixin implements SignalWireTile {
    @Shadow(remap = false)
    public abstract List<?> getPartList();

    @Override
    public List<SignalWire> rtmr$signalWires() {
        return this.getPartList().stream().filter(SignalWire.class::isInstance).map(SignalWire.class::cast).toList();
    }

    /** ProjectRed calls it with the parts whose signal changed */
    @Inject(method = "multiPartChange", at = @At("HEAD"), remap = false)
    private void rtmr$saveChangedSignals(Collection<?> parts, CallbackInfo ci) {
        BlockEntity self = (BlockEntity) (Object) this;
        Level level = self.getLevel();
        if (RTMConfig.projectRedWireFix && level != null && !level.isClientSide) level.blockEntityChanged(self.getBlockPos());
    }
}
