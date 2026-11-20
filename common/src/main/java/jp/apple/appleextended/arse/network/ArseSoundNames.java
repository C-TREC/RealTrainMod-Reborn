package jp.apple.appleextended.arse.network;

/**
 * port: 1.12 vanilla sound event names that 1.13 renamed. The Sounder's default sound (and its fallback for an empty
 * NBT value) is the 1.12 name {@code minecraft:block.note.pling}, which 1.20.4 no longer has
 * ({@code minecraft:block.note_block.pling}); without this the default Sounder would be silent.
 * Only the note block family (block.note.X -> block.note_block.X) is translated, when a sound is played; stored
 * values stay as they are (same NBT as 1.12).
 */
public final class ArseSoundNames {
    private static final String OLD_NOTE = "minecraft:block.note.";
    private static final String NEW_NOTE = "minecraft:block.note_block.";

    private ArseSoundNames() {
    }

    public static String toCurrent(String name) {
        if (name != null && name.startsWith(OLD_NOTE)) {
            return NEW_NOTE + name.substring(OLD_NOTE.length());
        }
        return name;
    }
}
