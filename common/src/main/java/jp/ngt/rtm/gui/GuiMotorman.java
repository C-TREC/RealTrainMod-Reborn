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

package jp.ngt.rtm.gui;

import jp.ngt.ngtlib.gui.GuiSelect;
import jp.ngt.ngtlib.gui.GuiSlotCustom.SlotElement;
import jp.ngt.rtm.entity.npc.EntityMotorman;
import jp.ngt.rtm.entity.npc.macro.MacroRecorder;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class GuiMotorman extends GuiSelect {
    public static GuiMotorman getGui(final EntityMotorman entity) {
        File macroFolder = MacroRecorder.INSTANCE.getMacroFolder();
        List<File> list = new ArrayList<File>();
        for (File child : macroFolder.listFiles()) {
            if (child.isFile() && child.getName().endsWith(".txt")) {
                list.add(child);
            }
        }

        if (list.isEmpty()) {
            return null;
        }

        ItemStack icon = new ItemStack(Items.BOOK);
        SlotElement[] elements = new SlotElement[list.size()];
        for (int i = 0; i < elements.length; ++i) {
            File file = list.get(i);

            elements[i] = new SlotElementItem<File>((obj) -> {
                try {
                    entity.setMacro((File) obj);
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }, file, file.getName(), icon);
        }
        return new GuiMotorman(entity, elements);
    }

    private GuiMotorman(EntityMotorman entity, SlotElement[] par2) {
        super(null, par2);
    }

    @Override
    public void initGui() {
        super.initGui();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        super.actionPerformed(button);
    }

    @Override
    protected void closeScreen() {
        this.mc.setScreen(null);
    }
}