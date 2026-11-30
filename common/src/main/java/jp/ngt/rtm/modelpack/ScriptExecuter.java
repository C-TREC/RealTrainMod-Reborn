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

package jp.ngt.rtm.modelpack;

import jp.ngt.ngtlib.io.ScriptUtil;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * Runs the server script "onUpdate(selector, executer)" of a model set. 1.12 ICommandSender -> 1.20
 * {@link CommandSource} (+ a {@link CommandSourceStack} built per command, permission level 2).
 */
@SuppressWarnings("rawtypes")
public class ScriptExecuter implements CommandSource {
    private IResourceSelector caller;
    public long count;

    protected Object callMethod(IResourceSelector selector, String name, Object... args) {
        ModelSetBase set = (ModelSetBase) selector.getResourceState().getResourceSet();
        if (set.serverSE != null) {
            return ScriptUtil.doScriptIgnoreError(set.serverSE, name, args);
        }
        return null;
    }

    public void execScript(IResourceSelector selector) {
        this.caller = selector;
        this.callMethod(selector, "onUpdate", selector, this);
        ++this.count;
    }

    public void execCommand(String command) {
        MinecraftServer server = NGTUtil.getServer();
        // 1.12: server.isAnvilFileSet() && server.isCommandBlockEnabled()
        if (server != null && server.isCommandBlockEnabled()) {
            try {
                CommandSourceStack stack = this.createCommandSourceStack(server);
                if (stack != null) {
                    server.getCommands().performPrefixedCommand(stack, command);
                }
            } catch (Throwable throwable) {
                throwable.printStackTrace();
            }
        }
    }

    public void fireBullet(Level world, Entity shooter, String type, double posX, double posY, double posZ, double speedX, double speedY, double speedZ) {
        jp.ngt.rtm.entity.EntityBullet bullet = new jp.ngt.rtm.entity.EntityBullet(world, shooter,
                jp.ngt.rtm.item.ItemAmmunition.BulletType.getBulletType(type), posX, posY, posZ, speedX, speedY, speedZ);
        world.addFreshEntity(bullet);
    }

    public String getName() {
        return "RTM Script Executer";
    }

    public Component getDisplayName() {
        return Component.literal(this.getName());
    }

    public BlockPos getPosition() {
        Vec3 v = this.getPositionVector();
        return v == null ? BlockPos.ZERO : BlockPos.containing(v);
    }

    public Vec3 getPositionVector() {
        if (this.caller instanceof Entity) {
            return ((Entity) this.caller).position();
        } else if (this.caller instanceof BlockEntity) {
            BlockPos pos = ((BlockEntity) this.caller).getBlockPos();
            return new Vec3(pos.getX(), pos.getY(), pos.getZ());
        }
        return null;
    }

    public Level getEntityWorld() {
        if (this.caller instanceof Entity) {
            return ((Entity) this.caller).level();
        } else if (this.caller instanceof BlockEntity) {
            return ((BlockEntity) this.caller).getLevel();
        }
        return null;
    }

    public Entity getCommandSenderEntity() {
        if (this.caller instanceof Entity) {
            return ((Entity) this.caller);
        }
        return null;
    }

    public MinecraftServer getServer() {
        return NGTUtil.getServer();
    }

    private CommandSourceStack createCommandSourceStack(MinecraftServer server) {
        Level world = this.getEntityWorld();
        Vec3 pos = this.getPositionVector();
        if (!(world instanceof ServerLevel) || pos == null) {
            return null;
        }
        // 1.12 canUseCommand(permLevel <= 2)
        return new CommandSourceStack(this, pos, Vec2.ZERO, (ServerLevel) world, 2, this.getName(), this.getDisplayName(),
                server, this.getCommandSenderEntity());
    }

    /*CommandSource******************************************************/

    @Override
    public void sendSystemMessage(Component component) {
    }

    /** 1.12 sendCommandFeedback() = false */
    @Override
    public boolean acceptsSuccess() {
        return false;
    }

    @Override
    public boolean acceptsFailure() {
        return false;
    }

    @Override
    public boolean shouldInformAdmins() {
        return false;
    }
}
