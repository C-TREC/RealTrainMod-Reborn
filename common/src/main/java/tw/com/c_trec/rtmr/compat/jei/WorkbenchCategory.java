package tw.com.c_trec.rtmr.compat.jei;

import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews;
import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews.Kind;
import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews.View;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.IDrawableStatic;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * port: JEI category of the RTM workbench 5x5 grid (and the rail workbench: the same grid + ballast note).
 * Layout: grid 90x90 at (0, 0), the workbench arrow (workbench_0.png) at (96, 37), the output at (126, 37).
 */
final class WorkbenchCategory implements IRecipeCategory<View> {
    static final ResourceLocation TEXTURE = new ResourceLocation("rtm", "textures/gui/workbench_0.png");
    static final int WIDTH = 150;
    static final int GRID = 5 * 18;

    private final RecipeType<View> type;
    private final Kind kind;
    private final IDrawable background;
    private final IDrawable icon;
    private final IDrawableStatic slot;
    private final IDrawableStatic arrow;

    WorkbenchCategory(IGuiHelper guiHelper, RecipeType<View> type, Kind kind) {
        this.type = type;
        this.kind = kind;
        this.background = guiHelper.createBlankDrawable(WIDTH, kind == Kind.RAIL_WORKBENCH ? GRID + 12 : GRID);
        this.icon = guiHelper.createDrawableItemStack(RTMRecipeViews.workbench(kind == Kind.RAIL_WORKBENCH ? 1 : 0));
        this.slot = guiHelper.getSlotDrawable();
        this.arrow = guiHelper.createDrawable(TEXTURE, 104, 37, 20, 17);
    }

    @Override
    public RecipeType<View> getRecipeType() {
        return this.type;
    }

    @Override
    public Component getTitle() {
        return RTMRecipeViews.title(this.kind);
    }

    @Override
    public IDrawable getBackground() {
        return this.background;
    }

    @Override
    public IDrawable getIcon() {
        return this.icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, View recipe, IFocusGroup focuses) {
        // all 25 cells in container order (empty ones too): the recipe transfer maps them onto the grid slots 1:1
        for (int i = 0; i < 25; ++i) {
            builder.addSlot(RecipeIngredientRole.INPUT, 1 + (i % 5) * 18, 1 + (i / 5) * 18)
                    .setBackground(this.slot, -1, -1)
                    .addItemStacks(recipe.grid().get(i));
        }
        builder.addSlot(RecipeIngredientRole.OUTPUT, 127, 38)
                .setBackground(this.slot, -1, -1)
                .addItemStack(recipe.output());
        if (recipe.shapeless()) {
            builder.setShapeless();
        }
    }

    @Override
    public void draw(View recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics, double mouseX, double mouseY) {
        this.arrow.draw(guiGraphics, 99, 37);
        if (this.kind == Kind.RAIL_WORKBENCH) {
            guiGraphics.drawString(Minecraft.getInstance().font, RTMRecipeViews.ballastNote(), 0, GRID + 3, 0xFF404040, false);
        }
    }
}
