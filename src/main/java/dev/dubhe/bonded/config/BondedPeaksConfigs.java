package dev.dubhe.bonded.config;

import dev.anvilcraft.lib.v2.config.ConfigManager;
import dev.dubhe.bonded.BondedPeaks;

import java.util.Objects;

/** Holder for the active {@link BondedPeaksConfig} instance with test override support. */
public final class BondedPeaksConfigs {
    private static volatile BondedPeaksConfig instance = new BondedPeaksConfig();

    private BondedPeaksConfigs() {
    }

    public static void register() {
        instance = ConfigManager.register(BondedPeaks.MOD_ID, BondedPeaksConfig::new);
    }

    public static BondedPeaksConfig get() {
        return instance;
    }

    public static void setForTest(BondedPeaksConfig config) {
        instance = Objects.requireNonNull(config, "config");
    }
}
