package jp.ngt.rtm.compat.gui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 1.12 {@code GuiInventory.drawEntityOnScreen} on the 1.20 inventory entity renderer */
@Environment(EnvType.CLIENT)
public final class GuiInventoryCompat {
    private GuiInventoryCompat() {
    }

    /**
     * @param posX   screen x of the entity's feet
     * @param posY   screen y of the entity's feet
     * @param mouseX posX - mouse x (1.12 callers pass the offset)
     * @param mouseY eye y - mouse y
     */
    public static void drawEntityOnScreen(int posX, int posY, int scale, float mouseX, float mouseY, LivingEntity ent) {
        if (LegacyGui.graphics() == null) return;
        float f = (float) Math.atan(mouseX / 40.0F);
        float g = (float) Math.atan(mouseY / 40.0F);
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf camera = new Quaternionf().rotateX(g * 20.0F * ((float) Math.PI / 180.0F));
        pose.mul(camera);
        float yBodyRot = ent.yBodyRot;
        float yRot = ent.getYRot();
        float xRot = ent.getXRot();
        float yHeadRotO = ent.yHeadRotO;
        float yHeadRot = ent.yHeadRot;
        ent.yBodyRot = 180.0F + f * 20.0F;
        ent.setYRot(180.0F + f * 40.0F);
        ent.setXRot(-g * 20.0F);
        ent.yHeadRot = ent.getYRot();
        ent.yHeadRotO = ent.getYRot();
        try {
            LegacyGui.withLegacyPose(() -> InventoryScreen.renderEntityInInventory(LegacyGui.graphics(), posX, posY, scale,
                    new Vector3f(), pose, camera, ent));
        } finally {
            ent.yBodyRot = yBodyRot;
            ent.setYRot(yRot);
            ent.setXRot(xRot);
            ent.yHeadRotO = yHeadRotO;
            ent.yHeadRot = yHeadRot;
        }
    }
}
