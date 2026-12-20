package org.wcsmp.cosmetics;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

/** A client-only entity that follows the player with an active companion. */
public final class CompanionEntity extends Entity implements GeoEntity {
    private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
    private UUID ownerUuid;
    private String companionUuid = "";
    private double offsetX = -0.35;
    private double offsetY = -0.55;
    private double offsetZ = 0.15;
    private float scale = 1.0f;

    public CompanionEntity(EntityType<? extends CompanionEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public void configure(UUID ownerUuid, String companionUuid, double x, double y, double z, float scale) {
        this.ownerUuid = ownerUuid;
        this.companionUuid = companionUuid;
        this.offsetX = x;
        this.offsetY = y;
        this.offsetZ = z;
        this.scale = scale;
    }

    public UUID ownerUuid() { return ownerUuid; }
    public String companionUuid() { return companionUuid; }
    public float companionScale() { return scale; }

    @Override
    public void tick() {
        super.tick();
        syncToOwner();
    }

    /** Places the client-only entity beside its owner immediately after it is inserted. */
    public void syncToOwner() {
        if (!level().isClientSide || ownerUuid == null) return;
        Player owner = level().getPlayerByUUID(ownerUuid);
        if (owner == null || owner.isRemoved()) {
            discard();
            return;
        }
        float yaw = owner.getYRot() * ((float) Math.PI / 180.0f);
        double side = offsetX * Math.cos(yaw) - offsetZ * Math.sin(yaw);
        double forward = offsetX * Math.sin(yaw) + offsetZ * Math.cos(yaw);
        Vec3 target = owner.position().add(side, owner.getBbHeight() + offsetY, forward);
        setPos(target.x, target.y, target.z);
        setYRot(owner.getYRot());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "companion_controller", state -> {
            String animation = state.isMoving() ? "walk" : "idle";
            return state.setAndContinue(RawAnimation.begin().thenLoop(animation));
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animationCache;
    }
}
