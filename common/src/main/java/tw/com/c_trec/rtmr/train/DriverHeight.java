package tw.com.c_trec.rtmr.train;

/**
 * How high a player sits in the driver position ({@code playerPos} of the model) of trains and other RTM vehicles:
 * config {@code Entity/driverHeight}, command {@code /rtm driverheight} ({@link DriverHeightCommand}). Each player
 * chooses the own height, which the other players see as well ({@link DriverHeights}); the server places every driver as
 * in 1.12.2.
 * Minecraft lowers a riding player by a fixed amount below the point the vehicle gives, 0.5 blocks in 1.7.10 and 0.35
 * in 1.12.2, so a {@code playerPos} chosen in one version is 0.15 blocks off in the other.
 */
public enum DriverHeight {
    /** 1.7.10 EntityPlayer#getYOffset (yOffset - 0.5), without the yOffset the player position included then */
    V1_7_10("1.7.10", -0.5D),
    /** 1.12.2 EntityPlayer#getYOffset */
    V1_12_2("1.12.2", -0.35D);

    public static final String CONFIG_KEY = "driverHeight";
    public static final DriverHeight DEFAULT = V1_12_2;
    public static final String[] CONFIG_VALUES = {V1_7_10.configValue, V1_12_2.configValue};

    public final String configValue;
    /** the player's feet relative to the riding point of the vehicle */
    public final double playerOffset;

    DriverHeight(String configValue, double playerOffset) {
        this.configValue = configValue;
        this.playerOffset = playerOffset;
    }

    /** anything that is not one of {@link #CONFIG_VALUES} reads as {@link #DEFAULT} */
    public static DriverHeight fromConfig(String value) {
        for (DriverHeight height : values()) {
            if (height.configValue.equals(value.trim())) {
                return height;
            }
        }
        return DEFAULT;
    }
}
