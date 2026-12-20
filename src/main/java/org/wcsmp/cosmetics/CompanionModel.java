package org.wcsmp.cosmetics;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/** Resolves the active companion's downloaded assets from the runtime pack. */
public final class CompanionModel extends GeoModel<CompanionEntity> {
    private static ResourceLocation asset(CompanionEntity companion, String folder, String suffix) {
        String id = companion.companionUuid().replaceAll("[^a-zA-Z0-9_-]", "_");
        return ResourceLocation.fromNamespaceAndPath(WcsmpCompanions.MOD_ID, folder + "/" + id + suffix);
    }

    @Override
    public ResourceLocation getModelResource(CompanionEntity companion) {
        return asset(companion, "geo", ".geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(CompanionEntity companion) {
        String id = companion.companionUuid().replaceAll("[^a-zA-Z0-9_-]", "_");
        long gameTime = companion.level().getGameTime();
        int frame = WcsmpCompanionClient.textureFrame(id, gameTime);
        return ResourceLocation.fromNamespaceAndPath(WcsmpCompanions.MOD_ID, "textures/" + id + "-" + frame + ".png");
    }

    @Override
    public ResourceLocation getAnimationResource(CompanionEntity companion) {
        return asset(companion, "animations", ".animation.json");
    }
}
