package tw.com.c_trec.rtmr.compat.patchouli;

import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews;
import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews.Kind;
import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews.View;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import vazkii.patchouli.api.IComponentRenderContext;
import vazkii.patchouli.api.ICustomComponent;
import vazkii.patchouli.api.IVariable;

import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Patchouli custom component of the template {@code rtm:recipe55} (assets/rtm/patchouli_books/guide/en_us/templates):
 * an RTM workbench recipe (rtm:shaped55 / rtm:repair, up to 5x5) read from the client recipe manager through
 * {@link RTMRecipeViews} (the JEI / REI view data), so the page always shows the recipe the game really uses.
 * Patchouli's own crafting page cannot show these: their {@code getIngredients()} is empty as in 1.12.
 * Layout (page 116 px wide): output name, the pattern grid (its own width x height, 18 px cells), workbench -> output,
 * where to craft it (RTM workbench / rail workbench; "also in a crafting table" when the pattern fits 3x3).
 * Fields are filled by Patchouli's gson from the template ({@code "recipe": "#recipe"}).
 */
public class Recipe55Component implements ICustomComponent {
    private static final int CELL = 18;
    private static final int PAGE_WIDTH = 116;

    /** the recipe id (variable) */
    String recipe;

    private transient ResourceLocation recipeId;
    private transient View view;
    /** the pattern size (rtm:shaped55 width x height; else the used area of the grid) */
    private transient int gridW = -1;
    private transient int gridH = -1;
    private transient boolean reported;
    private transient int x;
    private transient int y;

    @Override
    public void onVariablesAvailable(UnaryOperator<IVariable> lookup) {
        String id = this.recipe == null ? "" : lookup.apply(IVariable.wrap(this.recipe)).asString();
        this.recipeId = id.isEmpty() ? null : new ResourceLocation(id);
    }

    @Override
    public void build(int componentX, int componentY, int pageNum) {
        this.x = componentX;
        this.y = componentY;
        this.view = resolve();
    }

    /** the view of the recipe, null (logged once) when the recipe manager does not have it */
    private View resolve() {
        Minecraft mc = Minecraft.getInstance();
        if (this.recipeId == null || mc.level == null) {
            return null;
        }
        Object recipeObj = mc.level.getRecipeManager().byKey(this.recipeId).map(r -> (Object) r).orElse(null);
        View v = recipeObj == null ? null : RTMRecipeViews.of(this.recipeId, recipeObj);
        if (recipeObj instanceof jp.ngt.ngtlib.item.craft.ShapedRecipes55 shaped) {
            this.gridW = shaped.getRecipeWidth();
            this.gridH = shaped.getRecipeHeight();
        }
        if (v == null && !this.reported) {
            this.reported = true;
            RTMCore.LOGGER.error("[guide] recipe page: {} is not an RTM workbench recipe of the recipe manager", this.recipeId);
        }
        return v;
    }

    public View getView() {
        return this.view;
    }

    @Override
    public void render(GuiGraphics graphics, IComponentRenderContext context, float pticks, int mouseX, int mouseY) {
        if (this.view == null) {
            this.view = resolve();
            if (this.view == null) {
                return;
            }
        }
        Font font = Minecraft.getInstance().font;
        int tick = context.getTicksInBook() / 20;

        // output name
        Component title = this.view.output().getHoverName().copy().withStyle(context.getFont());
        drawCentered(graphics, font, title, this.y, context.getHeaderColor());

        // grid: the pattern size of the recipe (its blank cells included), else the used area of the 5x5
        int w = Math.max(1, this.gridW);
        int h = Math.max(1, this.gridH);
        List<List<ItemStack>> grid = this.view.grid();
        for (int i = 0; i < 25 && this.gridW < 0; ++i) {
            if (!grid.get(i).isEmpty()) {
                w = Math.max(w, i % 5 + 1);
                h = Math.max(h, i / 5 + 1);
            }
        }
        int gx = this.x + (PAGE_WIDTH - w * CELL) / 2;
        int gy = this.y + 12;
        for (int row = 0; row < h; ++row) {
            for (int col = 0; col < w; ++col) {
                int cx = gx + col * CELL;
                int cy = gy + row * CELL;
                slot(graphics, cx, cy);
                List<ItemStack> cell = grid.get(col + row * 5);
                if (!cell.isEmpty()) {
                    context.renderItemStack(graphics, cx + 1, cy + 1, mouseX, mouseY, cell.get(tick % cell.size()));
                }
            }
        }

        // station -> output
        int ry = gy + h * CELL + 5;
        int cxm = this.x + PAGE_WIDTH / 2;
        ItemStack station = RTMRecipeViews.workbench(this.view.kind() == Kind.RAIL_WORKBENCH ? 1 : 0);
        context.renderItemStack(graphics, cxm - 34, ry + 1, mouseX, mouseY, station);
        graphics.drawString(font, Component.literal("→").withStyle(context.getFont()), cxm - 4, ry + 5, context.getTextColor(), false);
        slot(graphics, cxm + 15, ry);
        context.renderItemStack(graphics, cxm + 16, ry + 1, mouseX, mouseY, this.view.output());

        // where
        int ty = ry + CELL + 3;
        Component where = RTMRecipeViews.title(this.view.kind()).copy().withStyle(context.getFont());
        drawCentered(graphics, font, where, ty, context.getTextColor());
        if (this.view.kind() == Kind.RAIL_WORKBENCH) {
            drawCentered(graphics, font, RTMRecipeViews.ballastNote().copy().withStyle(context.getFont()), ty + 10, context.getTextColor());
        } else if (this.view.vanilla() != null) {
            drawCentered(graphics, font, Component.translatableWithFallback("rtm.guide.also_crafting_table", "also in a crafting table")
                    .withStyle(context.getFont()), ty + 10, context.getTextColor());
        }
    }

    private static void slot(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + CELL, y + CELL, 0xFF8B8B8B);
        graphics.fill(x + 1, y + 1, x + CELL, y + CELL, 0xFFFFFFFF);
        graphics.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, 0xFFC6C6C6);
    }

    private void drawCentered(GuiGraphics graphics, Font font, Component text, int y, int color) {
        int width = font.width(text);
        if (width > PAGE_WIDTH) {
            // long names (e.g. Japanese item names): scale down to the page width
            float scale = (float) PAGE_WIDTH / width;
            graphics.pose().pushPose();
            graphics.pose().translate(this.x, y + (1.0F - scale) * 4.0F, 0.0F);
            graphics.pose().scale(scale, scale, 1.0F);
            graphics.drawString(font, text, 0, 0, color, false);
            graphics.pose().popPose();
            return;
        }
        graphics.drawString(font, text, this.x + (PAGE_WIDTH - width) / 2, y, color, false);
    }
}
