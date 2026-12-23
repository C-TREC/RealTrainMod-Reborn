package tw.com.c_trec.rtmr.serverpack;

import java.io.File;

/**
 * Server packs, client side: the path an entry of a received pack has for RTM's file scan
 * ({@code NGTFileLoader#findFile}); nothing exists there on disk. {@code <game>/rtm_server_packs/<pack>/<entry>}, the
 * shape callers parse (the pack name as archive name, "assets/<domain>/..." after it).
 * {@code NGTFileLoader#getInputStreamFromFile} opens it from its pack.
 */
public final class ServerPackFile extends File {
    public final VirtualServerPack pack;
    public final String entry;

    ServerPackFile(VirtualServerPack pack, String entry) {
        super(pack.getFile(), entry);
        this.pack = pack;
        this.entry = entry;
    }
}
