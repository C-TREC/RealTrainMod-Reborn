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

package jp.ngt.rtm.block.tileentity;

import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.ResourceType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

@SuppressWarnings("rawtypes")
public class TileEntityLight extends TileEntityMachineBase implements jp.ngt.rtm.modelpack.DataFormProvider {
    public TileEntityLight(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityLight.class), pos, state);
    }

    @Override
    public void update() {
        super.update();
        // 1.12 isBlockIndirectlyGettingPowered(pos) > 0 -> getBestNeighborSignal(pos) > 0
        boolean powered = this.level.getBestNeighborSignal(this.getPos()) > 0;
        if (this.isGettingPower ^ powered) {
            this.isGettingPower = powered;
            // 1.12 relight; the light value itself is the block state property synced after this update (LegacyLight)
            this.level.getChunkSource().getLightEngine().checkBlock(this.getPos());//明るさ更新
        }
    }

    @Override
    public Vec3 getNormal(float x, float y, float z, float pitch, float yaw) {
        if (this.normal == null) {
            this.normal = new Vec3(x, y, z);
            // 1.12: the rotated vector is discarded (Vec3 is immutable), so the normal stays unrotated (kept)
            jp.ngt.rtm.render.MachinePartsRenderer.rotateVec(this.normal,
                    this.getBlockMetadata(), pitch, yaw);
        }
        return this.normal;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        return INFINITE_EXTENT_AABB;
    }

    @Override
    public ResourceType getSubType() {
        return RTMResource.MACHINE_LIGHT;
    }

    // KaizPatchX behavior (user decision 2026-11-11): K TileEntityLight implements DataFormProvider
    @Override
    public jp.ngt.rtm.modelpack.cfg.DataFormConfig getDataFormConfig() {
        return this.getResourceState().getResourceSet().getConfig().customForm;
    }

    @Override
    public String getDataFormPermission() {
        return jp.ngt.rtm.RTMCore.CHANGE_MODEL;
    }
}
