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

package jp.ngt.ngtlib.util;

import jp.ngt.ngtlib.NGTCore;
import jp.ngt.ngtlib.math.NGTMath;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.core.BlockPos;
import net.minecraft.locale.Language;
import net.minecraft.world.level.LightLayer;
import dev.architectury.platform.Platform;
import net.minecraft.world.level.Level;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.List;

public final class NGTUtil {
    public static MinecraftServer getServer() {
        // port: FMLCommonHandler#getMinecraftServerInstance = integrated server on the client, dedicated server otherwise
        if (Platform.getEnv() == EnvType.CLIENT) {
            return ClientAccess.getIntegratedServer();
        }
        return (MinecraftServer) tw.com.c_trec.rtmr.platform.RtmPlatform.gameInstance();
    }

    public static boolean isServer() {
        // port: same rule as FMLCommonHandler#getEffectiveSide (1.12.2)
        Thread thr = Thread.currentThread();
        return thr.getName().equals("Server thread") || thr.getName().startsWith("Netty Server IO");
    }

    public static boolean isSMP() {
        if (isServer()) {
            return getServer() == null ? false : !getServer().isSingleplayer();
        } else {
            return !ClientAccess.isSingleplayer();
        }
    }

    public static boolean openedLANWorld() {
        // port: a dedicated server has no Minecraft client class (1.12 NGTUtilClient.getMinecraft() threw NoClassDefFoundError
        // there; RTM only asked after isSMP() was true). A dedicated server never hosts a LAN world.
        if (Platform.getEnv() != EnvType.CLIENT) {
            return false;
        }
        return isServer() && ClientAccess.isSingleplayer() ? ClientAccess.getIntegratedServer().isPublished() : false;
    }

    @Environment(EnvType.CLIENT)
    public static Level getClientWorld() {
        return NGTCore.proxy.getWorld();
    }

    @Environment(EnvType.CLIENT)
    public static Player getClientPlayer() {
        return NGTCore.proxy.getPlayer();
    }

    public static int getChunkLoadDistance() {
        return NGTCore.proxy.getChunkLoadDistance();
    }

    public static double getChunkLoadDistanceSq() {
        int i = getChunkLoadDistance();
        return (double) (i * i);
    }

    public static int getLightValue(Level world, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        int skyLight = getSkyLight(world, x, y, z);
        int blockLight = world.getMaxLocalRawBrightness(pos); // port: 1.12.2 World#getLightFromNeighbors
        return skyLight > blockLight ? skyLight : blockLight;
    }

    public static int getSkyLight(Level world, int x, int y, int z) {
        return getSkyLight(world, new BlockPos(x, y, z));
    }

    public static int getSkyLight(Level world, BlockPos pos) {
        int skyLight = world.getBrightness(LightLayer.SKY, pos);
        int slsub = world.getSkyDarken();
        int i = skyLight - slsub;
        float f = world.getSunAngle(1.0F);
        float f1 = f < (float) Math.PI ? 0.0F : ((float) Math.PI * 2F);
        f = f + (f1 - f) * 0.2F;
        i = Math.round((float) i * NGTMath.getCos(f));
        i = NGTMath.clamp(i, 0, 15);
        return i;
    }

    public static int byteArrayToInteger(byte[] par1) {
        return ByteBuffer.wrap(par1).asIntBuffer().get();
    }

    public static byte[] integerToByteArray(int par1) {
        byte[] bs = new byte[4];
        bs[3] = (byte) (0x000000FF & (par1));
        bs[2] = (byte) (0x000000FF & (par1 >>> 8));
        bs[1] = (byte) (0x000000FF & (par1 >>> 16));
        bs[0] = (byte) (0x000000FF & (par1 >>> 24));
        return bs;
    }

    public static long getUniqueId() {
        return System.currentTimeMillis();
    }

    public static void setValueToField(Class<?> clazz, Object instance, Object value, String... names) {
        // port: legacy MCP / SRG names of Minecraft members (pack scripts) through the script compat tables
        for (String n : names) {
            if (tw.com.c_trec.rtmr.compat.script.LegacyMembers.reflectSet(clazz, instance, n, value)) return;
        }
        Field field = findField(clazz, names);
        try {
            field.set(instance, value);
        } catch (IllegalArgumentException e) {
            e.printStackTrace();
        } catch (IllegalAccessException e) {
            e.printStackTrace();
        }
    }

    public static Object getField(Class<?> clazz, Object instance, String... names) {
        // port: legacy MCP / SRG names of Minecraft members (pack scripts) through the script compat tables
        for (String n : names) {
            Object v = tw.com.c_trec.rtmr.compat.script.LegacyMembers.reflectGet(clazz, instance, n);
            if (v != tw.com.c_trec.rtmr.compat.script.LegacyMembers.NOT_FOUND) return v;
        }
        Field field = findField(clazz, names);
        try {
            return field.get(instance);
        } catch (IllegalAccessException e) {
            e.printStackTrace();
        }
        return null;
    }

    public static <E> Object getMethod(Class<? super E> clazz, E instance, String name, String obfName, Class<?>[] types, Object... args) {
        Method method = findMethod(clazz, name, obfName, types);
        try {
            return method.invoke(instance, args);
        } catch (ReflectiveOperationException e) {
            e.printStackTrace();
        }
        return null;
    }

    public static <E> void addArray(List<E> list, E[] array) {
        for (int i = 0; i < array.length; ++i) {
            list.add(array[i]);
        }
    }

    public static <E> void reverse(E[] array) {
        int half = array.length / 2;
        for (int i = 0; i < half; ++i) {
            E element = array[i];
            int i2 = array.length - i - 1;
            array[i] = array[i2];
            array[i2] = element;
        }
    }

    public static <E> boolean contains(E[] array, E obj) {
        for (int i = 0; i < array.length; ++i) {
            if (array[i] == obj) {
                return true;
            } else if (obj instanceof Object) {
                if (((Object) array[i]).equals(obj)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean isEquippedItem(Player player, Item item) {
        ItemStack stack = player.getInventory().getSelected();
        return stack != null && stack.getItem() == item;
    }

    public static String translate(String par1) {
        return Language.getInstance().getOrDefault(par1); // port: 1.12.2 I18n#translateToLocal
    }

    // port: replacements for Forge ReflectionHelper#findField / #findMethod (same lookup rules).
    // port: getField / setValueToField translate MCP / SRG names of Minecraft fields first (LegacyMembers legacy table,
    //  then the Mojang-name index). port (limitation): getMethod looks up the given name only, so MCP / SRG names of
    //  Minecraft methods are not found at runtime (intermediary names); RTM itself does not call it.
    // port (perf): the found Field / Method per class and name(s) is kept (the lookup copies the declared members of the
    //  class each time; add-ons and pack scripts call these every tick); a failed lookup is not kept and throws again.
    private static final ClassValue<java.util.concurrent.ConcurrentHashMap<String, Field>> FIELDS = new ClassValue<>() {
        @Override
        protected java.util.concurrent.ConcurrentHashMap<String, Field> computeValue(Class<?> type) {
            return new java.util.concurrent.ConcurrentHashMap<>();
        }
    };
    private static final ClassValue<java.util.concurrent.ConcurrentHashMap<String, Method>> METHODS = new ClassValue<>() {
        @Override
        protected java.util.concurrent.ConcurrentHashMap<String, Method> computeValue(Class<?> type) {
            return new java.util.concurrent.ConcurrentHashMap<>();
        }
    };

    private static Field findField(Class<?> clazz, String... fieldNames) {
        String key = fieldNames.length == 1 ? fieldNames[0] : String.join("\n", fieldNames);
        java.util.concurrent.ConcurrentHashMap<String, Field> cache = FIELDS.get(clazz);
        Field cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        Field found = findField0(clazz, fieldNames);
        cache.put(key, found);
        return found;
    }

    private static Field findField0(Class<?> clazz, String... fieldNames) {
        Exception failed = null;
        for (String fieldName : fieldNames) {
            try {
                Field f = clazz.getDeclaredField(fieldName);
                f.setAccessible(true);
                return f;
            } catch (Exception e) {
                failed = e;
            }
        }
        throw new RuntimeException("Unable to find field " + String.join(", ", fieldNames) + " in " + clazz.getName(), failed);
    }

    private static Method findMethod(Class<?> clazz, String methodName, String methodObfName, Class<?>... parameterTypes) {
        String nameToFind = (methodObfName == null || Platform.isDevelopmentEnvironment()) ? methodName : methodObfName;
        StringBuilder key = new StringBuilder(nameToFind);
        if (parameterTypes != null) {
            for (Class<?> p : parameterTypes) key.append('\n').append(p == null ? "null" : p.getName());
        }
        java.util.concurrent.ConcurrentHashMap<String, Method> cache = METHODS.get(clazz);
        String k = key.toString();
        Method cached = cache.get(k);
        if (cached != null) {
            return cached;
        }
        Method found = findMethod0(clazz, nameToFind, parameterTypes);
        cache.put(k, found);
        return found;
    }

    private static Method findMethod0(Class<?> clazz, String nameToFind, Class<?>... parameterTypes) {
        try {
            Method m = clazz.getDeclaredMethod(nameToFind, parameterTypes);
            m.setAccessible(true);
            return m;
        } catch (Exception e) {
            throw new RuntimeException("Unable to find method " + nameToFind + " in " + clazz.getName(), e);
        }
    }

    // port: client-only accessors (Minecraft class does not exist on the dedicated server); loaded lazily.
    @Environment(EnvType.CLIENT)
    private static final class ClientAccess {
        static MinecraftServer getIntegratedServer() {
            return net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
        }

        static boolean isSingleplayer() {
            return net.minecraft.client.Minecraft.getInstance().hasSingleplayerServer();
        }
    }
}
