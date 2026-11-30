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

package jp.ngt.rtm.entity.npc;

import jp.ngt.ngtlib.io.FileType;
import jp.ngt.ngtlib.io.NGTFileLoader;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.io.NGTText;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.TagParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class Menu {
    private final List<MenuEntry> menuList = new ArrayList<>();

    public Menu(String s, Role role) {
        this.init(s, role);
    }

    /**
     * 重複時は上書き
     */
    public boolean add(MenuEntry entry) {
        if (!entry.item.isEmpty()) {
            int index = this.menuList.indexOf(entry);
            if (index >= 0) {
                NGTLog.debug("[Menu] 重複アイテムを削除 : %s", entry.item.getHoverName().getString());
                this.menuList.remove(index);
            }
            return this.menuList.add(entry);
        }
        return false;
    }

    public void remove(int index) {
        this.menuList.remove(index);
    }

    public MenuEntry get(int index) {
        return this.menuList.get(index);
    }

    public List<MenuEntry> getList() {
        return this.menuList;
    }

    public boolean init(String s, Role role) {
        this.menuList.clear();

        if (s != null && !s.isEmpty()) {
            try {
                CompoundTag nbt0 = TagParser.parseTag(s);
                ListTag nbttaglist = nbt0.getList("list", 10);
                for (int i = 0; i < nbttaglist.size(); ++i) {
                    CompoundTag nbt = nbttaglist.getCompound(i);
                    MenuEntry entry = MenuEntry.readFromNBT(nbt);
                    if (entry != null) {
                        this.add(entry);
                    }
                }

                if (!this.menuList.isEmpty()) {
                    return true;
                }
            } catch (CommandSyntaxException e) {
                e.printStackTrace();
            }
        }

        if (role == Role.SALESPERSON) {
            this.add(new MenuEntry(new ItemStack(Items.COOKIE, 10), 200));
            this.add(new MenuEntry(new ItemStack(Items.COOKED_COD, 5), 500)); // 1.12 Items.COOKED_FISH (meta 0 = cod)
        } else if (role == Role.BUYER) {
            this.add(new MenuEntry(new ItemStack(Items.COOKIE, 1), 20));
            this.add(new MenuEntry(new ItemStack(Items.COOKED_COD, 1), 100));
        }

        return false;
    }

    @Override
    public String toString() {
        ListTag nbttaglist = new ListTag();
        for (MenuEntry entry : this.menuList) {
            nbttaglist.add(entry.writeToNBT());
        }
        CompoundTag nbt = new CompoundTag();
        nbt.put("list", nbttaglist);
        return nbt.toString();
    }

    public boolean exportToText() {
        File file = NGTFileLoader.saveFile(FileType.JSON);
        if (file != null) {
            return NGTText.writeToText(file, this.toString());
        }
        return false;
    }

    public boolean importFromText(Role role) {
        File file = NGTFileLoader.selectFile(FileType.JSON);
        if (file != null) {
            try {
                return this.init(NGTText.readText(file, false, "UTF-8"), role);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return false;
    }
}
