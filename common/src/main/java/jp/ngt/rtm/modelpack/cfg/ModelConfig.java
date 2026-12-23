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

package jp.ngt.rtm.modelpack.cfg;


public abstract class ModelConfig extends ResourceConfig {
    /**
     * 選択ボタンのテクスチャのパス
     */
    public String buttonTexture;

    /**
     * ngto専用
     */
    public float scale;
    public float[] offset;

    /**
     * スムージング
     */
    public boolean smoothing;
    /**
     * 片面表示を行う(Obj, MqoではONのほうが軽くなる)
     */
    public boolean doCulling;
    /**
     * ポリゴンの精度<br>
     * "LOW":+-16.000の範囲のみ正常に描画される<br>
     * "MEDIUM":通常<br>
     */
    public String accuracy;

    public String serverScriptPath;

    public String guiScriptPath;
    public String guiTexture;

    /**
     * [xyzxyz], default:1x1x1
     */
    public float[] renderAABB;

    public String customIconTexture;
    
    /**
     * 当たり判定に使用するパーツ名
     * 現状VehicleModelのみ適用
     *
     */
    public String[] collisionParts;

    @Override
    public void init() {
        // 1.12 / AppleExtended never called ResourceConfig#init here, so the deprecated
        // "defaultData" of a model json was never converted to defaultValues (PictureMonitor scale 0, ...). Here it is;
        // "defaultValues" in the json still wins, and DataFormatter#initDataMap only fills keys a DataMap does not have.
        super.init();

        if (this.tags == null) {
            this.tags = "";
        }

        if (this.scale <= 0.0F) {
            this.scale = 1.0F;
        }

        if (this.offset == null || this.offset.length != 3) {
            this.offset = new float[3];
        }

        if (this.renderAABB == null || this.renderAABB.length != 6) {
            this.renderAABB = new float[]{0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F};
        }
    }

    public class Parts {
        /**
         * パーツを構成するオブジェクトの名前
         */
        public String[] objects;
        /**
         * 中心座標
         */
        public float[] pos;

        public void initParts() {
            if (this.objects == null) {
                this.objects = new String[0];
            }

            if (this.pos == null || this.pos.length != 3) {
                this.pos = new float[3];
            }
        }
    }

    public class ModelSource {
        /**
         * モデルファイルのパス(拡張子つきで)
         */
        public String modelFile;

        /**
         * マテリアル名と、それに対応するテクスチャファイルのパス<br>
         * {マテリアル名, テクスチャパス, ("Light", "AlphaBlend")}<br>
         * xxx_light0.png(消灯), xxx_light1.png(前照灯), xxx_light2.png（尾灯）
         */
        public String[][] textures;

        public String rendererPath;
        /**
         * rotation of a .bbmodel in degrees about x, y, z (x first), instead of the default
         * {0, 180, 0} that turns the Blockbench front (-Z) to the RTM front (+Z)
         */
        public float[] bbmodelRotation;
        /**
         * Bedrock animation files (.animation.json, paths as modelFile's) whose animations the
         * renderer can play besides the ones in the .bbmodel
         */
        public String[] bbAnimations;
        public String vertexShaderPath;
        public String fragmentShaderPath;
    }
}