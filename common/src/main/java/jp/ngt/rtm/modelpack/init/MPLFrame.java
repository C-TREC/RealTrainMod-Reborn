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

package jp.ngt.rtm.modelpack.init;

import tw.com.c_trec.rtmr.client.LoadThreadClientAccess;

import javax.swing.*;

public final class MPLFrame extends JFrame {
    public static final int FRAME_WIDTH = 480;
    public static final int FRAME_HEIGHT = 360;

    public MPLFrame(int scale) {
        super("RealTrainMod");
        this.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        this.setSize(FRAME_WIDTH * scale, FRAME_HEIGHT * scale);
        // port: Display.getX()/getY(); the Fabric client entrypoint can run before the game window exists
        int[] winPos = LoadThreadClientAccess.getWindowPos();
        if (winPos != null) {
            this.setLocation(winPos[0], winPos[1]);
        } else {
            this.setLocationRelativeTo(null);
        }
        //this.setLocationByPlatform(true);
        this.setResizable(false);
        //this.setUndecorated(true);
        //this.setAlwaysOnTop(true);//最前面に表示
    }
}
