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

package jp.ngt.rtm.modelpack.modelset;

import tw.com.c_trec.rtmr.compat.pack.PackPaths;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.cfg.VehicleBaseConfig;
import jp.ngt.rtm.render.BasicVehiclePartsRenderer;
import jp.ngt.rtm.render.ModelObject;
import jp.ngt.rtm.render.PartsRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import javax.script.ScriptEngine;

import jp.apple.appleextended.script.ScriptLoader;

import java.util.List;

public abstract class ModelSetVehicleBase<T extends VehicleBaseConfig> extends ModelSetBase<T> {
    @Environment(EnvType.CLIENT)
    public ResourceLocation rollsignTexture;
    @Environment(EnvType.CLIENT)
    public ScriptEngine soundSE;

    public ModelSetVehicleBase() {
        super();
    }

    public ModelSetVehicleBase(T par1) {
        super(par1);
    }

    @Override
    public void constructOnServer() {
        super.constructOnServer();
    }

    @Environment(EnvType.CLIENT)
    @Override
    public void constructOnClient() {
        super.constructOnClient();

        if (this.isDummy()) {
            this.modelObj = ModelObject.getDummy();
            this.buttonTexture = PackPaths.toMinecraftTexture(ModelPackManager.INSTANCE.getResource("textures/train/hoge.png"));
            this.rollsignTexture = null;
        } else {
            PartsRenderer renderer = (!PartsRenderer.validPath(cfg.getModel().rendererPath)) ? new BasicVehiclePartsRenderer(String.valueOf(true)) : null;
            this.modelObj = new ModelObject(cfg.getModel(), this, renderer, "vehicle");

            this.buttonTexture = PackPaths.toMinecraftTexture(ModelPackManager.INSTANCE.getResource(cfg.buttonTexture));
            this.rollsignTexture = cfg.rollsignTexture == null ? null : PackPaths.toMinecraftTexture(ModelPackManager.INSTANCE.getResource(cfg.rollsignTexture));
            tw.com.c_trec.rtmr.compat.pack.PackTextures.notePreload(this.rollsignTexture); // preload candidate

            if (this.cfg.soundScriptPath != null) {
                this.soundSE = ScriptLoader.load(this.getConfig().soundScriptPath);
            }
        }
    }

    @Environment(EnvType.CLIENT)
    @Override
    public void takeFrom(ModelSetBase<?> old) {
        super.takeFrom(old);
        ModelSetVehicleBase<?> vehicle = (ModelSetVehicleBase<?>) old;
        this.rollsignTexture = vehicle.rollsignTexture;
        this.soundSE = vehicle.soundSE;
    }

    @Override
    public List<String> scriptPaths() {
        List<String> paths = super.scriptPaths();
        if (this.cfg.soundScriptPath != null) paths.add(this.cfg.soundScriptPath);
        return paths;
    }

    @Override
    public T getConfig() {
        return this.cfg;
    }

    @Environment(EnvType.CLIENT)
    @Override
    public void renderModelInGui(Minecraft par1) {
        VehicleBaseConfig cfg = (VehicleBaseConfig) this.cfg;
        this.modelObj.render(null, cfg, 0, 0.0F);
        this.modelObj.render(null, cfg, 1, 0.0F);
        this.renderPartsInGui(par1);
    }

    @Environment(EnvType.CLIENT)
    protected void renderPartsInGui(Minecraft par1) {
    }
}