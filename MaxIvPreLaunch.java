package com.maxivcapture;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Applies the Max IV Capture money factor before CobbleDollars loads its common config.
 *
 * CobbleDollars already exposes cobbleDollarsIncomeMultiplier for wild/NPC/Quick Battle
 * rewards. We preserve that pack/admin value in a small sidecar file and multiply it,
 * rather than replacing the existing setting or multiplying it repeatedly each launch.
 */
public final class MaxIvPreLaunch implements PreLaunchEntrypoint {
    private static final Logger LOGGER = LoggerFactory.getLogger("maxivcapture");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    @Override
    public void onPreLaunch() {
        Path configDir = FabricLoader.getInstance().getConfigDir();
        Path moneyConfig = configDir.resolve("cobbledollars/common.json");
        if (!Files.exists(moneyConfig)) {
            LOGGER.info("Money boost: CobbleDollars common config not found yet; no money settings changed.");
            return;
        }

        try {
            double factor = readMoneyFactor(configDir.resolve("maxivcapture.properties"));
            factor = Math.max(1.0, Math.min(20.0, factor));

            JsonObject common = JsonParser.parseString(Files.readString(moneyConfig)).getAsJsonObject();
            if (!common.has("cobbleDollarsIncomeMultiplier") ||
                    !common.get("cobbleDollarsIncomeMultiplier").isJsonPrimitive()) {
                LOGGER.warn("Money boost: CobbleDollars config has no cobbleDollarsIncomeMultiplier; leaving it unchanged.");
                return;
            }

            Path baseFile = configDir.resolve("maxivcapture-cobbledollars-base.properties");
            double baseMultiplier;
            if (Files.exists(baseFile)) {
                Properties base = new Properties();
                try (InputStream in = Files.newInputStream(baseFile)) {
                    base.load(in);
                }
                baseMultiplier = Double.parseDouble(base.getProperty("cobbleDollarsIncomeMultiplier"));
            } else {
                baseMultiplier = common.get("cobbleDollarsIncomeMultiplier").getAsDouble();
                if (!Double.isFinite(baseMultiplier) || baseMultiplier < 0.0) {
                    LOGGER.warn("Money boost: invalid base CobbleDollars multiplier {}; leaving it unchanged.", baseMultiplier);
                    return;
                }
                Properties base = new Properties();
                base.setProperty("cobbleDollarsIncomeMultiplier", Double.toString(baseMultiplier));
                try (OutputStream out = Files.newOutputStream(baseFile)) {
                    base.store(out, "Original CobbleDollars multiplier saved by Max IV Capture. Do not edit unless resetting the original value.");
                }
            }

            if (!Double.isFinite(baseMultiplier) || baseMultiplier < 0.0) {
                LOGGER.warn("Money boost: saved base CobbleDollars multiplier is invalid; leaving the config unchanged.");
                return;
            }

            double applied = baseMultiplier * factor;
            common.addProperty("cobbleDollarsIncomeMultiplier", applied);
            Files.writeString(moneyConfig, GSON.toJson(common) + System.lineSeparator());
            LOGGER.info("Money boost: CobbleDollars battle income multiplier set to {} (original {} x Max IV Capture x{}).",
                    applied, baseMultiplier, factor);
        } catch (Throwable t) {
            LOGGER.warn("Money boost: could not update CobbleDollars common config; its current setting was left as-is where possible.", t);
        }
    }

    private static double readMoneyFactor(Path settingsFile) throws Exception {
        if (!Files.exists(settingsFile)) return 2.0;
        Properties settings = new Properties();
        try (InputStream in = Files.newInputStream(settingsFile)) {
            settings.load(in);
        }
        return Double.parseDouble(settings.getProperty("moneyGainMultiplier", "2.0").trim());
    }
}
