package tw.com.c_trec.rtmr.compat.patchouli;

import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.block.BlockConverter;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import vazkii.patchouli.api.IMultiblock;
import vazkii.patchouli.api.IStateMatcher;
import vazkii.patchouli.api.PatchouliAPI;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The Patchouli side of {@link RTMGuideBook}: only loaded when Patchouli is installed.
 * Multiblock previews ("multiblock_id" pages of the book), built from the same data as the game's own checks:
 * <ul>
 *   <li>{@code rtm:converter}: BlockConverter#shouldCreateConverter (cobblestone origin, fire brick shell y+2..y+6,
 *   the 104 steel material cells of direction 0; the check accepts all 4 directions, Patchouli's visualizer rotates).</li>
 *   <li>{@code rtm:puddling_furnace}: the recommended build of the guide page, {@link tw.com.c_trec.rtmr.block.PuddlingFurnaceLayout}
 *   (ItemPaddle FURNACE_PATTERN direction 0, heat source east), which SurvivalServerSelfTest builds and runs end to end;
 *   orange carpet = where the pig iron goes, black carpet = the coke pit.</li>
 * </ul>
 */
public final class PatchouliHooks {
    public static final ResourceLocation CONVERTER = new ResourceLocation(RTMCore.MODID, "converter");
    public static final ResourceLocation PUDDLING_FURNACE = new ResourceLocation(RTMCore.MODID, "puddling_furnace");

    private PatchouliHooks() {
    }

    public static ItemStack bookStack() {
        return PatchouliAPI.get().getBookStack(RTMGuideBook.BOOK_ID);
    }

    static void registerMultiblocks() {
        PatchouliAPI.IPatchouliAPI api = PatchouliAPI.get();
        api.registerMultiblock(CONVERTER, converter(api));
        api.registerMultiblock(PUDDLING_FURNACE, puddlingFurnace(api));
        RTMCore.LOGGER.info("[guide] Patchouli multiblocks registered: {}, {}", CONVERTER, PUDDLING_FURNACE);
    }

    /** relative positions (origin = the cobblestone) of the converter, before shifting into the preview box */
    public static Map<BlockPos, IStateMatcher> converterCells(PatchouliAPI.IPatchouliAPI api) {
        Map<BlockPos, IStateMatcher> map = new HashMap<>();
        map.put(BlockPos.ZERO, api.strictBlockMatcher(Blocks.COBBLESTONE));
        IStateMatcher brick = api.strictBlockMatcher(RTMBlock.fireBrick);
        map.put(new BlockPos(0, 2, 0), brick);
        for (int y = 2; y < 7; ++y) {
            for (int[] p : BlockConverter.fireBrickRing()) {
                map.put(new BlockPos(p[0], y, p[2]), brick);
            }
        }
        IStateMatcher steel = api.strictBlockMatcher(RTMBlock.steelMaterial);
        for (int[] p : BlockConverter.steelMaterialPositions()) {
            map.put(new BlockPos(p[0], p[1], p[2]), steel);
        }
        return map;
    }

    private static IMultiblock converter(PatchouliAPI.IPatchouliAPI api) {
        return shifted(api, converterCells(api));
    }

    /** relative positions (origin = the pig iron cell) of the puddling furnace, before shifting into the preview box */
    public static Map<BlockPos, IStateMatcher> furnaceCells(PatchouliAPI.IPatchouliAPI api) {
        // the recommended build (tw.com.c_trec.rtmr.block.PuddlingFurnaceLayout, also built and run by SurvivalServerSelfTest);
        // the carpets only mark where the pig iron / coke go (air or a fluid there is fine)
        Predicate<BlockState> open = s -> s.isAir() || !s.isSolid();
        IStateMatcher cobble = api.strictBlockMatcher(Blocks.COBBLESTONE);
        IStateMatcher slot = api.strictBlockMatcher(RTMBlock.slot);
        IStateMatcher pigIron = api.predicateMatcher(Blocks.ORANGE_CARPET.defaultBlockState(), open);
        IStateMatcher coke = api.predicateMatcher(Blocks.BLACK_CARPET.defaultBlockState(), open);
        IStateMatcher air = api.airMatcher();
        Map<BlockPos, IStateMatcher> map = new HashMap<>();
        for (tw.com.c_trec.rtmr.block.PuddlingFurnaceLayout.Cell c : tw.com.c_trec.rtmr.block.PuddlingFurnaceLayout.cells()) {
            map.put(new BlockPos(c.x(), c.y(), c.z()), switch (c.kind()) {
                case COBBLESTONE -> cobble;
                case SLOT -> slot;
                case PIG_IRON -> pigIron;
                case COKE -> coke;
                case AIR -> air;
            });
        }
        return map;
    }

    private static IMultiblock puddlingFurnace(PatchouliAPI.IPatchouliAPI api) {
        return shifted(api, furnaceCells(api));
    }

    /** Patchouli draws the box 0..size - 1: move the cells there, the offset puts the origin back on the anchor */
    private static IMultiblock shifted(PatchouliAPI.IPatchouliAPI api, Map<BlockPos, IStateMatcher> cells) {
        int minX = cells.keySet().stream().mapToInt(BlockPos::getX).min().orElse(0);
        int minY = cells.keySet().stream().mapToInt(BlockPos::getY).min().orElse(0);
        int minZ = cells.keySet().stream().mapToInt(BlockPos::getZ).min().orElse(0);
        Map<BlockPos, IStateMatcher> shifted = new HashMap<>();
        cells.forEach((pos, m) -> shifted.put(pos.offset(-minX, -minY, -minZ), m));
        return api.makeSparseMultiblock(shifted).offset(-minX, -minY, -minZ);
    }
}
