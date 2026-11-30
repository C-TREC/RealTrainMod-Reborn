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

import jp.ngt.ngtlib.block.BlockLiquidBase;
import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMFluid;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.util.NGTRegHandler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public class TileEntityConverterCore extends TileEntityConverter {
    private static final int Max_Capacity = 720;
    /** 1.7.10 loop condition: Blocks.air || RTMBlock.liquefiedSteel (1.20: every air block) */
    private static boolean isPourThrough(Block block) {
        return block == Blocks.AIR || block == Blocks.CAVE_AIR || block == Blocks.VOID_AIR || block == RTMFluid.liquefiedSteel;
    }

    private byte direction;
    private int capacity;
    /**
     * 0:empty, 1:pigIron, 2:burning, 3:finish
     */
    private int mode = 0;
    private int count = 0;
    private int prevMode = 0;
    private float pitch = 0.0F;
    public boolean powered = false;
    private boolean prevPowered = false;

    public TileEntityConverterCore(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityConverterCore.class), pos, state);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.direction = nbt.getByte("dir");
        this.capacity = nbt.getInt("capacity");
        this.mode = nbt.getInt("mode");
        this.count = nbt.getInt("count");
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.putByte("dir", this.direction);
        nbt.putInt("capacity", this.capacity);
        nbt.putInt("mode", this.mode);
        nbt.putInt("count", this.count);
        return nbt;
    }

    @Override
    public void update() {
        this.prevPowered = this.powered;
        this.powered = false;
        this.prevMode = this.mode;

        // port addition (RtmSteelmaking): with RTM's steelmaking disabled by an add-on, no pig iron is taken in, no reaction
        if (!this.prevPowered && this.pitch == 0.0F && tw.com.c_trec.rtmr.api.RtmSteelmaking.isEnabled()) {
            int x = this.getX();
            int y = this.getY();
            int z = this.getZ();
            if (BlockUtil.getBlock(this.level, x, y + 1, z) == RTMFluid.liquefiedPigIron) {
                if (this.capacity < Max_Capacity) {
                    int meta = BlockUtil.getMetadata(this.level, x, y + 1, z);
                    this.capacity += meta + 1;
                    if (this.capacity > Max_Capacity) {
                        this.capacity = Max_Capacity;
                    }
                    BlockUtil.setAir(this.level, x, y + 1, z);

                    if (this.capacity > (int) ((float) Max_Capacity * 0.75F)) {
                        this.mode = 1;
                    }
                }
            } else if (this.capacity > 0) {
                if (this.mode == 1) {
                    this.mode = 2;
                } else if (this.mode == 2) {
                    ++this.count;
                    if (this.count > this.capacity * 16)//反応時間
                    {
                        this.mode = 3;
                        this.count = 0;
                    }
                }
            }
        }

        if (this.mode == 0 || this.mode == 3) {
            if (this.prevPowered) {
                this.pitch += 0.5F;
            } else {
                this.pitch -= 0.5F;
            }

            if (this.pitch > 90.0F) {
                this.pitch = 90.0F;
            }
            if (this.pitch < 0.0F) {
                this.pitch = 0.0F;
            }

            if (this.prevPowered && this.pitch > 27.0F) {
                Vec3 vec3 = PooledVec3.create(0.0D, 2.04805D, 2.9275D);
                vec3 = vec3.rotateAroundX(-this.pitch);
                vec3 = vec3.rotateAroundY((float) -this.direction * 90.0F);

                if (this.mode == 3) {
                    if (this.capacity > 0) {
                        --this.capacity;
                    } else {
                        this.mode = 0;
                    }
                }

                int x = this.getX();
                int y = this.getY();
                int z = this.getZ();
                if (this.level.isClientSide) {
                    if (this.mode == 3 && this.capacity > 0) {
                        for (int i = 0; i < 10; ++i) {
                            RandomSource random = this.level.random;
                            double x0 = x + vec3.getX() + 0.5D - 0.25D + random.nextFloat() * 0.5F;
                            double y0 = y + vec3.getY() - 0.25D + random.nextFloat() * 0.5F;
                            double z0 = z + vec3.getZ() + 0.5D - 0.25D + random.nextFloat() * 0.5F;
                            RTMCore.proxy.spawnModParticle(this.level, x0, y0, z0, 0.0D, -0.125D, 0.0D);
                        }
                    }
                } else {
                    if (this.mode == 3 && this.capacity > 0) {
                        int x1 = NGTMath.floor(x + vec3.getX() + 0.5D);
                        int y1 = NGTMath.floor(y + vec3.getY());
                        int z1 = NGTMath.floor(z + vec3.getZ() + 0.5D);
                        // port (user decision 2026-11-13: fix): 1.12 decremented y instead of y1 in this loop (server hang
                        // as soon as the spout was over air, so 1.12 never poured); KaizPatchX 1.7.10 lowers the pour
                        // point (y1) to the first block that is neither air nor liquid steel, as here. Below the world
                        // bottom (1.7.10: air, endless loop) nothing is poured.
                        int minY = this.level.getMinBuildHeight();
                        while (y1 >= minY && isPourThrough(BlockUtil.getBlock(this.level, x1, y1, z1))) {
                            --y1;
                        }
                        if (y1 >= minY) {
                            BlockLiquidBase.addLiquid(this.level, x1, y1 + 1, z1, RTMFluid.liquefiedSteel, 1, true);
                        }
                    }
                }
            }
        }

        if (!this.level.isClientSide && this.mode != this.prevMode) {
            this.sendPacket();
            NGTLog.sendChatMessageToAll("message.converter.mode" + this.mode, new Object[]{});
        }
    }

    public float getPitch() {
        return this.pitch;
    }

    public int getMode() {
        return this.mode;
    }

    public byte getDirection() {
        return this.direction;
    }

    public void setDirection(byte par1) {
        this.direction = par1;
        this.sendPacket();
    }

    @Override
    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        int x = this.getX();
        int y = this.getY();
        int z = this.getZ();
        return new AABB(x - 3, y - 3, z - 3, x + 4, y + 4, z + 4);
    }
}
