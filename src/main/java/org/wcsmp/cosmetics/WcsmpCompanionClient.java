package org.wcsmp.cosmetics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.net.URLEncoder;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import net.minecraft.world.entity.player.Player;

/** Client integration for the public WCSMP companion catalogue. */
@EventBusSubscriber(modid = WcsmpCompanions.MOD_ID, value = Dist.CLIENT)
public final class WcsmpCompanionClient {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String API_BASE = "http://168.119.83.90:25598";
    private static final Path PACK_ROOT = FMLPaths.CONFIGDIR.get().resolve("wcsmpcompanions");
    private static final HttpClient HTTP = HttpClient.newBuilder().build();
    private static final Map<UUID, CompanionDefinition> definitions = new ConcurrentHashMap<>();
    private static final Map<UUID, CompanionEntity> entities = new ConcurrentHashMap<>();
    private static final Map<String, Integer> textureFrames = new ConcurrentHashMap<>();
    private static final long TEXTURE_FRAME_TICKS = 2L;
    private static volatile boolean refreshing;
    private static volatile boolean packRegistered;
    private static volatile boolean packReady;
    private static long nextRefresh;

    private WcsmpCompanionClient() {}

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WcsmpCompanions.COMPANION.get(), CompanionRenderer::new);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            clearEntities();
            return;
        }
        if (minecraft.level.getGameTime() >= nextRefresh && !refreshing) {
            nextRefresh = minecraft.level.getGameTime() + 600;
            refresh(minecraft);
        }
        syncEntities(minecraft);
    }

    private static void refresh(Minecraft minecraft) {
        refreshing = true;
        Map<UUID, String> players = new HashMap<>();
        for (Player player : minecraft.level.players()) players.put(player.getUUID(), player.getGameProfile().getName());
        CompletableFuture.runAsync(() -> {
            Map<UUID, CompanionDefinition> found = new HashMap<>();
            for (Map.Entry<UUID, String> player : players.entrySet()) {
                try {
                    CompanionDefinition definition = fetchDefinition(player.getKey(), player.getValue());
                    if (definition != null) {
                        downloadAssets(definition);
                        found.put(player.getKey(), definition);
                    }
                } catch (Exception ignored) {
                    // A cosmetic failure must never prevent a player from joining or playing.
                }
            }
            if (!found.isEmpty()) ensureResourcePack();
            minecraft.execute(() -> {
                definitions.clear();
                definitions.putAll(found);
                refreshing = false;
            });
        });
    }

    private static CompanionDefinition fetchDefinition(UUID player, String playerName) throws IOException, InterruptedException {
        String username = URLEncoder.encode(playerName, StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create(API_BASE + "/api/v1/cosmetics/players/by-name/" + username))
                .header("Accept", "application/json").GET().build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() / 100 != 2) return null;
        JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
        JsonElement value = root.get("companion");
        if (value == null || value.isJsonNull() || !value.isJsonObject()) return null;
        JsonObject companion = value.getAsJsonObject();
        String id = companion.get("uuid").getAsString();
        JsonObject model = companion.getAsJsonObject("model");
        JsonObject texture = companion.getAsJsonObject("texture");
        JsonObject animation = companion.getAsJsonObject("animation");
        JsonObject offset = companion.has("offset") ? companion.getAsJsonObject("offset") : new JsonObject();
        return new CompanionDefinition(player, id,
                model.get("url").getAsString(), texture.get("url").getAsString(),
                animation == null ? null : animation.get("url").getAsString(),
                number(offset, "x", -0.35), number(offset, "y", -0.55), number(offset, "z", 0.15),
                (float) number(companion, "scale", 1));
    }

    private static double number(JsonObject object, String key, double fallback) {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsDouble() : fallback;
    }

    private static void downloadAssets(CompanionDefinition definition) throws IOException, InterruptedException {
        String safe = definition.companionUuid.replaceAll("[^a-zA-Z0-9_-]", "_");
        byte[] modelBytes = downloadBytes(definition.modelUrl);
        Files.write(PACK_ROOT.resolve("assets/wcsmpcompanions/geo/" + safe + ".geo.json"), modelBytes);

        int[] textureSize = declaredTextureSize(modelBytes);
        byte[] textureBytes = downloadBytes(definition.textureUrl);
        writeTextureFrames(textureBytes, safe, textureSize[0], textureSize[1]);
        if (definition.animationUrl != null) {
            download(definition.animationUrl, PACK_ROOT.resolve("assets/wcsmpcompanions/animations/" + safe + ".animation.json"));
        }
    }

    /** Reads the UV canvas declared by the Bedrock geometry file. */
    private static int[] declaredTextureSize(byte[] modelBytes) {
        try {
            JsonObject root = JsonParser.parseString(new String(modelBytes, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject geometry = root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
            JsonObject description = geometry.getAsJsonObject("description");
            return new int[] {
                    description.get("texture_width").getAsInt(),
                    description.get("texture_height").getAsInt()
            };
        } catch (Exception error) {
            LOGGER.warn("WCSMP companion model did not declare a valid texture size; leaving texture unchanged", error);
            return new int[] { -1, -1 };
        }
    }

    /**
     * Splits the catalogue texture, a vertical strip of animation frames, into one texture per frame.
     *
     * @param textureBytes   the downloaded PNG
     * @param safe           the sanitized companion id used in file names
     * @param expectedWidth  the UV canvas width declared by the model
     * @param expectedHeight the UV canvas height declared by the model
     * @throws IOException if a frame cannot be encoded or written
     */
    private static void writeTextureFrames(byte[] textureBytes, String safe, int expectedWidth, int expectedHeight) throws IOException {
        BufferedImage source = ImageIO.read(new ByteArrayInputStream(textureBytes));
        Path textureRoot = PACK_ROOT.resolve("assets/wcsmpcompanions/textures");
        Files.createDirectories(textureRoot);
        if (source == null || expectedWidth <= 0 || expectedHeight <= 0) {
            writeSingleTexture(textureRoot, textureBytes, safe);
            return;
        }

        // Catalogue textures may be authored at a higher resolution than the model's UV canvas
        // (64 px wide for a 32 px canvas). GeckoLib normalizes UVs by the declared canvas, so the
        // frame keeps the PNG's full width and only its height is derived from the canvas ratio.
        int frameWidth = source.getWidth();
        long scaledHeight = (long) frameWidth * expectedHeight;
        int frameHeight = (int) (scaledHeight / expectedWidth);
        if (scaledHeight % expectedWidth != 0 || frameHeight <= 0 || source.getHeight() % frameHeight != 0) {
            LOGGER.warn("WCSMP companion texture {}x{} is not a strip of frames for a {}x{} UV canvas; leaving it unchanged",
                    source.getWidth(), source.getHeight(), expectedWidth, expectedHeight);
            writeSingleTexture(textureRoot, textureBytes, safe);
            return;
        }

        int frameCount = source.getHeight() / frameHeight;
        for (int frame = 0; frame < frameCount; frame++) {
            BufferedImage image = source.getSubimage(0, frame * frameHeight, frameWidth, frameHeight);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (!ImageIO.write(image, "png", output)) throw new IOException("could not encode companion texture frame");
            Files.write(textureRoot.resolve(safe + "-" + frame + ".png"), output.toByteArray());
        }
        textureFrames.put(safe, frameCount);
        LOGGER.info("Split WCSMP companion texture {}x{} into {} {}x{} frames for a {}x{} UV canvas",
                source.getWidth(), source.getHeight(), frameCount, frameWidth, frameHeight, expectedWidth, expectedHeight);
    }

    private static void writeSingleTexture(Path textureRoot, byte[] textureBytes, String safe) throws IOException {
        Files.write(textureRoot.resolve(safe + "-0.png"), textureBytes);
        textureFrames.put(safe, 1);
    }

    static int textureFrame(String safe, long gameTime) {
        int count = textureFrames.getOrDefault(safe, 1);
        return count <= 1 ? 0 : (int) ((gameTime / TEXTURE_FRAME_TICKS) % count);
    }

    private static void download(String url, Path target) throws IOException, InterruptedException {
        Files.createDirectories(target.getParent());
        Files.write(target, downloadBytes(url));
    }

    private static byte[] downloadBytes(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).GET().build();
        HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() / 100 != 2 || response.body().length > 16 * 1024 * 1024) throw new IOException("asset download failed");
        return response.body();
    }

    private static void ensureResourcePack() {
        if (packRegistered) return;
        try {
            Files.createDirectories(PACK_ROOT.resolve("assets/wcsmpcompanions"));
            Files.writeString(PACK_ROOT.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":34,\"description\":\"WCSMP companion assets\"}}", StandardCharsets.UTF_8);
            PackLocationInfo info = new PackLocationInfo("wcsmp-companions", Component.literal("WCSMP Companions"), PackSource.BUILT_IN, Optional.empty());
            Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
                @Override public net.minecraft.server.packs.PackResources openPrimary(PackLocationInfo location) { return new PathPackResources(location, PACK_ROOT); }
                @Override public net.minecraft.server.packs.PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) { return new PathPackResources(location, PACK_ROOT); }
            };
            Pack pack = Pack.readMetaAndCreate(info, supplier, PackType.CLIENT_RESOURCES,
                    new PackSelectionConfig(false, Pack.Position.TOP, false));
            if (pack == null) return;
            Minecraft minecraft = Minecraft.getInstance();
            PackRepository repository = minecraft.getResourcePackRepository();
            repository.addPackFinder((RepositorySource) consumer -> consumer.accept(pack));
            repository.reload();
            repository.addPack("wcsmp-companions");
            packRegistered = true;
            packReady = false;
            // Resource reload is asynchronous. GeckoLib discovers and bakes geo files
            // during this reload, so do not create entities until it has completed.
            minecraft.reloadResourcePacks().whenComplete((ignored, error) -> minecraft.execute(() -> {
                if (error != null) {
                    LOGGER.error("Failed to reload WCSMP companion resources", error);
                    packReady = false;
                } else {
                    packReady = true;
                    LOGGER.info("WCSMP companion resources are ready");
                }
            }));
        } catch (Exception ignored) {
            // Rendering remains optional if a local resource pack cannot be installed.
        }
    }

    private static void syncEntities(Minecraft minecraft) {
        if (!packReady) return;
        Set<UUID> live = new HashSet<>();
        for (Map.Entry<UUID, CompanionDefinition> entry : definitions.entrySet()) {
            UUID ownerUuid = entry.getKey();
            live.add(ownerUuid);
            CompanionEntity entity = entities.get(ownerUuid);
            if (entity == null || entity.isRemoved() || !entry.getValue().companionUuid.equals(entity.companionUuid())) {
                if (entity != null) entity.discard();
                CompanionDefinition d = entry.getValue();
                entity = new CompanionEntity(WcsmpCompanions.COMPANION.get(), minecraft.level);
                entity.configure(ownerUuid, d.companionUuid, d.offsetX, d.offsetY, d.offsetZ, d.scale);
                entities.put(ownerUuid, entity);
                // ClientLevel intentionally does not implement LevelWriter.addFreshEntity
                // (that method returns false on the client). Add cosmetic entities through
                // the client-specific path or they are never inserted into the render list.
                minecraft.level.addEntity(entity);
                entity.syncToOwner();
                LOGGER.info("Spawned WCSMP companion {} for {}", d.companionUuid, ownerUuid);
            }
        }
        entities.entrySet().removeIf(entry -> {
            if (!live.contains(entry.getKey())) { entry.getValue().discard(); return true; }
            return false;
        });
    }

    private static void clearEntities() {
        entities.values().forEach(CompanionEntity::discard);
        entities.clear();
        definitions.clear();
    }

    private record CompanionDefinition(UUID ownerUuid, String companionUuid, String modelUrl, String textureUrl,
                                       String animationUrl, double offsetX, double offsetY, double offsetZ, float scale) {}
}
