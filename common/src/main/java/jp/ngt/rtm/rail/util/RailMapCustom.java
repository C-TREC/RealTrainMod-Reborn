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

package jp.ngt.rtm.rail.util;

import jp.ngt.ngtlib.io.ScriptUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.modelpack.ModelPackManager;

import javax.script.ScriptEngine;

public final class RailMapCustom extends RailMap {
    private RailPosition startRP;
    private RailPosition endRP;

    private ScriptEngine script;

    public RailMapCustom(RailPosition rp, String scriptName, String args) {
        this.startRP = rp;
        this.init(scriptName, args);
    }

    private void init(String scriptName, String args) {
        this.script = ScriptUtil.doScript(ModelPackManager.INSTANCE.getScript(scriptName));
        int split = (int) (this.getLength() * 4.0D);
        double[] dzx = this.getRailPos(split, split);
        double dy = this.getRailHeight(split, split);
        float yaw = this.getRailYaw(split, split);
        int x = NGTMath.floor(dzx[1]);
        int y = NGTMath.floor(dy);
        int z = NGTMath.floor(dzx[0]);
        int dir = NGTMath.floor(((yaw + 360.0F) % 360.0F) / 45.0F);
        this.endRP = new RailPosition(x, y, z, dir, 0);
    }

    public static String getDefaultArgs(String scriptName) {
        return getDefaultArgs(ScriptUtil.doScript(ModelPackManager.INSTANCE.getScript(scriptName)));
    }

    public static String getDefaultArgs(ScriptEngine se) {
        return (String) ScriptUtil.callSafely(se, "getDefaultArgs", "");
    }

    @Override
    public RailPosition getStartRP() {
        return this.startRP;
    }

    @Override
    public RailPosition getEndRP() {
        return this.endRP;
    }

    /**
     * port (user decision 2026-11-22): the shape script's answer; a script that fails (or answers nothing) leaves the
     * rail a plain one between its two ends (reported once) instead of crashing the game
     */
    private Object shape(String func, Object... args) {
        return ScriptUtil.callSafely(this.script, func, null, args);
    }

    private RailMapBasic plain;

    private RailMapBasic plain() {
        if (this.plain == null) this.plain = new RailMapBasic(this.startRP, this.endRP);
        return this.plain;
    }

    @Override
    public double getLength() {
        return this.shape("getLength") instanceof Number n ? n.doubleValue() : this.plain().getLength();
    }

    @Override
    public int getNearlestPoint(int split, double x, double z) {
        return this.shape("getNearlestPoint", split, x, z) instanceof Number n ? n.intValue() : this.plain().getNearlestPoint(split, x, z);
    }

    @Override
    public double[] getRailPos(int split, int index) {
        return this.shape("getPos", split, index) instanceof double[] d ? d : this.plain().getRailPos(split, index);
    }

    @Override
    public double getRailHeight(int split, int index) {
        return this.shape("getHeight", split, index) instanceof Number n ? n.doubleValue() : this.plain().getRailHeight(split, index);
    }

    @Override
    public float getRailYaw(int split, int index) {
        return this.shape("getYaw", split, index) instanceof Number n ? n.floatValue() + this.startRP.anchorYaw : this.plain().getRailYaw(split, index);
    }

    @Override
    public float getRailPitch(int split, int index) {
        return this.shape("getPitch", split, index) instanceof Number n ? n.floatValue() : this.plain().getRailPitch(split, index);
    }

    @Override
    public float getRailRoll(int split, int index) {
        return this.shape("getRoll", split, index) instanceof Number n ? n.floatValue() : this.plain().getRailRoll(split, index);
    }

}
