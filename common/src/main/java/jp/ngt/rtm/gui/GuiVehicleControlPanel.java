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

import tw.com.c_trec.rtmr.gui.TrainControlPanelTab;

import jp.kaiz.kaizpatch.gui.GuiButtonWithScrollingListBox;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Keyboard;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Mouse;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderHelper;
import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.compat.gui.GuiInventoryCompat;
import tw.com.c_trec.rtmr.compat.gui.GuiContainer;
import tw.com.c_trec.rtmr.compat.gui.LegacyGui;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.util.Formation;
import jp.ngt.rtm.entity.train.util.FormationEntry;
import jp.ngt.rtm.entity.train.util.TrainState;
import jp.ngt.rtm.entity.train.util.TrainState.TrainStateType;
import jp.ngt.rtm.modelpack.cfg.VehicleBaseConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase;
import jp.ngt.rtm.modelpack.state.DataMap;
import jp.ngt.rtm.network.PacketNotice;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Train control panel.
 * KaizPatchX {@code GuiTrainControlPanel} (1.7.10). Differences from the AppleExtended panel this file held before, all
 * following KaizPatchX:
 * <ul>
 *   <li>destination / announcement / custom buttons are {@link GuiButtonWithScrollingListBox} (label from the live state,
 *       a click opens the KaizPatchX list box under the button, the list stays open after a pick); the mouse wheel over
 *       a setting button or a custom button switches its value directly (KaizPatchX handleMouseInput); right click only
 *       plays the click sound;</li>
 *   <li>the destination row exists only when the train has a rollsign texture, the announcement row only when
 *       {@code sound_Announcement} is set; rows at y 52 / 76 / 100;</li>
 *   <li>no ATS button (KaizPatchX has none; ATSAssistMod is not included);</li>
 *   <li>door buttons: KaizPatchX's left/right mapping from the cab direction (and the train direction when toggling);</li>
 *   <li>F over a custom button copies its value to every car of the formation (KaizPatchX: the hovered button);</li>
 *   <li>the tab page buttons only change the page (A also re-selected the tab);</li>
 *   <li>the panel only opens for trains (EntityTrainBase), see RTMGuiHandler / RTMKeyHandlerClient.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
// GuiContainer, not 1.12's InventoryEffectRenderer: the driving panel lists no potion effects (they sat over its left door button)
public class GuiVehicleControlPanel extends GuiContainer {
    // the 1.12-layout copy (vanilla 1.20.1 tabs.png has 26 px wide tabs, 1.12 had 28)
    private static final ResourceLocation tabTexture = tw.com.c_trec.rtmr.compat.gui.LegacyGuiTextures.TABS;
    private static final int CUSTOM_BUTTOM_ID = 2000;

    private int selectedTabIndex = TabTrainControlPanel.TAB_Inventory.getTabIndex();
    private float currentScroll;
    private boolean isScrolling;
    private boolean wasClicking;
    private List<Slot> slotsList;
    private Slot slot;
    private static int tabPage = 0;
    private int maxPages = 0;

    protected final EntityTrainBase train;
    /** the same object as {@link #train} (kept for code that used the AppleExtended field) */
    protected final EntityTrainBase vehicle;
    protected final Player player;
    protected final ModelSetVehicleBase<VehicleBaseConfig> modelset;

    private GuiButton buttonChunkLoader;
    private GuiButtonWithScrollingListBox buttonDestination;
    private GuiButtonWithScrollingListBox buttonAnnouncement;
    private final GuiButton[] buttonDirection = new GuiButton[3];
    /**
     * 0:R, L:1
     */
    private final GuiButtonDoor[] buttonDoor = new GuiButtonDoor[2];

    /** {@link TrainControlPanelTab} content factories by tab index */
    private static final java.util.Map<Integer, java.util.function.Supplier<? extends TrainControlPanelTab>> TAB_CONTENTS = new java.util.concurrent.ConcurrentHashMap<>();
    /** content of the selected add-on tab, null on RTM's tabs */
    private TrainControlPanelTab tabContent;
    private final TrainControlPanelTab.Context tabContext = new TabContext();

    public static void registerTabContent(TabTrainControlPanel tab, java.util.function.Supplier<? extends TrainControlPanelTab> factory) {
        TAB_CONTENTS.put(tab.getTabIndex(), factory);
    }

    @SuppressWarnings("unchecked")
    public GuiVehicleControlPanel(ContainerTrainControlPanel par1) {
        super(par1);
        this.train = (EntityTrainBase) par1.vehicle;
        this.vehicle = this.train;
        this.player = par1.player;
        this.modelset = (ModelSetVehicleBase<VehicleBaseConfig>) par1.vehicle.getResourceState().getResourceSetNow(); // kept
        this.player.containerMenu = this.inventorySlots;
        this.allowUserInput = true;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (this.tabContent != null) {
            this.tabContent.tick(this.tabContext);
        }
    }

    @Override
    public void initGui() {
        super.initGui();

        this.buttonList.clear();
        this.setCurrentTab(TabTrainControlPanel.tabArray[this.selectedTabIndex]);
        int tabCount = TabTrainControlPanel.tabArray.length;
        if (tabCount > 12) {
            this.buttonList.add(new GuiButton(101, this.guiLeft, this.guiTop - 50, 20, 20, "<"));
            this.buttonList.add(new GuiButton(102, this.guiLeft + this.xSize - 20, this.guiTop - 50, 20, 20, ">"));
            this.maxPages = ((tabCount - 12) / 10) + 1;
        }
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
    }

    private void setCurrentTab(TabTrainControlPanel tab) {
        if (tab == null) {
            return;
        }

        this.selectedTabIndex = tab.getTabIndex();
        this.tabContent = null;
        ContainerTrainControlPanel containerTrain = (ContainerTrainControlPanel) this.inventorySlots;
        this.dragSplittingSlots.clear();

        if (this.slotsList == null) {
            this.slotsList = containerTrain.getAllSlots();//ぬるぽ回避
        }

        if (tab == TabTrainControlPanel.TAB_Inventory) {
            containerTrain.slots.clear();
            containerTrain.slots.addAll(this.slotsList);

            this.buttonList.clear();
        } else if (tab == TabTrainControlPanel.TAB_Setting) {
            this.initInventorySlot(containerTrain);

            this.buttonList.clear();
            //wMax:168
            TrainStateType t0 = TrainStateType.State_InteriorLight;
            this.buttonList.add(new GuiButton(124, this.guiLeft + 4, this.guiTop + 4, 82, 20, this.getFormattedText(t0.id, this.train.getTrainStateData(t0.id))));
            this.buttonList.add(new GuiButton(125, this.guiLeft + 90, this.guiTop + 4, 82, 20, this.getFormattedText(5, this.train.getTrainStateData(5))));
            this.buttonList.add(new GuiButton(126, this.guiLeft + 4, this.guiTop + 28, 82, 20, this.getFormattedText(6, this.train.getTrainStateData(6))));

            int i0 = this.train.getTrainStateData(TrainStateType.State_Direction.id);
            for (int j = 0; j < 3; ++j) {
                this.buttonDirection[j] = new GuiButton(140 + j, this.guiLeft + 91 + 27 * j, this.guiTop + 28, 27, 20, this.getFormattedText(TrainStateType.State_Direction.id, (byte) j));
                this.buttonList.add(this.buttonDirection[j]);
                if (j == i0) {
                    this.buttonDirection[j].enabled = false;
                }
            }

            this.buttonChunkLoader = new GuiButton(127, this.guiLeft + 28, this.guiTop + 52, 120, 20, this.getFormattedText(7, this.train.getTrainStateData(7)));
            this.buttonList.add(this.buttonChunkLoader);
            this.buttonList.add(new GuiButton(110, this.guiLeft + 4, this.guiTop + 52, 20, 20, "<"));
            this.buttonList.add(new GuiButton(111, this.guiLeft + 152, this.guiTop + 52, 20, 20, ">"));

            // KaizPatchX: ModelSetVehicleBaseClient#rollsignTexture != null (the train has a rollsign texture)
            if (this.modelset.rollsignTexture != null) {
                this.buttonDestination = new GuiButtonWithScrollingListBox(128, this.guiLeft + 28, this.guiTop + 76, 120, 20,
                        () -> (int) this.train.getTrainStateData(8),
                        Arrays.asList(this.modelset.getConfig().rollsignNames),
                        I18n.get("state.destination") + " %s",
                        data -> this.sendTrainState(8, (byte) data));
                this.buttonList.add(this.buttonDestination);
                this.buttonList.add(new GuiButton(112, this.guiLeft + 4, this.guiTop + 76, 20, 20, "<"));
                this.buttonList.add(new GuiButton(113, this.guiLeft + 152, this.guiTop + 76, 20, 20, ">"));
            }

            if (this.modelset.getConfig().sound_Announcement != null) {
                this.buttonAnnouncement = new GuiButtonWithScrollingListBox(129, this.guiLeft + 28, this.guiTop + 100, 120, 20,
                        () -> (int) this.train.getTrainStateData(9),
                        Arrays.stream(this.modelset.getConfig().sound_Announcement).map(s -> s[0]).collect(Collectors.toList()),
                        I18n.get("state.announcement") + " %s",
                        data -> this.sendTrainState(9, (byte) data));
                this.buttonList.add(this.buttonAnnouncement);
                this.buttonList.add(new GuiButton(114, this.guiLeft + 4, this.guiTop + 100, 20, 20, "<"));
                this.buttonList.add(new GuiButton(115, this.guiLeft + 152, this.guiTop + 100, 20, 20, ">"));
            }
        } else if (tab == TabTrainControlPanel.TAB_Function) {
            this.initInventorySlot(containerTrain);

            this.buttonList.clear();

            String[][] buttons = this.getCustomButtons();
            String[] tips = this.getCustomButtonTips();
            for (int i = 0; i < buttons.length; ++i) {
                final int index = i;
                int x = this.guiLeft + 4 + (i % 3) * (54 + 3);
                int y = this.guiTop + 4 + (i / 3) * (20 + 4);
                GuiButtonWithScrollingListBox button = new GuiButtonWithScrollingListBox(CUSTOM_BUTTOM_ID + i, x, y, 54, 20,
                        () -> this.getDataMap().getInt("Button" + index),
                        Arrays.asList(buttons[i]),
                        "%s",
                        data -> this.getDataMap().setInt("Button" + index, data, 3));
                button.addTips(tips[i]);
                this.buttonList.add(button);
            }
        } else if (tab == TabTrainControlPanel.TAB_Formation) {
            this.initInventorySlot(containerTrain);

            this.buttonList.clear();

            Formation formation = this.train.getFormation();
            if (formation != null) {
                for (int i = 0; i < formation.size(); ++i) {
                    FormationEntry entry = formation.get(i);
                    if (entry == null) {
                        continue;
                    }
                    int v = i == 0 ? 0 : (i == formation.size() - 1 ? 2 : 1);
                    int x = this.guiLeft + 8 + (i % 5) * 32;
                    int y = this.guiTop + 25 + (i / 5) * 32;
                    this.buttonList.add(new GuiButtonFormation(200 + i, entry, x, y, v));
                }
            }
            //Screen:162*128
        } else if (TAB_CONTENTS.containsKey(tab.getTabIndex())) {
            // add-on tab
            this.initInventorySlot(containerTrain);
            this.buttonList.clear();
            this.tabContent = TAB_CONTENTS.get(tab.getTabIndex()).get();
            this.tabContent.init(this.tabContext);
        }

        this.buttonDoor[0] = new GuiButtonDoor(300, this.guiLeft + this.xSize + 20, this.guiTop + 20, 64, 80);
        this.buttonDoor[1] = new GuiButtonDoor(301, this.guiLeft - 84, this.guiTop + 20, 64, 80);
        int state = this.train.getTrainStateData(TrainStateType.State_Door.id);
        boolean r = (state & 1) == 1;
        boolean l = (state & 2) == 2;
        // KaizPatchX uses 0 here (not getTrainDirection) when the panel is opened
        int trainDir = 0;
        int cabDir = this.train.getCabDirection();
        int xor = trainDir ^ cabDir;
        boolean dir = (xor & 1) == 0;
        this.buttonDoor[0].opened = dir ? l : r;
        this.buttonDoor[1].opened = dir ? r : l;
        this.buttonList.add(this.buttonDoor[0]);
        this.buttonList.add(this.buttonDoor[1]);

        this.currentScroll = 0.0F;
        this.sendTabPacket(this.selectedTabIndex);
    }

    private void initInventorySlot(ContainerTrainControlPanel containerTrain) {
        containerTrain.slots.clear();
        for (int i = 0; i < 9; ++i) {
            Slot slot = new Slot(this.player.getInventory(), i, 8 + i * 18, 142);
            slot.index = containerTrain.slots.size();
            containerTrain.slots.add(slot);
        }
    }

    private void sendTabPacket(int tabIndex) {
        String s = "setTrainTab," + tabIndex;
        RTMCore.NETWORK_WRAPPER.sendToServer(new PacketNotice(PacketNotice.Side_SERVER, s, this.player));
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int p_146979_1_, int p_146979_2_) {
        TabTrainControlPanel tab = TabTrainControlPanel.tabArray[this.selectedTabIndex];
        if (tab != null) {
            GL11.glDisable(GL11.GL_BLEND);
        }
        if (this.tabContent != null) {
            this.tabContent.drawForeground(this.tabContext, p_146979_1_, p_146979_2_);
        }
    }

    @Override
    protected void mouseClicked(int par1, int par2, int par3) throws IOException {
        if (par3 == 0) {
            int l = par1 - this.guiLeft;
            int i1 = par2 - this.guiTop;
            TabTrainControlPanel[] tabs = TabTrainControlPanel.tabArray;
            for (TabTrainControlPanel tab : tabs) {
                if (tab != null && this.func_147049_a(tab, l, i1)) {
                    return;
                }
            }
        } else if (par3 == 1) {
            for (GuiButton guibutton : new ArrayList<>(this.buttonList)) {
                if (guibutton.mousePressed(this.mc, par1, par2)) {
                    guibutton.playPressSound(this.mc.getSoundManager());
                }
            }
            return;
        }

        super.mouseClicked(par1, par2, par3);
    }

    @Override
    protected void mouseReleased(int par1, int par2, int par3) {
        if (par3 == 0) {
            int l = par1 - this.guiLeft;
            int i1 = par2 - this.guiTop;
            TabTrainControlPanel[] tabs = TabTrainControlPanel.tabArray;
            for (TabTrainControlPanel tab : tabs) {
                if (tab != null && this.func_147049_a(tab, l, i1)) {
                    this.setCurrentTab(tab);
                    return;
                }
            }
        }

        super.mouseReleased(par1, par2, par3);
    }

    private boolean needsScrollBars() {
        return false;
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int i = Mouse.getEventDWheel();

        if (i != 0 && this.needsScrollBars()) {
            int j = 0;
            i = i > 0 ? 1 : -1;

            this.currentScroll = (float) ((double) this.currentScroll - (double) i / (double) j);

            if (this.currentScroll < 0.0F) {
                this.currentScroll = 0.0F;
            } else if (this.currentScroll > 1.0F) {
                this.currentScroll = 1.0F;
            }
        }
        if (i != 0 && this.tabContent != null && this.tabContent.mouseScrolled(this.tabContext, Mouse.getEventX(), Mouse.getEventY(), i > 0 ? 1 : -1)) {
            return;
        }
        if (i != 0) {
            int i0 = (i > 0) ? -1 : 1;
            this.buttonList.stream()
                    .filter(GuiButton::isMouseOver)
                    .findFirst()
                    .ifPresent(button -> {
                        int id, data, prevData;
                        if (button.id >= 124 && button.id <= 129) {
                            id = button.id - 120;
                            if (button.id == 124) {
                                id = TrainStateType.State_InteriorLight.id;
                            }
                            prevData = this.train.getTrainStateData(id);
                            data = prevData + i0;
                        } else if (button.id >= CUSTOM_BUTTOM_ID) {
                            int index = button.id - CUSTOM_BUTTOM_ID;
                            String[] sa = this.getCustomButtons()[index];
                            int nowValue = this.getDataMap().getInt("Button" + index);
                            int val = nowValue + i0;
                            if (val >= sa.length) {
                                val = 0;
                            } else if (val < 0) {
                                val = sa.length - 1;
                            }
                            button.playPressSound(this.mc.getSoundManager());
                            this.getDataMap().setInt("Button" + index, val, 3);
                            return;
                        } else {
                            return;
                        }

                        TrainStateType stateType = TrainState.getStateType(id);
                        int min, max;
                        if (stateType == TrainStateType.State_Destination) {
                            String[] rollSignNames = this.modelset.getConfig().rollsignNames;
                            min = 0;
                            max = rollSignNames != null ? rollSignNames.length - 1 : 0;
                        } else if (stateType == TrainStateType.State_Announcement) {
                            String[][] announce = this.modelset.getConfig().sound_Announcement;
                            min = 0;
                            max = announce != null ? announce.length - 1 : 0;
                        } else {
                            min = stateType.min;
                            max = stateType.max;
                        }
                        data = data < min ? max : data > max ? min : data;
                        if (prevData != data) {
                            this.sendTrainState(id, (byte) data);
                            button.playPressSound(this.mc.getSoundManager());
                            button.displayString = this.getFormattedText(id, (byte) data);
                        }
                    });
        }
    }

    @Override
    public void drawScreen(int par1, int par2, float par3) {
        boolean flag = Mouse.isButtonDown(0);
        int i1 = this.guiLeft + 175;
        int j1 = this.guiTop + 18;
        int k1 = i1 + 14;
        int l1 = j1 + 112;

        if (!this.wasClicking && flag && par1 >= i1 && par2 >= j1 && par1 < k1 && par2 < l1) {
            this.isScrolling = this.needsScrollBars();
        }

        if (!flag) {
            this.isScrolling = false;
        }

        this.wasClicking = flag;

        if (this.isScrolling) {
            this.currentScroll = ((float) (par2 - j1) - 7.5F) / ((float) (l1 - j1) - 15.0F);

            if (this.currentScroll < 0.0F) {
                this.currentScroll = 0.0F;
            } else if (this.currentScroll > 1.0F) {
                this.currentScroll = 1.0F;
            }
        }

        super.drawScreen(par1, par2, par3);

        TabTrainControlPanel[] tabs = TabTrainControlPanel.tabArray;
        int start = tabPage * 10;
        int i2 = Math.min(tabs.length, ((tabPage + 1) * 10) + 2);
        if (tabPage != 0) {
            start += 2;
        }
        boolean rendered = Arrays.stream(tabs, start, i2)
                .filter(Objects::nonNull)
                .anyMatch(tab -> this.renderCreativeInventoryHoveringText(tab, par1, par2));

        if (!rendered) {
            this.renderCreativeInventoryHoveringText(TabTrainControlPanel.TAB_Inventory, par1, par2);
        }

        if (this.slot != null && this.selectedTabIndex == TabTrainControlPanel.TAB_Inventory.getTabIndex() && this.isPointInRegion(this.slot.x, this.slot.y, 16, 16, par1, par2)) {
            this.drawHoveringText(I18n.get("inventory.binSlot"), par1, par2);
        }

        if (this.maxPages != 0) {
            String page = String.format("%d / %d", tabPage + 1, maxPages + 1);
            int width = this.fontRenderer.getStringWidth(page);
            GL11.glDisable(GL11.GL_LIGHTING);
            this.zLevel = 300.0F;
            this.itemRender.zLevel = 300.0F;
            this.fontRenderer.drawString(page, this.guiLeft + (this.xSize / 2) - (width / 2), this.guiTop - 44, -1);
            this.zLevel = 0.0F;
            this.itemRender.zLevel = 0.0F;
        }

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(GL11.GL_LIGHTING);
    }

    @Override
    protected void keyTyped(char par1, int par2) throws IOException {
        super.keyTyped(par1, par2);
        if (par2 == Keyboard.KEY_F) {
            this.buttonList.stream()
                    .filter(button -> button.id >= CUSTOM_BUTTOM_ID)
                    .filter(GuiButton::isMouseOver)
                    .findFirst()
                    .ifPresent(button -> {
                        int index = button.id - CUSTOM_BUTTOM_ID;
                        int val = this.getDataMap().getInt("Button" + index);

                        Formation formation = this.train.getFormation();
                        if (formation != null) {
                            Arrays.stream(formation.entries)
                                    .filter(Objects::nonNull)
                                    .map(entry -> entry.train)
                                    .filter(Objects::nonNull)
                                    .forEach(train -> train.getResourceState().getDataMap().setInt("Button" + index, val, 3));
                            button.playPressSound(this.mc.getSoundManager());
                        }
                    });
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float par1, int par2, int par3) {
        // 1.7.10 GuiContainer#drawScreen drew the default background itself (1.12 leaves it to the subclass)
        this.drawDefaultBackground();

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        RenderHelper.enableGUIStandardItemLighting();
        TabTrainControlPanel tab = TabTrainControlPanel.tabArray[this.selectedTabIndex];
        TabTrainControlPanel[] tabs = TabTrainControlPanel.tabArray;

        int start = tabPage * 10;
        int k = Math.min(tabs.length, ((tabPage + 1) * 10 + 2));
        if (tabPage != 0) start += 2;

        for (int l = start; l < k; ++l) {
            TabTrainControlPanel tab1 = tabs[l];
            LegacyGui.bindTexture(tabTexture);
            if (tab1 == null) {
                continue;
            }
            if (tab1.getTabIndex() != this.selectedTabIndex) {
                this.renderTabItem(tab1);
            }
        }

        if (tabPage != 0 && tab != TabTrainControlPanel.TAB_Inventory) {
            LegacyGui.bindTexture(tabTexture);
            this.renderTabItem(TabTrainControlPanel.TAB_Inventory);
        }

        LegacyGui.bindTexture(tab.getTexture());

        this.drawTexturedModalRect(this.guiLeft - 1, this.guiTop - 1, 0, 0, this.xSize, this.ySize);//ズレ修正x-1,y-1
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        LegacyGui.bindTexture(tabTexture);

        if (tab.getTabPage() != tabPage) {
            if (tab != TabTrainControlPanel.TAB_Inventory) {
                return;
            }
        }

        this.renderTabItem(tab);

        if (tab == TabTrainControlPanel.TAB_Inventory) {
            GuiInventoryCompat.drawEntityOnScreen(this.guiLeft + 51, this.guiTop + 75, 30, (float) (this.guiLeft + 51 - par2), (float) (this.guiTop + 75 - 50 - par3), this.mc.player);
        }
    }

    protected boolean func_147049_a(TabTrainControlPanel tab, int x, int y) {
        if (tab.getTabPage() != tabPage) {
            if (tab != TabTrainControlPanel.TAB_Inventory) {
                return false;
            }
        }

        int k = tab.getTabColumn();
        int l = 28 * k;

        if (k == 5) {
            l = this.xSize - 28 + 2;
        } else if (k > 0) {
            l += k;
        }

        int i1 = tab.isTabInFirstRow() ? -32 : this.ySize;

        return x >= l && x <= l + 28 && y >= i1 && y <= i1 + 32;
    }

    protected boolean renderCreativeInventoryHoveringText(TabTrainControlPanel tab, int par2, int par3) {
        int k = tab.getTabColumn();
        int l = 28 * k;

        if (k == 5) {
            l = this.xSize - 28 + 2;
        } else if (k > 0) {
            l += k;
        }

        int i1 = tab.isTabInFirstRow() ? -32 : this.ySize;

        if (this.isPointInRegion(l + 3, i1 + 3, 23, 27, par2, par3)) {
            this.drawHoveringText(I18n.get(tab.getTranslatedTabLabel()), par2, par3);
            return true;
        } else {
            return false;
        }
    }

    protected void renderTabItem(TabTrainControlPanel tab) {
        boolean flag = tab.getTabIndex() == this.selectedTabIndex;
        boolean flag1 = tab.isTabInFirstRow();
        int i = tab.getTabColumn();
        int j = i * 28;
        int k = 0;
        int l = this.guiLeft + 28 * i;
        int i1 = this.guiTop;
        byte b0 = 32;

        if (flag) {
            k += 32;
        }

        if (i == 5) {
            l = this.guiLeft + this.xSize - 28;
        } else if (i > 0) {
            l += i;
        }

        if (flag1) {
            i1 -= 28;
        } else {
            k += 64;
            i1 += this.ySize - 4;
        }

        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor3f(1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_BLEND);
        this.drawTexturedModalRect(l, i1, j, k, 28, b0);
        this.zLevel = 100.0F;
        this.itemRender.zLevel = 100.0F;
        l += 6;
        i1 += 8 + (flag1 ? 1 : -1);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        ItemStack itemstack = tab.getIconItemStack();
        this.itemRender.renderItemAndEffectIntoGUI(itemstack, l, i1);
        this.itemRender.renderItemOverlayIntoGUI(this.fontRenderer, itemstack, l, i1, "");
        GL11.glDisable(GL11.GL_LIGHTING);
        this.itemRender.zLevel = 0.0F;
        this.zLevel = 0.0F;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (this.tabContent != null && this.tabContent.actionPerformed(this.tabContext, button)) {
            return;
        }
        if (button.id == 1) {
            this.mc.setScreen(new net.minecraft.client.gui.screens.achievement.StatsScreen(this, this.mc.player.getStats()));
        }

        if (button.id == 101) {
            tabPage = Math.max(tabPage - 1, 0);
        }

        if (button.id == 102) {
            tabPage = Math.min(tabPage + 1, maxPages);
        }

        if ((button.id >= 110 && button.id <= 115) || (button.id >= 124 && button.id <= 129) || (button.id >= 140 && button.id <= 142)) {
            int i0;
            int i1;

            if (button.id == 110)//ChunkLoader
            {
                i0 = 7;
                i1 = this.train.getTrainStateData(i0) - 1;
            } else if (button.id == 111)//ChunkLoader
            {
                i0 = 7;
                i1 = this.train.getTrainStateData(i0) + 1;
            } else if (button.id == 112)//行先
            {
                i0 = 8;
                i1 = this.train.getTrainStateData(i0) - 1;
                if (i1 < 0) {
                    i1 = this.modelset.getConfig().rollsignNames.length - 1;
                }
            } else if (button.id == 113)//行先
            {
                i0 = 8;
                i1 = this.train.getTrainStateData(i0) + 1;
                if (i1 >= this.modelset.getConfig().rollsignNames.length) {
                    i1 = 0;
                }
            } else if (button.id == 114)//車内放送
            {
                String[][] announce = this.modelset.getConfig().sound_Announcement;
                i0 = 9;
                i1 = this.train.getTrainStateData(i0) - 1;
                if (announce != null && i1 < 0) {
                    i1 = announce.length - 1;
                }
            } else if (button.id == 115)//車内放送
            {
                String[][] announce = this.modelset.getConfig().sound_Announcement;
                i0 = 9;
                i1 = this.train.getTrainStateData(i0) + 1;
                if (announce != null && i1 >= announce.length) {
                    i1 = 0;
                }
            } else if (button.id == 128) {
                return;
            } else if (button.id == 129) {
                return;
            } else if (button.id <= 129) {
                i0 = button.id - 120;
                if (button.id == 124) {
                    i0 = TrainStateType.State_InteriorLight.id;
                }
                i1 = this.train.getTrainStateData(i0) + 1;
            } else {
                i0 = TrainStateType.State_Direction.id;
                i1 = button.id - 140;
                for (int i = 0; i < 3; ++i) {
                    this.buttonDirection[i].enabled = i != i1;
                }
            }

            TrainStateType stateType = TrainState.getStateType(i0);
            int i2 = i1 < stateType.min ? stateType.max : (i1 > stateType.max ? stateType.min : i1);
            this.sendTrainState(i0, (byte) i2);

            if (button.id == 110 || button.id == 111) {
                this.buttonChunkLoader.displayString = this.getFormattedText(i0, (byte) i2);
            } else if (button.id == 112 || button.id == 113) {
            } else if (button.id == 114 || button.id == 115) {
            } else {
                button.displayString = this.getFormattedText(i0, (byte) i2);
            }
        }

        if (button.id == 300 || button.id == 301) {
            ((GuiButtonDoor) button).opened ^= true;
            int r = (this.buttonDoor[0].opened ? 1 : 0);
            int l = (this.buttonDoor[1].opened ? 1 : 0);
            // KaizPatchX's state turned into the car's own state (DoorSides), as the
            // port's Formation expects; sent unturned, the buttons swapped on a car running direction 1
            int state = tw.com.c_trec.rtmr.train.DoorSides.panelState(r, l, this.train.getTrainDirection(), this.train.getCabDirection());
            // KaizPatchX train.setTrainStateData (client-side copy); the port's state lives in the DataMap, so the
            // local copy is written without the sync flag (the server value arrives with the sync below)
            this.getDataMap().setInt(TrainStateType.State_Door.toString(), (byte) state, DataMap.SAVE_FLAG);
            this.sendTrainState(TrainStateType.State_Door.id, (byte) state);
            TrainState type = TrainState.Door_Close;
            switch (state) {
                case 0:
                    type = TrainState.Door_Close;
                    break;
                case 1:
                    type = TrainState.Door_OpenRight;
                    break;
                case 2:
                    type = TrainState.Door_OpenLeft;
                    break;
                case 3:
                    type = TrainState.Door_OpenAll;
                    break;
            }
            jp.ngt.rtm.entity.npc.macro.MacroRecorder.INSTANCE.recDoor(this.train.level(), type);
        }
    }

    private void sendTrainState(int id, byte data) {
        this.train.syncTrainStateData(id, data);
    }

    protected String getFormattedText(int par1, byte par2) {
        TrainStateType stateType = TrainState.getStateType(par1);
        if (stateType == TrainStateType.State_ChunkLoader) {
            String s = "state." + stateType.stateName;
            return I18n.get(s) + par2;
        } else if (stateType == TrainStateType.State_Destination) {
            if (par2 >= this.modelset.getConfig().rollsignNames.length) {
                par2 = (byte) (this.modelset.getConfig().rollsignNames.length - 1);
            }
            String s = "state." + stateType.stateName;
            return I18n.get(s) + " " + this.modelset.getConfig().rollsignNames[par2];
        } else if (stateType == TrainStateType.State_Announcement) {
            String s = "state." + stateType.stateName;
            String[][] sa = this.modelset.getConfig().sound_Announcement;
            if (sa != null && par2 < sa.length) {
                return I18n.get(s) + " " + sa[par2][0];
            }
            return I18n.get(s) + " null";
        } else {
            String s = "state." + stateType.stateName + "." + TrainState.getState(par1, par2).stateName;
            return I18n.get(s);
        }
    }

    private DataMap getDataMap() {
        return this.train.getResourceState().getDataMap();
    }

    private String[][] getCustomButtons() {
        return this.modelset.getConfig().customButtons;
    }

    private String[] getCustomButtonTips() {
        return this.modelset.getConfig().customButtonTips;
    }

    /** what an add-on tab sees of the panel */
    private final class TabContext implements TrainControlPanelTab.Context {
        @Override
        public int left() {
            return GuiVehicleControlPanel.this.guiLeft;
        }

        @Override
        public int top() {
            return GuiVehicleControlPanel.this.guiTop;
        }

        @Override
        public int width() {
            return GuiVehicleControlPanel.this.xSize;
        }

        @Override
        public int height() {
            return GuiVehicleControlPanel.this.ySize;
        }

        @Override
        public EntityTrainBase train() {
            return GuiVehicleControlPanel.this.train;
        }

        @Override
        public Player player() {
            return GuiVehicleControlPanel.this.player;
        }

        @Override
        public FontRenderer font() {
            return GuiVehicleControlPanel.this.fontRenderer;
        }

        @Override
        public <T extends GuiButton> T addButton(T button) {
            GuiVehicleControlPanel.this.buttonList.add(button);
            return button;
        }

        @Override
        public void reinit() {
            TrainControlPanelTab content = GuiVehicleControlPanel.this.tabContent;
            if (content != null) {
                GuiVehicleControlPanel.this.buttonList.removeIf(b -> !(b instanceof GuiButtonDoor));
                content.init(this);
            }
        }
    }

    private class GuiButtonFormation extends GuiButton {
        private final FormationEntry car;
        private final int v;

        public GuiButtonFormation(int id, FormationEntry entry, int posX, int posY, int posV) {
            super(id, posX, posY, 32, 16, String.valueOf(entry.entryId + 1));
            this.car = entry;
            this.v = posV;
        }

        @Override
        public void drawButton(Minecraft mc, int x, int y, float ptick) {
            if (!this.visible) {
                return;
            }

            LegacyGui.bindTexture(TabTrainControlPanel.TAB_Formation.getTexture());
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            int u = this.car.train.isControlCar() ? 1 : 0;
            this.hovered = x >= this.x && y >= this.y && x < this.x + this.width && y < this.y + this.height;
            this.drawTexturedModalRect(this.x, this.y, 192 + u * 32, this.v * 16, this.width, this.height);
            this.mouseDragged(mc, x, y);

            //プレーヤー位置の矢印
            if (this.car.train.getFirstPassenger() == mc.player) {
                this.drawTexturedModalRect(this.x + 12, this.y - 16, 180, 0, 10, 16);
            }

            this.drawCenteredString(FontRenderer.get(), this.displayString, this.x + this.width / 2, this.y + 2, 0x000000);
        }

        @Override
        public boolean mousePressed(Minecraft mx, int x, int y) {
            if (super.mousePressed(mc, x, y)) {
                if (y - this.y < 12) {
                } else {
                    if (x - this.x < 12) {
                        //台車クリックで連結解除
                    } else {
                    }
                }
                return true;
            }
            return false;
        }
    }
}
