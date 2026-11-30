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

import jp.ngt.ngtlib.io.NGTFileLoader;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.network.PacketModelPack;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.List;

/**
 * S->Cへモデルパックを送信、Cから要求があれば開始
 */
public class ModelPackUploadThread extends Thread {
    private ByteBuffer buffer = ByteBuffer.allocate(RTMCore.PACKET_SIZE);

    public ModelPackUploadThread() {
        super("RTM ModelPack Upload");
    }

    public static void startThread() {
        startThread(null);
    }

    /**
     * port (security, user decision 2026-11-12): minimum time between two accepted "getModelPack" requests of one
     * player. The client (ModelPackLoadThread) repeats the request every 500 ms only until "setConnected" arrives,
     * so a second request within this time is a duplicate already in flight (or a flood).
     */
    public static final long REQUEST_INTERVAL_MS = 5000L;
    private static final java.util.Map<java.util.UUID, Long> LAST_REQUEST = new java.util.HashMap<>();
    private static final java.util.Map<java.util.UUID, Thread> RUNNING = new java.util.HashMap<>();

    /**
     * port (security, user decision 2026-11-12): 1.12 answered every "getModelPack" with "setConnected" to all players
     * and a new upload thread sending to all players, so one client could start any number of uploads. The answer is
     * kept (broadcast, as the 1.12 protocol), but a request is ignored while the upload started for the same player is
     * still running or within {@link #REQUEST_INTERVAL_MS} of their last accepted request; the client keeps asking
     * every 500 ms until it gets "setConnected", so an honest client is never left waiting.
     */
    public static synchronized boolean acceptRequest(java.util.UUID player, long now) {
        Thread running = RUNNING.get(player);
        if (running != null && running.isAlive()) {
            return false;
        }
        Long last = LAST_REQUEST.get(player);
        if (last != null && now - last < REQUEST_INTERVAL_MS) {
            return false;
        }
        if (LAST_REQUEST.size() > 256) {
            LAST_REQUEST.values().removeIf(t -> now - t >= REQUEST_INTERVAL_MS);
            RUNNING.values().removeIf(t -> !t.isAlive());
        }
        LAST_REQUEST.put(player, now);
        return true;
    }

    public static void startThread(java.util.UUID requester) {
        if (!RTMCore.useServerModelPack) {
            return;
        }
        ModelPackUploadThread thread = new ModelPackUploadThread();
        if (requester != null) {
            synchronized (ModelPackUploadThread.class) {
                RUNNING.put(requester, thread);
            }
        }
        thread.start();
    }

    @Override
    public void run() {
        NGTLog.debug("[RTM](UploadThread) Start uploading ModelPack");
        List<File> fileList = NGTFileLoader.findFile((file) -> {
            return file.getName().startsWith("ModelPack_") && file.getName().endsWith(".zip");
        });
        for (File file : fileList) {
            try {
                NGTLog.debug("[RTM](UploadThread) Start uploading " + file.getName());
                RTMCore.NETWORK_WRAPPER.sendToAll(new PacketModelPack("start_file:" + file.getName(), 0, ByteBuffer.allocate(RTMCore.PACKET_SIZE)));

                @SuppressWarnings("resource")
                FileChannel channel = new FileInputStream(file).getChannel();
                long size = channel.size();
                while (channel.read(this.buffer) >= 0) {
                    this.buffer.flip();
                    RTMCore.NETWORK_WRAPPER.sendToAll(new PacketModelPack(file.getName(), size, this.buffer));
                    this.buffer.clear();
                    this.sleep(100);
                }
                channel.close();
            } catch (IOException e) {
                e.printStackTrace();
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }
        RTMCore.NETWORK_WRAPPER.sendToAll(new PacketModelPack("finish", 0, ByteBuffer.allocate(RTMCore.PACKET_SIZE)));
        NGTLog.debug("[RTM](UploadThread) Finish uploading ModelPack");
    }
}