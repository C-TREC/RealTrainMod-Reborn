package tw.com.c_trec.rtmr.platform.client.forge;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import tw.com.c_trec.rtmr.platform.client.RtmClientPlatform;
import tw.com.c_trec.rtmr.platform.client.ScreenEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Forge side of {@link RtmClientPlatform} (Fabric: tw.com.c_trec.rtmr.platform.client.fabric.RtmClientPlatformImpl). The item
 * and armor renderers are called from mixins at the points of Fabric's BuiltinItemRendererRegistry / ArmorRenderer
 * (jp.ngt.rtm.forge.mixin); fluid sprites go to the FluidTypes of tw.com.c_trec.rtmr.forge.ForgeFluids.
 */
@OnlyIn(Dist.CLIENT)
public final class RtmClientPlatformImpl {
    static final List<CoreShader> CORE_SHADERS = new ArrayList<>();
    public static final Map<Item, RtmClientPlatform.DynamicItemRenderer> ITEM_RENDERERS = new ConcurrentHashMap<>();
    public static final Map<Item, RtmClientPlatform.ArmorRenderer> ARMOR_RENDERERS = new ConcurrentHashMap<>();

    record CoreShader(ResourceLocation id, VertexFormat format, Consumer<ShaderInstance> loadCallback) {
    }

    private RtmClientPlatformImpl() {
    }

    public static void registerItemRenderer(ItemLike item, RtmClientPlatform.DynamicItemRenderer renderer) {
        if (ITEM_RENDERERS.putIfAbsent(item.asItem(), renderer) != null) {
            throw new IllegalArgumentException("Item " + item.asItem() + " already has a builtin renderer!");
        }
    }

    public static void registerArmorRenderer(RtmClientPlatform.ArmorRenderer renderer, ItemLike... items) {
        for (ItemLike item : items) {
            if (ARMOR_RENDERERS.putIfAbsent(item.asItem(), renderer) != null) {
                throw new IllegalArgumentException("Custom armor renderer already exists for " + item.asItem());
            }
        }
    }

    /** Fabric ArmorRenderer#renderPart */
    public static void renderArmorPart(PoseStack matrices, MultiBufferSource vertexConsumers, int light, ItemStack stack, HumanoidModel<?> model, ResourceLocation texture) {
        VertexConsumer consumer = ItemRenderer.getArmorFoilBuffer(vertexConsumers, RenderType.armorCutoutNoCull(texture), false, stack.hasFoil());
        model.renderToBuffer(matrices, consumer, light, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
    }

    public static void registerFluidSprites(Fluid fluid, ResourceLocation still, ResourceLocation flow) {
        tw.com.c_trec.rtmr.forge.ForgeFluids.setSprites(fluid, still, flow);
    }

    public static void registerCoreShader(ResourceLocation id, VertexFormat format, Consumer<ShaderInstance> loadCallback) {
        synchronized (CORE_SHADERS) {
            CORE_SHADERS.add(new CoreShader(id, format, loadCallback));
        }
    }

    /** Fabric KeyBindingHelper#getBoundKeyOf = the mapping's current key (Forge: KeyMapping#getKey) */
    public static InputConstants.Key getBoundKeyOf(KeyMapping key) {
        return key.getKey();
    }

    /**
     * Screen#addRenderableWidget (protected). Not an @Invoker: the mixin annotation processor cannot resolve this generic
     * method (intersection bound), wrote no refmap entry, and production Forge (SRG names) then failed at startup with
     * InvalidAccessorException. Looked up by its SRG name, then by its Mojang name (dev runs).
     */
    private static java.lang.reflect.Method addRenderableWidget;

    private static void addRenderableWidget(Screen screen, AbstractWidget widget) {
        try {
            java.lang.reflect.Method m = addRenderableWidget;
            if (m == null) {
                Class<?> listener = net.minecraft.client.gui.components.events.GuiEventListener.class;
                try {
                    m = Screen.class.getDeclaredMethod("m_142416_", listener);
                } catch (NoSuchMethodException e) {
                    m = Screen.class.getDeclaredMethod("addRenderableWidget", listener);
                }
                m.setAccessible(true);
                addRenderableWidget = m;
            }
            m.invoke(screen, widget);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Screen#addRenderableWidget", e);
        }
    }

    /** Fabric Screens#getButtons: the screen's widgets; add / remove go to the renderables, children and narratables */
    public static List<AbstractWidget> getButtons(Screen screen) {
        return new AbstractList<>() {
            private List<AbstractWidget> widgets() {
                List<AbstractWidget> list = new ArrayList<>();
                for (Renderable r : screen.renderables) {
                    if (r instanceof AbstractWidget w) list.add(w);
                }
                return list;
            }

            @Override
            public AbstractWidget get(int index) {
                return widgets().get(index);
            }

            @Override
            public int size() {
                return widgets().size();
            }

            @Override
            public void add(int index, AbstractWidget element) {
                addRenderableWidget(screen, element);
            }

            @Override
            public AbstractWidget remove(int index) {
                AbstractWidget w = widgets().get(index);
                ((tw.com.c_trec.rtmr.forge.mixin.ScreenInvoker) screen).rtm$removeWidget(w);
                return w;
            }
        };
    }

    public static void registerAfterRender(Screen screen, ScreenEvents.AfterRender listener) {
        synchronized (ForgeClientPlatformEvents.AFTER_RENDER) {
            ForgeClientPlatformEvents.AFTER_RENDER.computeIfAbsent(screen, s -> new ArrayList<>()).add(listener);
        }
    }
}
