package tw.com.c_trec.rtmr.compat.script.shim;

/**
 * 1.12 World#getBiomeProvider for pack scripts (SHM 05C02 rain shield): getTemperatureAtHeight, which in 1.12 returned
 * the temperature it was given (the height is already in Biome#getTemperature(pos)).
 */
public final class LegacyBiomeProvider {
    public static final LegacyBiomeProvider INSTANCE = new LegacyBiomeProvider();

    private LegacyBiomeProvider() {
    }

    public float getTemperatureAtHeight(float temperature, int height) {
        return temperature;
    }

    public float func_76939_a(float temperature, int height) {
        return temperature;
    }
}
