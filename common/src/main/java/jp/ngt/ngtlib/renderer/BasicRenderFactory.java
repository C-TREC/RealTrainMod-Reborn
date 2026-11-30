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

package jp.ngt.ngtlib.renderer;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Constructor;

/**
 * EnriryRendererの登録に使用
 * <p>
 * 1.12.2 IRenderFactory / Render(RenderManager) -> 1.20.4 EntityRendererProvider / EntityRenderer(Context)
 */
@Environment(EnvType.CLIENT)
public class BasicRenderFactory<T extends Entity> implements EntityRendererProvider<T> {
    private final Class<? extends EntityRenderer<? super T>> rendererClass;

    public BasicRenderFactory(Class<? extends EntityRenderer<? super T>> clazz) {
        this.rendererClass = clazz;
    }

    @SuppressWarnings("unchecked")
    @Override
    public EntityRenderer<T> create(EntityRendererProvider.Context context) {
        try {
            Constructor<? extends EntityRenderer<? super T>> constructor = this.rendererClass.getConstructor(EntityRendererProvider.Context.class);
            EntityRenderer<? super T> renderer = constructor.newInstance(context);
            return (EntityRenderer<T>) renderer;
        } catch (ReflectiveOperationException e) {
            e.printStackTrace();
        }
        return null;
    }

    /** 1.12.2 name of {@link #create(EntityRendererProvider.Context)} */
    public EntityRenderer<T> createRenderFor(EntityRendererProvider.Context context) {
        return this.create(context);
    }
}
