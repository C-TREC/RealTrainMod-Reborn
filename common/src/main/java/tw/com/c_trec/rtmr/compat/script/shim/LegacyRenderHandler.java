package tw.com.c_trec.rtmr.compat.script.shim;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * 1.12 / 1.7.10 Forge {@code net.minecraftforge.client.IRenderHandler} for pack scripts, which extend it
 * ({@code Java.extend}) and set it as the weather renderer of the client world
 * ({@code world.provider.setWeatherRenderer}, LegacyWorldProvider): SHM 05C02 draws the rain itself, stopped at the
 * roofs of the cars. Drawn by LegacyWeatherRender in place of vanilla rain and snow.
 */
@Environment(EnvType.CLIENT)
public abstract class LegacyRenderHandler {
    public abstract void render(float partialTicks, ClientLevel world, Minecraft mc);
}
