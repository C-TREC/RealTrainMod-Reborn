package tw.com.c_trec.rtmr.compat.world.convert;

import dev.architectury.platform.Platform;
import jp.ngt.rtm.RTMCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.List;

/**
 * ProjectRed 4.9 (1.12.2) and 4.7 (1.7.10) content outside multipart blocks, for ProjectRed 4.21 (Forge 1.20.1). Plain
 * blocks and items are in the built-in json tables {@code data/rtm/rtm_legacy_mappings/projectred_1122.json} /
 * {@code projectred_1710.json}; this class adds what the tables cannot express (parts inside multipart blocks:
 * {@link LegacyForgeMultipart#projectRedPart} / {@link LegacyForgeMultipart#projectRedPart1710}):
 * <ul>
 *   <li>illumar lamps {@code projectred-illumination:lamp} (1.12): colour / inverted live in the tile entity ({@code sh} = colour |
 *   inverted 0x10, {@code pow}); {@code ProjRed|Illumination:projectred.illumination.lamp} (1.7.10): colour = block
 *   metadata, tile entity {@code inv}, {@code pow} -&gt; {@code projectred_illumination:<colour>[_inverted]_illumar_lamp},
 *   {@code lit} = inverted != powered (1.12 / 1.7.10 {@code TileLamp.isOn}; the 4.21 lamp keeps it in the state and
 *   updates it on neighbour changes)</li>
 *   <li>json hook {@code rtm:damage_from_meta}: 1.12 tools kept their damage in the item metadata; the restored stack gets it back</li>
 * </ul>
 */
public final class LegacyProjectRed {
    static final String ILLUMINATION = "projectred_illumination";
    static final String OLD_LAMP = "projectred-illumination:lamp";
    static final String OLD_LAMP_1710 = "ProjRed|Illumination:projectred.illumination.lamp";
    public static final String DAMAGE_HOOK = "rtm:damage_from_meta";

    private LegacyProjectRed() {
    }

    static void init() {
        LegacyMappings.registerHook(DAMAGE_HOOK, ctx -> {
            if (ctx.stack != null && ctx.stack.isDamageableItem() && ctx.meta > 0) {
                ctx.stack.setDamageValue(Math.min(ctx.meta, ctx.stack.getMaxDamage() - 1));
            }
            return true;
        });
        if (Platform.isModLoaded(ILLUMINATION)) {
            LegacyRestore.registerBlockRestorer(List.of(OLD_LAMP, OLD_LAMP_1710), new LegacyMappings.BlockRestorer() {
                @Override
                public boolean restore(ServerLevel level, LegacyPlaceholderStore.Entry entry) {
                    return restoreLamp(level, entry);
                }

                @Override
                public boolean accepts(LegacyPlaceholderStore.Entry entry) {
                    return lamp(entry) != null;
                }
            });
        }
    }

    /** the 4.21 lamp state of an old lamp placeholder, or null (no 1.12 tile entity / ProjectRed Illumination missing) */
    static BlockState lamp(LegacyPlaceholderStore.Entry e) {
        CompoundTag te = e.tileEntity();
        if (OLD_LAMP_1710.equals(e.name())) {
            // a 1.7.10 lamp without its tile entity is a fresh TileLamp: not inverted, not powered
            return lamp(e.meta() & 15, te != null && te.getBoolean("inv"), te != null && te.getBoolean("pow"));
        }
        if (te == null || !te.contains("sh")) return null;
        int sh = te.getByte("sh");
        return lamp(sh & 15, (sh & 16) != 0, te.getBoolean("pow"));
    }

    private static BlockState lamp(int colour, boolean inverted, boolean powered) {
        ResourceLocation id = new ResourceLocation(ILLUMINATION,
                LegacyForgeMultipart.COLOURS[colour] + (inverted ? "_inverted" : "") + "_illumar_lamp");
        if (!BuiltInRegistries.BLOCK.containsKey(id)) return null;
        BlockState s = BuiltInRegistries.BLOCK.get(id).defaultBlockState();
        if (s.hasProperty(BlockStateProperties.LIT)) s = s.setValue(BlockStateProperties.LIT, inverted != powered);
        return s;
    }

    static boolean restoreLamp(ServerLevel level, LegacyPlaceholderStore.Entry e) {
        BlockState s = lamp(e);
        if (s == null) return false;
        BlockPos pos = e.pos();
        LegacyPlaceholderStore.markRestored(level, pos, "projectred lamp -> " + BuiltInRegistries.BLOCK.getKey(s.getBlock()));
        level.removeBlockEntity(pos);
        level.setBlock(pos, s, Block.UPDATE_CLIENTS);
        if (RTMCore.LOGGER.isDebugEnabled()) RTMCore.LOGGER.debug("[RTM legacy] lamp at {} -> {}", pos, s);
        return true;
    }
}
