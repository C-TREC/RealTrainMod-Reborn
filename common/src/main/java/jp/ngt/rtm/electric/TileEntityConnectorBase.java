/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.electric;

import com.anatawa12.fixRtm.rtm.electric.TileEntityConnectorBaseKt;
import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.cfg.ConnectorConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetConnector;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.CrashReportCategory;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

@SuppressWarnings({"rawtypes", "unchecked"})
public abstract class TileEntityConnectorBase extends TileEntityElectricalWiring implements IResourceSelector {
    private ResourceState<ModelSetConnector> state = new ResourceState<>(this.getSubType(), this);
    private Vec3 wirePos = Vec3.ZERO;
    /**
     * モデルの更新確認用
     * the config the wire end was worked out from (1.12 kept the model name). A set changes under the same name:
     * before the server's packs are loaded (server packs, or a model this client lacks) the name gives fixRTM's missing
     * model set, which is not a dummy set and has the default wire position; after a pack reload the set is new. With the
     * name the wire end kept the missing model's position until the insulator was changed by hand.
     */
    private Object wireConfig;

    public TileEntityConnectorBase(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.getResourceState().readFromNBT(nbt.getCompound("State"));
        // KaizPatchX behavior (consistent with placeable transform order): KaizPatchX recomputes the
        // wire end after every NBT read (readFromNBT -> setModelName drops the model set -> getModelSet ->
        // updateWirePos), so a synced yaw / pitch / roll reaches the client's wire end. Here TileEntityPlaceable reads the
        // offset (setOffset -> updateWirePos) before the rotation, so recompute once everything is read.
        if (this.level != null) {
            this.updateWirePos();
        }
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.put("State", this.getResourceState().writeToNBT());
        return nbt;
    }

    @Override
    public void update() {
        super.update();

        this.checkWireUpdate();
    }

    private final void checkWireUpdate() {
        ResourceSet set = this.getResourceState().getResourceSet();
        if (!set.isDummy() && set.getConfig() != this.wireConfig) {
            this.updateWirePos();//Clientで更新するすべがここしかないため
            this.wireConfig = set.getConfig();
        }
    }

    @Override
    public Vec3 getWirePos() {
        return this.wirePos;
    }

    //元はgetModelSet()内で更新
    // KaizPatchX behavior (consistent with placeable transform order):
    //  KaizPatchX TileEntityConnectorBase#updateWirePos: the attachment side rotation, then rotateAroundX(pitch),
    //  rotateAroundY(yaw), rotateAroundZ(roll), then the offset; no scale. (AppleExtended scaled wirePos and rotated
    //  X -> Z -> Y.) Reproduced exactly, including KaizPatchX's differences from its own renderer (RenderElectricalWiring:
    //  S * Rz(roll) * Rx(pitch) * Ry(yaw) * side): NGT Vec3#rotateAroundX / Z turn the opposite way to glRotatef, and
    //  scale is not applied, so the wire end follows the model only for yaw + offset (pitch, roll, scale move it off).
    public void updateWirePos() {
        ConnectorConfig cfg = this.getResourceState().getResourceSet().getConfig();
        Vec3 vec = PooledVec3.create(cfg.wirePos[0], cfg.wirePos[1], cfg.wirePos[2]);
        int meta = this.getBlockMetadata();
        switch (meta) {
            case 0:
                vec = vec.rotateAroundZ(180.0F);
                break;
            case 1:
                break;
            case 2://Z
                vec = vec.rotateAroundX(-90.0F);
                vec = vec.rotateAroundY(180.0F);
                break;
            case 3://Z
                vec = vec.rotateAroundX(-90.0F);
                break;
            case 4://X
                vec = vec.rotateAroundX(-90.0F);
                vec = vec.rotateAroundY(-90.0F);
                break;
            case 5://X
                vec = vec.rotateAroundX(-90.0F);
                vec = vec.rotateAroundY(90.0F);
                break;
        }
        // KaizPatchX behavior (consistent with placeable transform order)
        vec = vec.rotateAroundX(this.getRotationX());// KaizPatchX getRotationPitch
        vec = vec.rotateAroundY(this.getRotation());// KaizPatchX getRotationYaw
        vec = vec.rotateAroundZ(this.getRotationZ());// KaizPatchX getRotationRoll
        vec = vec.add(this.getOffsetX(), this.getOffsetY(), this.getOffsetZ());

        this.wirePos = vec;
    }

    @Override
    public int[] getSelectorPos() {
        return new int[]{this.getX(), this.getY(), this.getZ()};
    }

    @Override
    public boolean closeGui(ResourceState par1) {
        this.updateResourceState();
        return true;
    }

    /** 1.12 TileEntity#shouldRenderInPass */
    @Override
    public boolean shouldRenderInPass(int pass) {
        return pass >= 0;
    }

    /**
     * KaizPatchX behaviour: wires are limited only by the render distance, never culled by the view angle. KaizPatchX
     * commented the 1.12 box out (INFINITE, TileEntityConnector/TileEntityInsulator), so a connector is drawn whenever
     * it is within getMaxRenderDistanceSquared (the renderer is a global renderer). AppleExtended 1.12 used a box of
     * +-32 / +-16 blocks around the connector: a wire span whose owner and box were off screen vanished while the wire
     * was in view.
     */
    @Override
    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        return INFINITE_EXTENT_AABB;
    }

    @Override
    public void updateResourceState() {
        this.updateWirePos();
        this.sendPacket();
        this.markDirty();
        BlockUtil.markBlockForUpdate(this.getWorld(), this.getPos());
    }

    @Override
    public ResourceState<ModelSetConnector> getResourceState() {
        return this.state;
    }

    protected abstract ResourceType getSubType();

    @Override
    public void setOffset(float offsetX, float offsetY, float offsetZ, boolean sync) {
        super.setOffset(offsetX, offsetY, offsetZ, sync);
        if (this.level != null)
            this.updateWirePos();
    }

    @Override
    public void fillCrashReportCategory(CrashReportCategory reportCategory) {
        super.fillCrashReportCategory(reportCategory);
        TileEntityConnectorBaseKt.addInfoToCrashReport(this, reportCategory);
    }
}
