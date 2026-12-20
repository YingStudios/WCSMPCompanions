package org.wcsmp.cosmetics;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public final class CompanionRenderer extends GeoEntityRenderer<CompanionEntity> {
    public CompanionRenderer(EntityRendererProvider.Context context) {
        super(context, new CompanionModel());
        shadowRadius = 0.0f;
    }
}
