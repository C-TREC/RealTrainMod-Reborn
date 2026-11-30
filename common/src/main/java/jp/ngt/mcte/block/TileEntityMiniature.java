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

package jp.ngt.mcte.block;

import jp.ngt.mcte.MCTE;
import jp.ngt.mcte.item.ItemMiniature;
import jp.ngt.mcte.item.ItemMiniature.MiniatureMode;
import jp.ngt.mcte.world.MCTEWorld;
import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyLight;
import jp.ngt.ngtlib.block.NGTObject;
import jp.ngt.ngtlib.block.TileEntityPlaceable;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.GLObject;
import jp.ngt.ngtlib.util.NGTUtil;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

public class TileEntityMiniature extends TileEntityPlaceable implements ITickableTileEntity, LegacyLight.ILightValueTile {
    public NGTObject blocksObject;
    public float scale;
    public float offsetX, offsetY, offsetZ;
    public MiniatureMode mode;
    public byte attachSide;
    private MiniatureBlockState state;
    public final RSPortSet port = new RSPortSet();

    private AABB selectBox;
    private List<AABB> collisionBoxes;

    private MCTEWorld dummyWorld;

    @Environment(EnvType.CLIENT)
    public GLObject[] glLists;

    public TileEntityMiniature(BlockPos pos, BlockState state) {
        super(MCTE.TE_MINIATURE, pos, state);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.blocksObject = ItemMiniature.getNGTObject(nbt);
        this.scale = ItemMiniature.getScale(nbt);
        this.offsetX = nbt.getFloat("OffsetX");
        this.offsetY = nbt.getFloat("OffsetY");
        this.offsetZ = nbt.getFloat("OffsetZ");
        this.mode = MiniatureMode.values()[nbt.getByte("Mode")];
        if (nbt.contains("AttachSide")) {
            this.attachSide = nbt.getByte("AttachSide");
        } else {
            this.attachSide = 1;
        }

        if (nbt.contains("MBState")) {
            this.state = MiniatureBlockState.readFromNBT(nbt.getCompound("MBState"), this);
        } else {
            this.state = MiniatureBlockState.create(this);
            this.state.lightValue = nbt.getByte("LightValue");
        }

        // 1.12: getWorld().checkLight(getPos()) on the client; port: the light property follows getLightValue
        //  (LegacyLight, synced by the server tick)

        this.dummyWorld = null;
        this.updateAABB();
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        ItemMiniature.setScale(this.scale, nbt);
        if (this.blocksObject != null) {
            ItemMiniature.setNGTObject(this.blocksObject, nbt);
        }
        nbt.putFloat("OffsetX", this.offsetX);
        nbt.putFloat("OffsetY", this.offsetY);
        nbt.putFloat("OffsetZ", this.offsetZ);
        nbt.putByte("Mode", (byte) this.mode.id);
        nbt.putByte("AttachSide", this.attachSide);
        nbt.put("MBState", this.state.writeToNBT());
        return nbt;
    }

    @Override
    public void update() {
        if (!this.getWorld().isClientSide) {
            // port: 1.12 NPE when the tile had no NGTObject yet (getDummyWorld() == null); skipped
            if (this.getDummyWorld() == null) {
                return;
            }
            this.getDummyWorld().tick();
            if (this.getDummyWorld().needsSync()) {
                this.sendPacket();
            }
        }
    }

    /** 1.12 BlockMiniature#getLightValue: the MiniatureBlockState light value */
    @Override
    public int getLightValue() {
        return this.getMBState().lightValue;
    }

    public MCTEWorld getDummyWorld() {
        if (this.dummyWorld == null && this.blocksObject != null) {
            BlockPos pos = this.getPos();
            this.dummyWorld = new MCTEWorld(this.getWorld(), this.blocksObject, pos.getX(), pos.getY(), pos.getZ());
        }
        return this.dummyWorld;
    }

    public void setBlockState(NGTObject par1, float par2, float x, float y, float z, MiniatureMode par6) {
        this.blocksObject = par1;
        this.scale = par2;
        this.offsetX = x;
        this.offsetY = y;
        this.offsetZ = z;
        this.mode = par6;
        this.sendPacket();
        this.markDirty();
    }

    /** port: the 1.12 sendPacket (markBlockForUpdate) for MCTEWorld#setBlock (1.12 called getUpdatePacket only) */
    public void sync() {
        this.sendPacket();
    }

    public MiniatureBlockState getMBState() {
        return this.state != null ? this.state : MiniatureBlockState.create(this);
    }

    public void setMBState(MiniatureBlockState par1) {
        this.state = par1;
    }

    /**
     * 1.12: the AABB methods returned new boxes and the results of {@code rotateAABB(aabb)} / {@code aabb.offset(..)}
     * were discarded, so this is the unrotated MiniatureBlockState select box relative to the block centre
     * (kept: BlockMiniature uses it as the 1.12 collision fallback).
     */
    public AABB getSelectBox(int x, int y, int z) {
        if (this.selectBox == null) {
            if (this.state == null) {
                AABB aabb = new AABB(-0.5D, -0.5D, -0.5D, 0.5D, 0.5D, 0.5D);
                aabb.move((double) x + 0.5D, (double) y + 0.5D, (double) z + 0.5D);
                return aabb;
            }

            AABB aabb = this.state.getSelectBox();
            this.rotateAABB(aabb);
            aabb.move((double) x + 0.5D, (double) y + 0.5D, (double) z + 0.5D);
            this.selectBox = aabb;
        }
        return this.selectBox;
    }

    public List<AABB> getCollisionBoxes(int x, int y, int z) {
        if (this.collisionBoxes == null) {
            if (this.state == null) {
                List<AABB> list = new ArrayList<>();
                AABB aabb = new AABB(-0.5D, -0.5D, -0.5D, 0.5D, 0.5D, 0.5D);
                aabb.move((double) x + 0.5D, (double) y + 0.5D, (double) z + 0.5D);
                list.add(aabb);
                return list;
            }

            List<AABB> list = this.state.getCollisionBoxes();
            this.collisionBoxes = new ArrayList<AABB>();
            for (AABB aabb : list) {
                AABB aabb2 = this.rotateAABB(aabb);
                aabb2 = aabb2.move((double) x + 0.5D, (double) y + 0.5D, (double) z + 0.5D);
                this.collisionBoxes.add(aabb2);
            }
        }
        return this.collisionBoxes;
    }

    private AABB rotateAABB(AABB aabb) {
        Vec3 vecMin = new Vec3(aabb.minX, aabb.minY, aabb.minZ);
        Vec3 vecMax = new Vec3(aabb.maxX, aabb.maxY, aabb.maxZ);
        //東西南北方向のみに固定
        float f0 = this.getRotation();
        switch (this.attachSide) {
            case 0:
                break;
            case 1:
                break;
            case 2:
                f0 *= -1.0F;
                break;
            case 3:
                f0 *= -1.0F;
                break;
            case 4:
                f0 *= -1.0F;
                break;
            case 5:
                f0 *= -1.0F;
                break;
        }
        f0 = (float) NGTMath.floor((f0 + 45.0F) / 90.0F) * 90.0F;
        float yaw = NGTMath.toRadians(f0);
        vecMin = vecMin.rotateAroundY(yaw);
        vecMax = vecMax.rotateAroundY(yaw);

        float ro;
        switch (this.attachSide) {
            case 0://yNeg
                ro = NGTMath.toRadians(180.0F);
                vecMin = vecMin.rotateAroundZ(ro);
                vecMax = vecMax.rotateAroundZ(ro);
                break;
            case 1://yPos
                break;
            case 2://z
                ro = NGTMath.toRadians(-90.0F);
                vecMin = vecMin.rotateAroundX(ro);
                vecMax = vecMax.rotateAroundX(ro);
                break;
            case 3://z
                ro = NGTMath.toRadians(90.0F);
                vecMin = vecMin.rotateAroundX(ro);
                vecMax = vecMax.rotateAroundX(ro);
                break;
            case 4://x
                ro = NGTMath.toRadians(90.0F);
                vecMin = vecMin.rotateAroundZ(ro);
                vecMax = vecMax.rotateAroundZ(ro);
                break;
            case 5://x
                ro = NGTMath.toRadians(-90.0F);
                vecMin = vecMin.rotateAroundZ(ro);
                vecMax = vecMax.rotateAroundZ(ro);
                break;
        }

        double minX = vecMin.getX() < vecMax.getX() ? vecMin.getX() : vecMax.getX();
        double minY = vecMin.getY() < vecMax.getY() ? vecMin.getY() : vecMax.getY();
        double minZ = vecMin.getZ() < vecMax.getZ() ? vecMin.getZ() : vecMax.getZ();
        double maxX = vecMin.getX() > vecMax.getX() ? vecMin.getX() : vecMax.getX();
        double maxY = vecMin.getY() > vecMax.getY() ? vecMin.getY() : vecMax.getY();
        double maxZ = vecMin.getZ() > vecMax.getZ() ? vecMin.getZ() : vecMax.getZ();
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    @Override
    public void setRotation(float par1, boolean synch) {
        super.setRotation(par1, synch);
        this.updateAABB();
    }

    @Override
    public float getOffsetX() {
        return this.offsetX;
    }

    @Override
    public float getOffsetY() {
        return this.offsetY;
    }

    @Override
    public float getOffsetZ() {
        return this.offsetZ;
    }

    @Override
    public float getScale() {
        return this.scale;
    }

    @Override
    public void setOffset(float x, float y, float z, boolean sync) {
        this.offsetX = x;
        this.offsetY = y;
        this.offsetZ = z;
        if (sync) {
            this.sendPacket();
            this.markDirty();
        }
    }

    @Override
    public void setScale(float s, boolean sync) {
        if (s > 0.0F) {
            this.scale = s;
        }
        if (sync) {
            this.sendPacket();
            this.markDirty();
        }
    }

    @Override
    public void setRotationXYZS(float x, float y, float z, float s, boolean sync) {
        super.setRotationXYZS(x, y, z, s, false);
        if (s > 0.0F) {
            this.scale = s;
        }
        this.updateAABB();
        if (sync) {
            this.sendPacket();
            this.markDirty();
        }
    }

    /**
     * 当たり判定再生成
     */
    private void updateAABB() {
        this.selectBox = null;
        this.collisionBoxes = null;
    }

    /** 1.12 onChunkUnload / invalidate (client): delete the display lists */
    @Override
    public void setRemoved() {
        super.setRemoved();
        if (this.getWorld() != null && this.getWorld().isClientSide) {
            Client.deleteGLList(this);
        }
    }

    @Override
    public boolean shouldRenderInPass(int pass) {
        return pass >= 0;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public double getMaxRenderDistanceSquared() {
        //return 16384.0D;//128^2
        double d0 = NGTUtil.getChunkLoadDistanceSq() * 0.5D;
        if (this.blocksObject != null) {
            if (d0 < (double) this.blocksObject.xSize) {
                d0 = (double) this.blocksObject.xSize;
            }

            if (d0 < (double) this.blocksObject.ySize) {
                d0 = (double) this.blocksObject.ySize;
            }

            if (d0 < (double) this.blocksObject.zSize) {
                d0 = (double) this.blocksObject.zSize;
            }
        }
        return d0;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        if (this.blocksObject == null) {
            return super.getRenderBoundingBox();
        }

        //回転してる時はoffsetを単純に計算出来ない
        if (this.offsetX != 0.0F || this.offsetY != 0.0F || this.offsetZ != 0.0F
                || this.getRotationX() != 0.0F || this.getRotationZ() != 0.0F) {
            return INFINITE_EXTENT_AABB;
        }

        double sc = (double) this.scale;
        double x0 = (double) this.blocksObject.xSize * sc * 0.5D;
        double y0 = (double) this.blocksObject.ySize * sc;
        double z0 = (double) this.blocksObject.zSize * sc * 0.5D;
        BlockPos pos = this.getPos();
        double px = (double) pos.getX() + 0.5D;
        double py = (double) pos.getY();
        double pz = (double) pos.getZ() + 0.5D;
        return new AABB(px - x0, py, pz - z0, px + x0, py + y0, pz + z0);
    }

    @Environment(EnvType.CLIENT)
    private static final class Client {
        static void deleteGLList(TileEntityMiniature tile) {
            if (tile.glLists != null) {
                GLHelper.deleteGLList(tile.glLists[0]);
                GLHelper.deleteGLList(tile.glLists[1]);
            }
        }
    }
}
