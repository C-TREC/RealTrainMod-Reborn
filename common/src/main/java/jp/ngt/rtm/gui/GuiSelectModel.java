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

import tw.com.c_trec.rtmr.gui.SwingHelperClient;
import tw.com.c_trec.rtmr.compat.gui.LegacyGui;

import jp.ngt.ngtlib.gui.GuiButtonCustom;
import jp.ngt.ngtlib.gui.GuiScreenCustom;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.renderer.NGTTessellator;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.cfg.IConfigWithType;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.modelpack.state.DataEntry;
import jp.ngt.rtm.modelpack.state.DataFormatter;
import jp.ngt.rtm.modelpack.state.DataMap;
import jp.ngt.rtm.modelpack.state.IDataFilter;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.network.PacketSelectResource;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.compat.gui.GuiTextField;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Keyboard;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Mouse;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Project;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderHelper;
import tw.com.c_trec.rtmr.modelpack.LazyConstruct;
import tw.com.c_trec.rtmr.render.gpu.GpuState;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import jp.ngt.rtm.modelpack.modelset.ModelSetConnector;
import jp.ngt.rtm.modelpack.modelset.ModelSetRail;
import jp.ngt.rtm.modelpack.modelset.ModelSetSignal;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase;
import jp.ngt.rtm.modelpack.modelset.ModelSetWire;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@Environment(EnvType.CLIENT)
public class GuiSelectModel extends GuiScreenCustom {
    public static final ResourceLocation ButtonBlue = new ResourceLocation("rtm", "textures/gui/button_blue.png");

    public final IResourceSelector selector;
    private List<ResourceSet> modelListAll;
    private List<ResourceSet> modelListSelect;
    private GuiButtonSelectModel[] selectButtons;
    private GuiTextField nameField;
    protected GuiTextField argField;
    private GuiTextField searchField;
    private String lastSearch = "";
    private GuiButtonCustom colorButton;

    private int modelColor;
    private int currentScroll;
    private boolean wasClicking;

    public GuiSelectModel(Level par1, IResourceSelector par2) {
        this.xSize = 352;
        this.ySize = 240;
        this.selector = par2;

        ResourceState state = par2.getResourceState();
        if (state.type.subType == null) {
            this.modelListAll = ModelPackManager.INSTANCE.getModelListUnconstructed(state.type); // the buttons construct what they draw
        } else {
            String subType = state.type.subType;
            List<ResourceSet> list = ModelPackManager.INSTANCE.getModelListUnconstructed(state.type); // the buttons construct what they draw
            this.modelListAll = new ArrayList<>();
            for (ResourceSet modelSet : list) {
                if (((IConfigWithType) modelSet.getConfig()).getSubType().equals(subType)) {
                    this.modelListAll.add(modelSet);
                }
            }
        }
        this.modelListSelect = new ArrayList<>();
    }

    @Override
    public void initGui() {
        super.initGui();

        this.buttonList.clear();

        ResourceState state = this.selector.getResourceState();
        this.nameField = this.setTextField(this.width - 205, 5, 120, 20, state.getName()).addTips("Custom Name");
        this.argField = this.setTextField(this.width - 205, 30, 100, 20, state.getArg()).addTips("Custom Parameters");
        this.searchField = this.setTextField(this.width - 80, 5, 60, 20, "").addTips("Search Box");
        this.modelColor = state.color;
        this.colorButton = this.addButton(new GuiButtonCustom(10000, this.width - 80, 30, 40, 20, "0xFFFFFF", this)).addTips("Select Color");
        this.setColorToButton(this.modelColor);
        this.addButton(new GuiButtonCustom(10001, this.width - 105, 30, 20, 20, " ", this)).addTips("DataMap");

        this.resetModelList();
    }

    /**
     * 入力されたキーワードを含むモデルを抽出
     */
    private void resetModelList() {
        if (this.selectButtons != null) {
            this.buttonList.removeAll(Arrays.asList(this.selectButtons));
        }
        this.modelListSelect.clear();
        this.currentScroll = 0;

        String keyword = this.searchField.getText();
        if (keyword == null || keyword.length() == 0) {
            this.modelListSelect.addAll(this.modelListAll);
        } else {
            for (ResourceSet set : this.modelListAll) {
                // KaizPatchX behavior: case-insensitive tag search (KaizPatchX GuiSelectModel:114)
                if (set.getConfig().tags.toLowerCase().contains(keyword.toLowerCase())) {
                    this.modelListSelect.add(set);
                }
            }
        }

        //名前順にソート
        Collections.sort(this.modelListSelect, (o1, o2) -> {
            return o1.getConfig().getName().compareTo(o2.getConfig().getName());
        });

        int i0 = (this.height / 2) - 16;
        this.selectButtons = new GuiButtonSelectModel[this.modelListSelect.size()];
        for (int i = 0; i < this.selectButtons.length; ++i) {
            ResourceSet modelSet = this.modelListSelect.get(i);
            this.selectButtons[i] = new GuiButtonSelectModel(i, 10, i0 + 32 * i,
                    (ModelSetBase) modelSet, modelSet.getConfig().getName(), this);
            this.buttonList.add(this.selectButtons[i]);

            if (modelSet.getConfig().getName().equals(this.selector.getResourceState().getResourceName())) {
                this.currentScroll = i;
                this.selectButtons[i].isSelected = true;
            }
        }
        this.resetButtonPos();

        // KaizPatchX's label "cancel" (still at width + 36, off screen, as in KaizPatchX)
        this.buttonList.add(new GuiButton(10900, this.width + 36, this.height - 20, 100, 20, "cancel"));
    }

    private void setColorToButton(int color) {
        String colorS = "0x" + Integer.toHexString(color);
        this.colorButton.displayString = colorS;
    }

    private void resetColor() {
        try {
            this.modelColor = Integer.decode(this.colorButton.displayString);
            this.selector.getResourceState().color = this.modelColor;
        } catch (NumberFormatException e) {
            e.printStackTrace();
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float par1, int par2, int par3) {
        //ここにConfigのモデルの説明文を表示
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (this.modelListSelect.size() > 0) {
            this.drawScrollBar(par2, par3);
        }
        this.drawColorPalet();
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int par1, int par2) {
        if (this.modelListAll.size() == 0) {
            this.fontRenderer.drawString("Can't get list", (this.width - this.xSize) / 2, (this.height - this.ySize) / 2, 0xff0000);
        }
    }

    @Override
    public void drawScreen(int par1, int par2, float par3) {
        // KaizPatchX's scroll bar drag (GuiSelectModel:170-178): a press on the bar
        // keeps scrolling while the button is held, also when the cursor leaves the bar
        boolean clickIsAvailable = par1 < this.width && par1 >= this.width - 16;
        if (Mouse.isButtonDown(0) && (this.wasClicking || clickIsAvailable)) {
            this.wasClicking = true;
            int mouseY = par2 < 8 ? 8 : (Math.min(par2, this.height));
            int i1 = NGTMath.floor((float) mouseY * (float) (this.modelListSelect.size() + 1) / (float) (this.height - 16));
            this.scroll(i1);
        } else {
            this.wasClicking = false;
        }

        float z = this.zLevel;
        this.zLevel = -1000.0F;//モデルプレビューの後ろが切れないように
        this.drawDefaultBackground();
        this.zLevel = z;

        super.drawScreen(par1, par2, par3);
    }

    private void drawColorPalet() {
        NGTTessellator tessellator = NGTTessellator.instance;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        tessellator.startDrawingQuads();
        tessellator.setColorOpaque_I(this.modelColor);
        tessellator.addVertex(this.width - 20, 50, this.zLevel);
        tessellator.addVertex(this.width - 20, 30, this.zLevel);
        tessellator.addVertex(this.width - 40, 30, this.zLevel);
        tessellator.addVertex(this.width - 40, 50, this.zLevel);
        tessellator.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    private void drawScrollBar(int mouseX, int mouseY) {
        NGTTessellator tessellator = NGTTessellator.instance;

        //バー描画
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        tessellator.setColorOpaque_I(0xFFFFFF);
        tessellator.startDrawingQuads();
        tessellator.addVertex((float) (this.width - 7), (float) (this.height - 8), (float) this.zLevel);
        tessellator.addVertex((float) (this.width - 7), 8.0F, (float) this.zLevel);
        tessellator.addVertex((float) (this.width - 9), 8.0F, (float) this.zLevel);
        tessellator.addVertex((float) (this.width - 9), (float) (this.height - 8), (float) this.zLevel);
        tessellator.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);

        int buttonY = 0;
        if (this.wasClicking) {
            buttonY = (mouseY < 8 ? 8 : (mouseY >= this.height - 8 ? this.height - 8 : mouseY)) - 8;
        } else if (this.modelListSelect.size() > 1) {
            buttonY = this.currentScroll * (this.height - 16) / (this.modelListSelect.size() - 1);
        }

        //ボタン描画
        LegacyGui.bindTexture(ButtonBlue);
        tessellator.startDrawingQuads();
        tessellator.addVertexWithUV((float) (this.width), (float) (buttonY + 16), (float) this.zLevel, 1.0F, 0.0625F);
        tessellator.addVertexWithUV((float) (this.width), (float) buttonY, (float) this.zLevel, 1.0F, 0.0F);
        tessellator.addVertexWithUV((float) (this.width - 16), (float) buttonY, (float) this.zLevel, 0.9375F, 0.0F);
        tessellator.addVertexWithUV((float) (this.width - 16), (float) (buttonY + 16), (float) this.zLevel, 0.9375F, 0.0625F);
        tessellator.draw();
    }

    @Override
    public void drawTexturedModalRect(int x, int y, int z, int u, int v, int p_73729_6_) {
        float f = 1.0F / 512.0F;
        float f1 = 1.0F / 512.0F;
        NGTTessellator tessellator = NGTTessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.addVertexWithUV((float) (x + 0), (float) (y + p_73729_6_), (float) this.zLevel, ((float) (z + 0) * f), ((float) (u + p_73729_6_) * f1));
        tessellator.addVertexWithUV((float) (x + v), (float) (y + p_73729_6_), (float) this.zLevel, ((float) (z + v) * f), ((float) (u + p_73729_6_) * f1));
        tessellator.addVertexWithUV((float) (x + v), (float) (y + 0), (float) this.zLevel, ((float) (z + v) * f), ((float) (u + 0) * f1));
        tessellator.addVertexWithUV((float) (x + 0), (float) (y + 0), (float) this.zLevel, ((float) (z + 0) * f), ((float) (u + 0) * f1));
        tessellator.draw();
    }

    @Override
    protected void mouseClicked(int par1, int par2, int par3) throws IOException {
        super.mouseClicked(par1, par2, par3);
    }

    @Override
    protected void keyTyped(char par1, int par2) throws IOException {
        super.keyTyped(par1, par2);

        // KaizPatchX GuiSelectModel#keyTyped: the list is rebuilt only when the search text changed, and Home / End /
        // Page Up / Page Down / Up / Down scroll the list
        if (this.searchField != null && !this.searchField.getText().equals(this.lastSearch)) {
            this.lastSearch = this.searchField.getText();

            this.resetModelList();
            this.resetColor();
        }

        switch (par2) {
            case Keyboard.KEY_HOME:
                this.scroll(0);
                break;
            case Keyboard.KEY_END:
                if (!this.modelListSelect.isEmpty()) {
                    this.scroll(this.modelListSelect.size() - 1);
                }
                break;
            case Keyboard.KEY_PRIOR: //Page Up
                if (this.currentScroll > 0) {
                    int i = (this.height - 16) / 32;
                    this.scroll(this.currentScroll - i);
                }
                break;
            case Keyboard.KEY_NEXT: //Page Down
                if (this.currentScroll < this.modelListSelect.size() - 1) {
                    int i = (this.height - 16) / 32;
                    this.scroll(this.currentScroll + i);
                }
                break;
            case Keyboard.KEY_UP:
                if (this.currentScroll > 0) {
                    this.scroll(this.currentScroll - 1);
                }
                break;
            case Keyboard.KEY_DOWN:
                if (this.currentScroll < this.modelListSelect.size() - 1) {
                    this.scroll(this.currentScroll + 1);
                }
                break;
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 10900) {
            if (this.selector.closeGui(null)) {
                this.mc.setScreen(null);
            }
        } else if (button.id == 10000) {
            // macOS (client stays headless, RTMCore.onInitialize): the same Swing window in the helper process
            //  (SwingHelperClient); Windows / Linux: in this JVM as 1.12
            if (SwingHelperClient.useHelper()) {
                this.openColorChooserHelper();
            } else {
                try {
                    this.openColorChooser();
                } catch (java.awt.HeadlessException e) {
                    jp.ngt.rtm.RTMCore.LOGGER.warn("[gui] the colour chooser needs a Swing window (AWT is headless)");
                }
            }
        } else if (button.id == 10001) {
            if (SwingHelperClient.useHelper()) {
                this.openDataMapEditorHelper();
            } else {
                try {
                    this.openDataMapEditor();
                } catch (java.awt.HeadlessException e) {
                    jp.ngt.rtm.RTMCore.LOGGER.warn("[gui] the DataMap editor needs a Swing window (AWT is headless)");
                }
            }
        } else if (button.id < this.modelListSelect.size()) {
            ResourceState state = this.selector.getResourceState();
            String name = this.modelListSelect.get(button.id).getConfig().getName();
            state.setResourceName(name);
            state.getResourceSet();//DataMap等初期化
            state.color = this.modelColor;
            state.setName(this.nameField.getText());
            state.setArg(this.argField.getText(), true);
            if (this.saveData(state)) {
                RTMCore.NETWORK_WRAPPER.sendToServer(new PacketSelectResource(this.selector));
                this.mc.setScreen(null);
            }
        }
    }

    private void openColorChooser() {
        // window code in tw.com.c_trec.rtmr.gui.swing.SwingWindows (shared with the macOS helper process), as 1.12
        tw.com.c_trec.rtmr.gui.swing.SwingWindows.openColorChooser(this.modelColor, color -> {
            this.setColorToButton(color);
            this.resetColor();
        });
    }

    /** macOS, the colour chooser in the Swing helper process; every change applied on the client thread */
    private void openColorChooserHelper() {
        SwingHelperClient.open("color", tw.com.c_trec.rtmr.gui.swing.SwingHelperMain.enc(String.valueOf(this.modelColor)), (cmd, args, reply) -> {
            if (cmd.equals("COLOR")) {
                int color = Integer.parseInt(args[0]);
                net.minecraft.client.Minecraft.getInstance().execute(() -> {
                    this.setColorToButton(color);
                    this.resetColor();
                });
            }
        });
    }

    private void openDataMapEditor() {
        // DataMapEditor is Minecraft-free (shared with the macOS helper process); the OK action is the 1.12 one
        //  and still runs on the Swing thread, as 1.12
        ResourceState state = this.selector.getResourceState();
        String[][] rowData = this.dataMapRows(state);
        new DataMapEditor(this.dataMapScale(), rowData, this.dataMapSuggestions(state, rowData),
                (key, value) -> {
                    IDataFilter filter = state.getResourceSet().dataFormatter.getFilter(key);
                    return filter == null || filter.check(value);
                },
                rows -> this.applyDataMap(state, rows));
    }

    /** macOS, the DataMap editor in the Swing helper process; filter checks answered here, OK applied on the client thread */
    private void openDataMapEditorHelper() {
        ResourceState state = this.selector.getResourceState();
        String[][] rowData = this.dataMapRows(state);
        String params = tw.com.c_trec.rtmr.gui.swing.SwingHelperMain.dataMapParams(this.dataMapScale(), rowData, this.dataMapSuggestions(state, rowData));
        SwingHelperClient.open("datamap", params, (cmd, args, reply) -> {
            if (cmd.equals("CHECK")) {
                String key = tw.com.c_trec.rtmr.gui.swing.SwingHelperMain.dec(args[1]);
                String value = tw.com.c_trec.rtmr.gui.swing.SwingHelperMain.dec(args[2]);
                boolean ok;
                try {
                    IDataFilter filter = state.getResourceSet().dataFormatter.getFilter(key);
                    ok = filter == null || filter.check(value);
                } catch (RuntimeException e) {
                    ok = false; // 1.12: the exception left setValueAt, the cell kept its value
                }
                reply.send("CHECKED " + args[0] + " " + (ok ? "1" : "0"));
            } else if (cmd.equals("OK")) {
                int n = Integer.parseInt(args[0]);
                String[][] rows = new String[n][3];
                for (int i = 0; i < n; ++i) {
                    for (int j = 0; j < 3; ++j) {
                        rows[i][j] = tw.com.c_trec.rtmr.gui.swing.SwingHelperMain.dec(args[1 + i * 3 + j]);
                    }
                }
                net.minecraft.client.Minecraft.getInstance().execute(() -> this.applyDataMap(state, rows));
            }
        });
    }

    private int dataMapScale() {
        int scale = jp.ngt.ngtlib.util.NGTUtilClient.getMinecraft().getWindow().getHeight() / 720;
        return (scale <= 0) ? 1 : scale;//マルチで負値になるので
    }

    /** 1.12 DataMapEditor#init: [row]{key, type, data}, sorted by key */
    private String[][] dataMapRows(ResourceState state) {
        java.util.Map<String, DataEntry> map = new java.util.TreeMap<>();//ソート用
        map.putAll(state.dataMap.getEntries());
        String[][] rowData = new String[map.size()][3];
        int i = 0;
        for (java.util.Map.Entry<String, DataEntry> entry : map.entrySet()) {
            rowData[i++] = new String[]{entry.getKey(), entry.getValue().getType().key, entry.getValue().toString()};
        }
        return rowData;
    }

    private String[][] dataMapSuggestions(ResourceState state, String[][] rowData) {
        DataFormatter formatter = state.getResourceSet().dataFormatter;
        String[][] array = new String[rowData.length][];
        for (int i = 0; i < array.length; ++i) {
            array[i] = formatter.getSuggestions(rowData[i][0]);
        }
        return array;
    }

    /** 1.12 DataMapEditor OK button */
    private void applyDataMap(ResourceState state, String[][] rows) {
        for (String[] row : rows) {
            String value = String.format("(%s)%s", row[1], row[2]);
            state.dataMap.set(row[0], value, DataMap.SYNC_FLAG | DataMap.SAVE_FLAG);
        }
        this.argField.setText(state.getArg());
        this.saveData(state);
    }

    protected boolean saveData(ResourceState state) {
        return this.selector.closeGui(state);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();

        int i0 = Mouse.getEventDWheel();
        if (i0 != 0) {
            this.scroll(this.currentScroll - (i0 > 0 ? 1 : -1));
        }
    }

    private void scroll(int par1) {
        this.currentScroll = par1;

        if (this.currentScroll < 0) {
            this.currentScroll = 0;
        } else if (this.currentScroll >= this.selectButtons.length) {
            this.currentScroll = this.selectButtons.length - 1;
        }

        this.resetButtonPos();
    }

    /**
     * ボタンの位置更新
     */
    private void resetButtonPos() {
        int i0 = (this.height / 2) - 16;

        for (int i = 0; i < this.selectButtons.length; ++i) {
            this.selectButtons[i].y = i0 + 32 * (i - this.currentScroll);
        }
    }

    /**
     * KaizPatchX GuiSelectModel#renderModel with KaizPatchX's fixed preview pose per model type (the transforms at the
     * start of KaizPatchX's ModelSet*Client#renderModelInGui), instead of AppleExtended's rotating, size-fitted
     * preview. The modelview matrix is reset as in KaizPatchX, so the model sits at the same place for every button.
     */
    public static void renderModel(ModelSetBase par1, Minecraft par2) {
        // the viewport is the whole window: its own aspect keeps the model's proportions. KaizPatchX's place is kept
        // as it is: KaizPatchX put the model's origin beyond the right edge and showed the part from the middle of the screen
        // rightwards, so widening the place by the aspect would push that part off the screen as well
        float aspect = par2.getWindow().getWidth() / (float) Math.max(1, par2.getWindow().getHeight());
        drawPreview(par1, par2, PREVIEW_FOV, aspect, () -> applyPreviewTransform(par1));
    }

    /** {@link #renderModel}'s GL setup around {@code pose}, with the projection's view angle and aspect ratio */
    public static void drawPreview(ModelSetBase par1, Minecraft par2, float fov, float aspect, Runnable pose) {
        if (!LazyConstruct.readyOrRequest(par1)) {
            return; // constructed on first use, skipped when that failed
        }
        // some model scripts leave depth writes / face culling off (seen in render diagnostics); restore the GUI's values
        boolean prevDepthMask = GpuState.getBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean prevCull = GpuState.isEnabled(GL11.GL_CULL_FACE);
        // the preview's legacy GL state (a script's brightness, lightmap, colour, lighting) does not stay in the GUI
        LegacyGL.pushAttrib();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        Project.gluPerspective(fov, aspect, 5.0F, 1000.0F);//視野角,アスペクト比,奥行きのmin, max
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        RenderHelper.enableStandardItemLighting();
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);

        pose.run();
        par1.renderModelInGui(par2);
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        RenderHelper.disableStandardItemLighting();
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glViewport(0, 0, par2.getWindow().getWidth(), par2.getWindow().getHeight());
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopMatrix();
        RenderSystem.depthMask(prevDepthMask);
        if (prevCull) RenderSystem.enableCull(); else RenderSystem.disableCull();
        RenderHelper.disableStandardItemLighting();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        LegacyGL.popAttrib();
    }

    /** the preview's view angle (KaizPatchX's) */
    public static final float PREVIEW_FOV = 80.0F;

    /** KaizPatchX's pose of a model type: where it is put (tx right +, tz toward the viewer +), turned and scaled */
    public record PreviewPose(float tx, float ty, float tz, float roll, float yaw, float scale) {
        public void turn() {
            if (this.roll != 0.0F) GL11.glRotatef(this.roll, 0.0F, 0.0F, 1.0F);
            GL11.glRotatef(this.yaw, 0.0F, 1.0F, 0.0F);
            if (this.scale != 1.0F) GL11.glScalef(this.scale, this.scale, this.scale);
        }
    }

    /** the first lines of KaizPatchX's renderModelInGui of each ModelSet*Client */
    public static PreviewPose previewPose(ModelSetBase modelSet) {
        if (modelSet instanceof ModelSetVehicleBase) {
            return new PreviewPose(11.0F, -1.0F, -12.0F, 0.0F, -65.0F, 1.2F);
        } else if (modelSet instanceof ModelSetRail || modelSet instanceof ModelSetWire || modelSet instanceof ModelSetConnector) {
            return new PreviewPose(3.0F, -2.0F, -6.0F, 10.0F, -50.0F, 1.5F);
        } else if (modelSet instanceof ModelSetSignal) {
            return new PreviewPose(3.0F, -2.0F, -10.0F, 0.0F, -50.0F, 5.0F);
        }
        // machine, ornament, container, firearm, NPC (KaizPatchX ModelSetMachineClient etc.)
        return new PreviewPose(3.0F, -1.0F, -10.0F, 0.0F, -60.0F, 1.0F);
    }

    private static void applyPreviewTransform(ModelSetBase modelSet) {
        PreviewPose p = previewPose(modelSet);
        GL11.glTranslatef(p.tx, p.ty, p.tz);
        p.turn();
    }
}
