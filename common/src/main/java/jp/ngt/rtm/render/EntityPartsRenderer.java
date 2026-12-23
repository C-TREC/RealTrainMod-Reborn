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

package jp.ngt.rtm.render;

import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public abstract class EntityPartsRenderer<MS extends ModelSetBase> extends PartsRenderer<Entity, MS> {
    public EntityPartsRenderer(String... par1) {
        super(par1);
    }

    public int getTick(Entity entity) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.tickRead(); // see VehicleRenderCache
        return entity == null ? 0 : entity.tickCount;
    }

    @Override
    public Level getWorld(Entity entity) {
        return entity.level();
    }

    public float getYaw(Entity entity) {
        return entity != null ? entity.getYRot() : 0.0F;
    }

    public double getX(Entity entity) {
        return entity == null ? 0 : entity.getX();
    }

    public double getY(Entity entity) {
        return entity == null ? 0 : entity.getY();
    }

    public double getZ(Entity entity) {
        return entity == null ? 0 : entity.getZ();
    }

    public boolean onGround(Entity entity) {
        return entity == null ? true : entity.onGround();
    }
}