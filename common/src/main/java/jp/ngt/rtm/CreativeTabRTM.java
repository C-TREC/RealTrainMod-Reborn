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

package jp.ngt.rtm;

import jp.ngt.ngtlib.util.NGTRegHandler;
import dev.architectury.registry.CreativeTabRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/**
 * 1.12 CreativeTabRTM (a CreativeTabs subclass). 1.20 tabs are registry entries built with FabricItemGroup;
 * the contents are the items registered with the tab, in registration order, expanded through
 * getSubItems / getSubBlocks (NGTRegHandler#getTabContents). Title key: 1.12 "itemGroup." + label.
 */
public final class CreativeTabRTM {
    public static final CreativeModeTab RAILWAY = create("rtm_railway");
    public static final CreativeModeTab INDUSTRY = create("rtm_industry");
    public static final CreativeModeTab TOOLS = create("rtm_tools");
    @SuppressWarnings("unused")
    public static final CreativeModeTab field_78040_i = TOOLS;

    private CreativeTabRTM() {
    }

    private static CreativeModeTab create(String label) {
        CreativeModeTab[] self = new CreativeModeTab[1];
        self[0] = CreativeTabRegistry.create(builder -> builder
                .title(Component.translatable("itemGroup." + label))
                .icon(() -> getTabIconItem(label))
                .displayItems((params, output) -> output.acceptAll(NGTRegHandler.getTabContents(self[0]))));
        return self[0];
    }

    /** registers the three tabs (call before RTMBlock / RTMItem init) */
    public static void init() {
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.CREATIVE_MODE_TAB, new ResourceLocation(RTMCore.MODID, "rtm_railway"), RAILWAY);
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.CREATIVE_MODE_TAB, new ResourceLocation(RTMCore.MODID, "rtm_industry"), INDUSTRY);
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.CREATIVE_MODE_TAB, new ResourceLocation(RTMCore.MODID, "rtm_tools"), TOOLS);
    }

    private static ItemStack getTabIconItem(String label) {
        switch (label) {
            case "rtm_railway":
                return new ItemStack(RTMItem.itemtrain);
            case "rtm_industry":
                return new ItemStack(RTMItem.steel_ingot);
            default:
                return new ItemStack(RTMItem.crowbar);
        }
    }
}
