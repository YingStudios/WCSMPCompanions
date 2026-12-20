package org.wcsmp.cosmetics;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public final class CompanionRenderer extends GeoEntityRenderer<CompanionEntity> {
    // WCSMP's catalogue models are authored in Bedrock pixel coordinates. GeckoLib
    // accepts those coordinates but the companion actor needs a quarter-size world
    // normalization to match the catalogue preview and a player-scale companion.
    private static final float CATALOGUE_SCALE = 0.25f;

    public CompanionRenderer(EntityRendererProvider.Context context) {
        super(context, new CompanionModel());
        shadowRadius = 0.0f;
    }

    @Override
    public void preRender(PoseStack poseStack, CompanionEntity companion, BakedGeoModel model,
                          MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender,
                          float partialTick, int packedLight, int packedOverlay, int colour) {
        float scale = CATALOGUE_SCALE * Math.max(0.01f, companion.companionScale());
        poseStack.scale(scale, scale, scale);
        super.preRender(poseStack, companion, model, bufferSource, buffer, isReRender,
                partialTick, packedLight, packedOverlay, colour);
    }
}
