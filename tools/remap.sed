# MCP 1.12.2 -> Mojang 1.20.4 class renames (imports + simple names). Methods are fixed by hand per compiler error.
s/net\.minecraftforge\.fml\.relauncher\.SideOnly/net.fabricmc.api.Environment/g
s/net\.minecraftforge\.fml\.relauncher\.Side;/net.fabricmc.api.EnvType;/g
s/@SideOnly(Side\.CLIENT)/@Environment(EnvType.CLIENT)/g
s/@SideOnly(Side\.SERVER)/@Environment(EnvType.SERVER)/g
s/net\.minecraft\.util\.math\.MathHelper/net.minecraft.util.Mth/g
s/\bMathHelper\b/Mth/g
s/net\.minecraft\.util\.EnumFacing/net.minecraft.core.Direction/g
s/\bEnumFacing\b/Direction/g
s/net\.minecraft\.util\.math\.BlockPos/net.minecraft.core.BlockPos/g
s/net\.minecraft\.nbt\.NBTTagCompound/net.minecraft.nbt.CompoundTag/g
s/\bNBTTagCompound\b/CompoundTag/g
s/net\.minecraft\.nbt\.NBTTagList/net.minecraft.nbt.ListTag/g
s/\bNBTTagList\b/ListTag/g
s/net\.minecraft\.nbt\.NBTBase/net.minecraft.nbt.Tag/g
s/\bNBTBase\b/Tag/g
s/net\.minecraft\.util\.math\.AxisAlignedBB/net.minecraft.world.phys.AABB/g
s/\bAxisAlignedBB\b/AABB/g
s/net\.minecraft\.util\.ResourceLocation/net.minecraft.resources.ResourceLocation/g
s/net\.minecraft\.world\.World;/net.minecraft.world.level.Level;/g
s/\bWorld world\b/Level world/g
s/net\.minecraft\.entity\.player\.EntityPlayer;/net.minecraft.world.entity.player.Player;/g
s/\bEntityPlayer\b/Player/g
s/net\.minecraft\.entity\.Entity;/net.minecraft.world.entity.Entity;/g
s/net\.minecraft\.item\.ItemStack/net.minecraft.world.item.ItemStack/g
s/net\.minecraft\.item\.Item;/net.minecraft.world.item.Item;/g
s/net\.minecraft\.block\.Block;/net.minecraft.world.level.block.Block;/g
s/net\.minecraft\.block\.state\.IBlockState/net.minecraft.world.level.block.state.BlockState/g
s/\bIBlockState\b/BlockState/g
s/net\.minecraft\.init\.Blocks/net.minecraft.world.level.block.Blocks/g
s/net\.minecraft\.init\.Items/net.minecraft.world.item.Items/g
s/net\.minecraft\.tileentity\.TileEntity;/net.minecraft.world.level.block.entity.BlockEntity;/g
s/net\.minecraft\.command\.ICommandSender;/net.minecraft.commands.CommandSource;/g
s/\bICommandSender\b/CommandSource/g
s/net\.minecraft\.util\.text\.ITextComponent;/net.minecraft.network.chat.Component;/g
s/\bITextComponent\b/Component/g
s/net\.minecraft\.util\.text\.TextComponentString;/net.minecraft.network.chat.Component;/g
s/new TextComponentString(/Component.literal(/g
s/net\.minecraft\.util\.text\.TextComponentTranslation;/net.minecraft.network.chat.Component;/g
s/new TextComponentTranslation(/Component.translatable(/g
s/net\.minecraft\.util\.text\.TextFormatting;/net.minecraft.ChatFormatting;/g
s/\bTextFormatting\b/ChatFormatting/g
s/net\.minecraft\.util\.text\.Style;/net.minecraft.network.chat.Style;/g
s/net\.minecraft\.util\.text\.event\.ClickEvent;/net.minecraft.network.chat.ClickEvent;/g
s/net\.minecraft\.entity\.player\.EntityPlayerMP;/net.minecraft.server.level.ServerPlayer;/g
s/\bEntityPlayerMP\b/ServerPlayer/g
s/net\.minecraft\.client\.Minecraft;/net.minecraft.client.Minecraft;/g
s/Minecraft\.getMinecraft()/Minecraft.getInstance()/g
s/net\.minecraft\.nbt\.CompressedStreamTools;/net.minecraft.nbt.NbtIo;/g
s/\bCompressedStreamTools\b/NbtIo/g
s/net\.minecraft\.nbt\.NBTSizeTracker;/net.minecraft.nbt.NbtAccounter;/g
s/NBTSizeTracker\.INFINITE/NbtAccounter.unlimitedHeap()/g
s/\bNBTSizeTracker\b/NbtAccounter/g
s/\.getResourcePath()/.getPath()/g
s/\.getResourceDomain()/.getNamespace()/g
s/import org\.lwjgl\.opengl\.GL11;/import jp.ngt.ngtlib.renderer.compat.GL11;/g
s/\bWorld\b/Level/g
s/\bTileEntity\b/BlockEntity/g
s/net\.minecraft\.world\.EnumSkyBlock;/net.minecraft.world.level.LightLayer;/g
s/\bEnumSkyBlock\b/LightLayer/g
s/net\.minecraft\.network\.play\.INetHandlerPlayClient;/net.minecraft.client.multiplayer.ClientPacketListener;/g
s/\bINetHandlerPlayClient\b/ClientPacketListener/g
s/import javax\.annotation\.Nullable;/import org.jetbrains.annotations.Nullable;/g
# Forge simpleimpl networking -> jp.ngt.rtm.compat.net (same API)
s/net\.minecraftforge\.fml\.common\.network\.simpleimpl\.\(IMessage\|IMessageHandler\|MessageContext\|SimpleNetworkWrapper\);/jp.ngt.rtm.compat.net.\1;/g
s/net\.minecraftforge\.fml\.common\.network\.ByteBufUtils;/jp.ngt.rtm.compat.net.ByteBufUtils;/g
s/net\.minecraftforge\.fml\.common\.network\.NetworkRegistry\.TargetPoint;/jp.ngt.rtm.compat.net.TargetPoint;/g
s/\bNetworkRegistry\.TargetPoint\b/TargetPoint/g
s/net\.minecraft\.network\.PacketBuffer;/net.minecraft.network.FriendlyByteBuf;/g
s/\bPacketBuffer\b/FriendlyByteBuf/g
# 1.12 box models -> jp.ngt.ngtlib.renderer.compat.model (same API)
s/net\.minecraft\.client\.model\.\(ModelBase\|ModelRenderer\|ModelBox\|TexturedQuad\|PositionTextureVertex\|TextureOffset\|ModelChest\|ModelMinecart\);/jp.ngt.ngtlib.renderer.compat.model.\1;/g
