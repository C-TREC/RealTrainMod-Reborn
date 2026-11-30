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
import jp.ngt.rtm.entity.util.ColFace;
import jp.ngt.rtm.entity.util.CollisionObj;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.cfg.ModelConfig;
import jp.ngt.rtm.render.ModelObject;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import javax.script.ScriptEngine;

import jp.apple.appleextended.script.ScriptLoader;

public abstract class ModelSetBase<T extends ModelConfig> extends ResourceSet<T> {
    @Environment(EnvType.CLIENT)
    public ModelObject modelObj;
    @Environment(EnvType.CLIENT)
    public ResourceLocation buttonTexture;

    @Environment(EnvType.CLIENT)
    public ScriptEngine guiSE;
    @Environment(EnvType.CLIENT)
    public ResourceLocation guiTexture;

    private CollisionObj collisionObj;
    private boolean syncFinished;

    public ScriptEngine serverSE;

    public ModelSetBase() {
        super();
    }

    public ModelSetBase(T par1) {
        super(par1);
    }

    @Override
    public void constructOnServer() {
        if (this.cfg.serverScriptPath != null) {
            this.serverSE = ScriptLoader.load(((ModelConfig) this.cfg).serverScriptPath);
        }
    }

    @Environment(EnvType.CLIENT)
    @Override
    public void constructOnClient() {
        if (!this.isDummy()) {
            if (this.cfg.serverScriptPath != null) {
                this.serverSE = ScriptLoader.load(((ModelConfig) this.cfg).serverScriptPath);
            }

            if (this.cfg.guiScriptPath != null) {
                this.guiSE = ScriptLoader.load(((ModelConfig) this.cfg).guiScriptPath);
                this.guiTexture = PackPaths.toMinecraft(ModelPackManager.INSTANCE.getResource(this.cfg.guiTexture));
            }
        }
    }

    @Environment(EnvType.CLIENT)
    @Override
    public void finishConstruct() {
        if (this.modelObj != null) {
            this.collisionObj = new CollisionObj(this.modelObj.model, this.getConfig());
        }
    }

    @Override
    public T getConfig() {
        return this.cfg;
    }

    @Environment(EnvType.CLIENT)
    public void renderModelInGui(Minecraft mc) {
        this.modelObj.render(null, this.getConfig(), 0, 0.0F);
    }

    public void addColFace(String partsName, ColFace face, byte status) {
        if (!this.syncFinished) {
            if (this.collisionObj == null) {
                this.collisionObj = new CollisionObj();
            }
            this.collisionObj.addColFace(partsName, face, status);
            this.syncFinished = (status == 2);
        }
    }

    /** port (security): the player whose faces are being / were kept, and whether that player is an operator */
    private java.util.UUID colSource;
    private boolean colSourceOp;

    /**
     * port (security, user decision 2026-11-12): server side of PacketCollisionObj. As in 1.12 the first player's
     * complete set is kept (faces of other players are ignored while it is being received), but an operator's set
     * replaces a set sent by a non-operator, and once an operator's set is used nobody else can replace it.
     * @return false when the face was ignored
     */
    public synchronized boolean addColFaceFrom(String partsName, ColFace face, byte status, java.util.UUID sender, boolean op) {
        if (this.colSource == null) {
            this.colSource = sender;
            this.colSourceOp = op;
        } else if (!sender.equals(this.colSource)) {
            if (!op || this.colSourceOp) {
                return false;
            }
            // an operator overrides a non-operator's set: start over with the operator's faces
            this.collisionObj = null;
            this.syncFinished = false;
            this.colSource = sender;
            this.colSourceOp = true;
        } else if (this.syncFinished) {
            if (!op || this.colSourceOp) {
                return false;
            }
        }
        this.addColFace(partsName, face, status);
        return true;
    }

    public CollisionObj getCollisionObj() {
        return this.collisionObj;
    }
}