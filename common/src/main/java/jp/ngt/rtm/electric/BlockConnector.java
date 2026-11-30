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

import jp.ngt.ngtlib.block.BlockArgHolder;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.item.ItemInstalledObject;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** Meta: attached side 0..5 = input connector, 6..11 = output connector (side + 6). */
public class BlockConnector extends BlockElectricalWiring {
    public BlockConnector() {
        this(LegacyBlockProps.of(LegacyMaterial.ROCK).lightOpacity(0));
    }

    protected BlockConnector(LegacyBlockProps props) {
        super(props);
        this.setAABB(new AABB(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D));
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return this.getMetaFromState(state) >= 6 ? new TileEntityConnectorOut(pos, state) : new TileEntityConnectorIn(pos, state);
    }

    @Override
    public AABB getBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
        int meta = this.getMetaFromState(state);
        return this.getBlockBounds(meta % 6);
    }

    protected AABB getBlockBounds(int par1) {
        float range = 0.25F;
        float minX = 0.5F - range;
        float minY = 0.5F - range;
        float minZ = 0.5F - range;
        float maxX = 0.5F + range;
        float maxY = 0.5F + range;
        float maxZ = 0.5F + range;
        switch (par1) {
            case 0:
                maxY = 1.0F;
                break;
            case 1:
                minY = 0.0F;
                break;
            case 2:
                maxZ = 1.0F;
                break;
            case 3:
                minZ = 0.0F;
                break;
            case 4:
                maxX = 1.0F;
                break;
            case 5:
                minX = 0.0F;
                break;
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /** 1.12 dropBlockAsItemWithChance: getItem(meta) */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> list = new ArrayList<>();
        list.add(this.getItem(this.getMetaFromState(state)));
        return list;
    }

    @Override
    protected ItemStack getItem(int damage) {
        damage = istlObjType(damage).id;
        return ItemUtil.create(RTMItem.installedObject, 1, damage);
    }

    @Override
    public boolean canConnect(Level world, int x, int y, int z) {
        return true;
    }

    @Override
    protected ItemInstalledObject.IstlObjType istlObjType(int damage) {
        return damage < 6 ? ItemInstalledObject.IstlObjType.CONNECTOR_IN : ItemInstalledObject.IstlObjType.CONNECTOR_OUT;
    }

    @Override
    public boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        if (holder.getPlayer().isShiftKeyDown()) {
            if (holder.getWorld().isClientSide) {
                int x = holder.getBlockPos().getX();
                int y = holder.getBlockPos().getY();
                int z = holder.getBlockPos().getZ();
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(holder.getPlayer(), jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdSelectTileEntityModel, holder.getWorld(), x, y, z);
            }
            return true;
        }
        return super.onBlockActivated(holder, hitX, hitY, hitZ);
    }
}
