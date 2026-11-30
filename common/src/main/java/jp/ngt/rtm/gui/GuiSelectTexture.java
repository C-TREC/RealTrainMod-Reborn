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

import jp.ngt.ngtlib.gui.GuiScreenCustom;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.cfg.TextureConfig;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.modelpack.modelset.TextureSetBase;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.network.PacketSelectResource;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.compat.gui.GuiScreen;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Mouse;

import org.jetbrains.annotations.Nullable;
import java.io.IOException;
import java.util.List;

@Environment(EnvType.CLIENT)
public class GuiSelectTexture extends GuiScreenCustom {
    public final IResourceSelector holder;
    private final GuiScreen parent;
    private List<ResourceSet> resourceSets;
    private int currentScroll;
    private int prevScroll;
    private int uCount, vCount;

    public GuiSelectTexture(IResourceSelector par1, @Nullable GuiScreen screen) {
        this.holder = par1;
        this.resourceSets = ModelPackManager.INSTANCE.getModelList(par1.getResourceState().type);
        this.parent = screen;
    }

    /** K GuiSelectTexture#SPACING_TEXT_Y: room for the texture names under each row */
    private final int SPACING_TEXT_Y = 64;

    /**
     * KaizPatchX behavior (user decision 2026-11-11): K GuiSelectTexture layout: fixed cells (getUWidthInGui x
     * getVHeightInGui: 100 x 100, RRS 50 x 50) as many as fit, centred, with 64 px under each row for the name.
     */
    @Override
    public void initGui() {
        int x = !this.resourceSets.isEmpty() ? ((TextureSetBase) this.resourceSets.get(0)).getConfig().getUWidthInGui() : this.width;
        int y = !this.resourceSets.isEmpty() ? ((TextureSetBase) this.resourceSets.get(0)).getConfig().getVHeightInGui() : this.height;

        this.uCount = Math.max(this.width / x, 1);
        this.vCount = Math.max(this.height / (y + SPACING_TEXT_Y), 1);

        int offsetX = (this.width - (x * this.uCount)) / 2;

        this.buttonList.clear();

        int yCount = (this.resourceSets.size() / this.uCount) + 1;

        for (int v = 0; v < yCount; ++v) {
            for (int u = 0; u < this.uCount; ++u) {
                int index = v * this.uCount + u;
                if (index >= this.resourceSets.size()) {
                    break;
                }
                TextureSetBase set = (TextureSetBase) this.resourceSets.get(index);
                TextureConfig prop = set.getConfig();
                float f0;
                if (prop.width > prop.height) {
                    f0 = (float) x / prop.width;
                } else {
                    f0 = (float) y / prop.height;
                }

                int w = (int) (prop.width * f0);
                int h = (int) (prop.height * f0);
                int xPos = x * u + ((x - w) / 2) + offsetX;
                int yPos = (y * v + (v * this.SPACING_TEXT_Y)) + ((y - h) / 2);
                this.buttonList.add(new GuiButtonSelectTexture(index, xPos, yPos, w, h,
                        this.holder.getResourceState().type, set));
            }
        }
    }

    @Override
    public void drawScreen(int par1, int par2, float par3) {
        this.drawDefaultBackground();
        super.drawScreen(par1, par2, par3);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 256) {
            // KaizPatchX behavior (user decision 2026-11-11): K closes the screen (A returned to the parent screen)
            this.mc.setScreen(null);
        }

        if (button.id < this.resourceSets.size()) {
            ResourceState state = this.holder.getResourceState();
            String name = ((GuiButtonSelectTexture) button).property.getConfig().getName();
            state.setResourceName(name);
            if (this.holder.closeGui(state)) {
                RTMCore.NETWORK_WRAPPER.sendToServer(new PacketSelectResource(this.holder));
            }
            this.mc.setScreen(null);//close (KaizPatchX behavior, user decision 2026-11-11)
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int scroll = Mouse.getEventDWheel();

        if (scroll != 0) {
            this.prevScroll = this.currentScroll;
            scroll = scroll > 0 ? 1 : (scroll < 0 ? -1 : 0);
            this.currentScroll -= scroll;

            if (this.currentScroll < 0) {
                this.currentScroll = 0;
            }

            int size2 = this.resourceSets.size() / this.uCount;

            if (this.currentScroll >= size2) {
                this.currentScroll = size2 - 1;
            }

            this.renewButton(this.currentScroll);
        }
    }

    protected void renewButton(int scroll) {
        if (this.currentScroll != this.prevScroll) {
            int y = this.height / this.vCount;
            if (this.prevScroll > this.currentScroll) {
                y = -y;
            }

            for (int i = 0; i < this.buttonList.size(); ++i) {
                ((GuiButtonSelectTexture) this.buttonList.get(i)).moveButton(y);
            }
        }
    }
}