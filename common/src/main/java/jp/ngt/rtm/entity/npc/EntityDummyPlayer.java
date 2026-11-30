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

package jp.ngt.rtm.entity.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * NPCで使用->Itemの引数に
 * <p>
 * port: never added to the world (as in 1.12); 1.20 Player needs a position at construction (the NPC moves it).
 */
public class EntityDummyPlayer extends Player {
    public final EntityNPC npc;
    private double yOffset;

    public EntityDummyPlayer(Level world, EntityNPC par2) {
        super(world, BlockPos.ZERO, 0.0F, new GameProfile(UUID.randomUUID(), "HogeHoge"));
        this.npc = par2;
        this.getAbilities().instabuild = true;
        this.yOffset = par2.getYOffset();
    }

    /** 1.12 getYOffset */
    public double getYOffset() {
        return this.yOffset;
    }

    /** 1.12 sendStatusMessage */
    @Override
    public void displayClientMessage(Component chatComponent, boolean actionBar) {
        ;
    }

    /** 1.12 getEyeHeight: height * 0.85 */
    @Override
    public float getStandingEyeHeight(Pose pose, EntityDimensions dimensions) {
        return dimensions.height * 0.85F;
    }

    @Override
    public boolean isSpectator() {
        return true;
    }

    @Override
    public boolean isCreative() {
        return true;
    }
}
