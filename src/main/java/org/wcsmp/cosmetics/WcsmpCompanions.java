package org.wcsmp.cosmetics;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Entry point for the client-only WCSMP companion renderer. */
@Mod(WcsmpCompanions.MOD_ID)
public final class WcsmpCompanions {
    public static final String MOD_ID = "wcsmpcompanions";
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(BuiltInRegistries.ENTITY_TYPE, MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<CompanionEntity>> COMPANION =
            ENTITIES.register("companion", () -> EntityType.Builder
                    .of(CompanionEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f)
                    .noSummon()
                    .noSave()
                    .clientTrackingRange(64)
                    .updateInterval(20)
                    .build("companion"));

    public WcsmpCompanions(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(WcsmpCompanionClient::registerRenderers);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(WcsmpCompanionClient.class);
    }
}
