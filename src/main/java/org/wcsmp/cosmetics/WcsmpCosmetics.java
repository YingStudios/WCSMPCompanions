package org.wcsmp.cosmetics;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * WCSMP's small client-side integration layer for the pinned Skins & Capes
 * renderer. The renderer owns texture loading and player mixins; this mod owns
 * the WCSMP endpoint and keeps its generated source configuration consistent.
 */
@Mod(WcsmpCosmetics.MOD_ID)
public final class WcsmpCosmetics {
    public static final String MOD_ID = "wcsmpcosmetics";
    public static final String DEFAULT_API_BASE_URL = "http://168.119.83.90:25598";
    private static final String CONFIG_FILE = "wcsmpcosmetics.json";
    private static final String RENDERER_CONFIG_FILE = "skinsandcapes.json";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Pattern STRING_VALUE = Pattern.compile(
            "\\\"%s\\\"\\s*:\\s*\\\"([^\\\"]+)\\\""
    );
    private static final Pattern BOOLEAN_VALUE = Pattern.compile(
            "\\\"%s\\\"\\s*:\\s*(true|false)", Pattern.CASE_INSENSITIVE
    );

    public WcsmpCosmetics(net.neoforged.bus.api.IEventBus modBus) {
        modBus.addListener(this::onClientSetup);
        LOGGER.info("WCSMP Cosmetics client integration loaded");
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(this::ensureRendererConfiguration);
    }

    private void ensureRendererConfiguration() {
        Path configDir = FMLPaths.CONFIGDIR.get();
        try {
            Files.createDirectories(configDir);

            Path bridgeConfig = configDir.resolve(CONFIG_FILE);
            String bridgeJson = Files.exists(bridgeConfig)
                    ? Files.readString(bridgeConfig, StandardCharsets.UTF_8)
                    : "{}";
            String apiBaseUrl = readString(bridgeJson, "apiBaseUrl", DEFAULT_API_BASE_URL);
            apiBaseUrl = normalizeBaseUrl(apiBaseUrl);

            boolean enableSkin = true;
            boolean enableCape = true;
            boolean enableAnimation = true;
            Path rendererConfig = configDir.resolve(RENDERER_CONFIG_FILE);
            if (Files.exists(rendererConfig)) {
                String existing = Files.readString(rendererConfig, StandardCharsets.UTF_8);
                enableSkin = readBoolean(existing, "enableSkin", true);
                enableCape = readBoolean(existing, "enableCape", true);
                enableAnimation = readBoolean(existing, "enableAnimation", true);
            }

            String normalizedBridge = """
                    {
                      "apiBaseUrl": "%s",
                      "publicLookupByUuid": "/api/v1/cosmetics/players/{uuid_dashed}",
                      "publicLookupByName": "/api/v1/cosmetics/players/by-name/{nickname}"
                    }
                    """.formatted(escapeJson(apiBaseUrl));
            Files.writeString(bridgeConfig, normalizedBridge, StandardCharsets.UTF_8);

            String rendererJson = rendererConfigJson(apiBaseUrl, enableSkin, enableCape, enableAnimation);
            Files.writeString(rendererConfig, rendererJson, StandardCharsets.UTF_8);
            LOGGER.info("WCSMP cosmetics configured: public API {}", apiBaseUrl);
        } catch (IOException | RuntimeException error) {
            LOGGER.error("Could not configure WCSMP cosmetics: {}", error.getMessage());
        }
    }

    private static String rendererConfigJson(String baseUrl, boolean enableSkin,
                                             boolean enableCape, boolean enableAnimation) {
        return """
                {
                  "enableSkin": %s,
                  "enableCape": %s,
                  "enableAnimation": %s,
                  "loadlist": [
                    {
                      "name": "wcsmp-yingid-cosmetics",
                      "type": "api",
                      "priority": 100,
                      "url": "%s/api/v1/cosmetics/players/{uuid_dashed}",
                      "format": "json",
                      "json": { "skin": "skin.url", "cape": "cape.url", "model": "skin.model" }
                    },
                    {
                      "name": "wcsmp-yingid-cosmetics-by-name",
                      "type": "api",
                      "priority": 90,
                      "url": "%s/api/v1/cosmetics/players/by-name/{nickname}",
                      "format": "json",
                      "json": { "skin": "skin.url", "cape": "cape.url", "model": "skin.model" }
                    }
                  ]
                }
                """.formatted(enableSkin, enableCape, enableAnimation,
                escapeJson(baseUrl), escapeJson(baseUrl));
    }

    private static String readString(String json, String key, String fallback) {
        Matcher matcher = Pattern.compile(String.format(STRING_VALUE.pattern(), Pattern.quote(key)))
                .matcher(json);
        return matcher.find() ? matcher.group(1) : fallback;
    }

    private static boolean readBoolean(String json, String key, boolean fallback) {
        Matcher matcher = Pattern.compile(String.format(BOOLEAN_VALUE.pattern(), Pattern.quote(key)))
                .matcher(json);
        return matcher.find() ? Boolean.parseBoolean(matcher.group(1)) : fallback;
    }

    private static String normalizeBaseUrl(String value) {
        String base = value == null ? DEFAULT_API_BASE_URL : value.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        if (!base.startsWith("http://") && !base.startsWith("https://")) {
            throw new IllegalArgumentException("apiBaseUrl must start with http:// or https://");
        }
        return base;
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
