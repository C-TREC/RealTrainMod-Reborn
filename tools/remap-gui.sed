# 1.12 GUI API -> jp.ngt.rtm.compat.gui (apply after remap.sed to ported GUI sources). Methods are fixed by hand.
s/import net\.minecraft\.client\.gui\.\(GuiButton\|GuiScreen\|GuiTextField\|Gui\|FontRenderer\|ScaledResolution\);/import jp.ngt.rtm.compat.gui.\1;/g
s/import net\.minecraft\.client\.gui\.inventory\.GuiContainer;/import jp.ngt.rtm.compat.gui.GuiContainer;/g
s/import net\.minecraft\.client\.renderer\.InventoryEffectRenderer;/import jp.ngt.rtm.compat.gui.InventoryEffectRenderer;/g
s/import net\.minecraft\.client\.renderer\.RenderItem;/import jp.ngt.rtm.compat.gui.RenderItem;/g
s/import net\.minecraft\.client\.renderer\.\(RenderHelper\|GlStateManager\);/import jp.ngt.ngtlib.renderer.compat.\1;/g
s/import org\.lwjgl\.input\.\(Mouse\|Keyboard\);/import jp.ngt.ngtlib.renderer.compat.\1;/g
s/import org\.lwjgl\.util\.glu\.Project;/import jp.ngt.ngtlib.renderer.compat.Project;/g
s/import net\.minecraft\.client\.resources\.I18n;/import net.minecraft.client.resources.language.I18n;/g
s/\bI18n\.format(/I18n.get(/g
s/import net\.minecraft\.inventory\.Container;/import jp.ngt.rtm.compat.gui.LegacyContainer;/g
s/extends Container\b/extends LegacyContainer/g
s/import net\.minecraft\.inventory\.IInventory;/import net.minecraft.world.Container;/g
s/\bIInventory\b/Container/g
s/import net\.minecraft\.inventory\.\(Slot\|ClickType\);/import net.minecraft.world.inventory.\1;/g
s/import net\.minecraft\.entity\.player\.InventoryPlayer;/import net.minecraft.world.entity.player.Inventory;/g
s/\bInventoryPlayer\b/Inventory/g
s/import net\.minecraft\.client\.audio\.SoundHandler;/import net.minecraft.client.sounds.SoundManager;/g
s/\bSoundHandler\b/SoundManager/g
s/\.getSoundHandler()/.getSoundManager()/g
s/\.displayGuiScreen(/.setScreen(/g
s/\bmc\.currentScreen\b/mc.screen/g
s/\(this\.\)\?mc\.fontRenderer\b/FontRenderer.get()/g
s/NGTUtilClient\.getMinecraft()\.fontRenderer\b/FontRenderer.get()/g
s/\(this\.\)\?mc\.getTextureManager()\.bindTexture(/LegacyGui.bindTexture(/g
s/\bmc\.displayWidth\b/mc.getWindow().getWidth()/g
s/\bmc\.displayHeight\b/mc.getWindow().getHeight()/g
s/\bmc\.setIngameFocus()/mc.mouseHandler.grabMouse()/g
s/\bmc\.world\b/mc.level/g
s/\([pP]layer\)\.inventory\b/\1.getInventory()/g
s/\([pP]layer\)\.capabilities\.isCreativeMode/\1.getAbilities().instabuild/g
s/\.slotNumber\b/.index/g
s/\.getHasStack()/.hasItem()/g
s/\.onSlotChanged()/.setChanged()/g
s/\.getSizeInventory()/.getContainerSize()/g
s/\.getStackInSlot(/.getItem(/g
s/\.setInventorySlotContents(/.setItem(/g
s/\.isUsableByPlayer(/.stillValid(/g
s/\.openInventory(/.startOpen(/g
s/\.closeInventory(/.stopOpen(/g
s/\.markDirty()/.setChanged()/g
s/\.getInventoryStackLimit()/.getMaxStackSize()/g
s/\.getDisplayName()/.getHoverName().getString()/g
s/import net\.minecraftforge\.fml\.relauncher\.Side;//g
s/OpenGlHelper\.glBlendFunc(\([^,]*\),\([^,]*\),[^,]*,[^)]*)/GL11.glBlendFunc(\1,\2)/g
/import net\.minecraft\.client\.renderer\.OpenGlHelper;/d
s/import net\.minecraft\.util\.ChatAllowedCharacters;/import jp.ngt.rtm.compat.gui.GuiTextField;/g
s/ChatAllowedCharacters\.\(filterAllowedCharacters\|isAllowedCharacter\)(/GuiTextField.\1(/g
s/getMinecraft()\.displayWidth\b/getMinecraft().getWindow().getWidth()/g
s/getMinecraft()\.displayHeight\b/getMinecraft().getWindow().getHeight()/g
s/Minecraft\.getSystemTime()/LegacyGui.systemTime()/g
s/\.gameSettings\.touchscreen\b/.options.touchscreen().get()/g
s/\.gameSettings\b/.options/g
s/[A-Za-z0-9_.]*\(([A-Za-z0-9_.]*)\)\?\.getTextureManager()\.bindTexture(/LegacyGui.bindTexture(/g
s/\b\(mc\|par1\|minecraft\)\.getRenderItem()/RenderItem.get()/g
s/import net\.minecraft\.client\.renderer\.\(Tessellator\|BufferBuilder\);/import jp.ngt.ngtlib.renderer.compat.\1;/g
s/import net\.minecraft\.client\.renderer\.vertex\.DefaultVertexFormats;/import jp.ngt.ngtlib.renderer.compat.DefaultVertexFormats;/g
s/import net\.minecraftforge\.fml\.client\.GuiScrollingList;/import jp.ngt.rtm.compat.gui.GuiScrollingList;/g
