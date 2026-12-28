package com.legacyheroes.entity;

import com.legacyheroes.registry.ModEntities;
import com.legacyheroes.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Il portale dello sling ring. Chi lo attraversa, amico o nemico, esce dall'altra parte. */
public class PortalEntity extends Entity {
    private static final int LIFETIME = 320;
    private static final int COOLDOWN = 45;
    private static final double RADIUS = 1.35;
    private static final String LAST_TRIP = "legacyheroes_portal_trip";
    private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(PortalEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DESTINATION = SynchedEntityData.defineId(PortalEntity.class, EntityDataSerializers.STRING);

    private ServerLevel targetLevel;
    private Vec3 target = Vec3.ZERO;
    private boolean twinOpen;

    public PortalEntity(EntityType<? extends PortalEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** Si apre davanti a chi lo evoca, rivolto verso di lui. */
    public static void open(ServerPlayer caster, ServerLevel targetLevel, Vec3 target) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, caster.getYRot());
        Vec3 position = caster.position().add(forward.scale(2.6)).add(0.0, 0.05, 0.0);
        create(caster.serverLevel(), position, caster.getYRot(), targetLevel, target, LIFETIME, false);
    }

    private static void create(ServerLevel level, Vec3 position, float yaw, ServerLevel targetLevel, Vec3 target, int life, boolean twinOpen) {
        PortalEntity portal = new PortalEntity(ModEntities.PORTAL.get(), level);
        portal.targetLevel = targetLevel;
        portal.target = target;
        portal.twinOpen = twinOpen;
        portal.entityData.set(LIFE, life);
        portal.entityData.set(DESTINATION, targetLevel.dimension().location().toString());
        portal.moveTo(position.x, position.y, position.z, yaw, 0.0F);
        level.addFreshEntity(portal);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(LIFE, LIFETIME);
        entityData.define(DESTINATION, "");
    }

    public String destination() {
        return entityData.get(DESTINATION);
    }

    /** 0 = appena nato o appena sparito, 1 = aperto del tutto. */
    public float openness(float partialTick) {
        float age = tickCount + partialTick;
        float left = entityData.get(LIFE) - age;
        return Math.max(0.0F, Math.min(1.0F, Math.min(age / 16.0F, left / 12.0F)));
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        if (tickCount >= entityData.get(LIFE) || targetLevel == null) {
            discard();
            return;
        }
        if (tickCount % 24 == 0) {
            playSound(ModSounds.PORTAL_HUM.get(), 0.6F, 1.0F);
        }
        if (tickCount < 12) {
            return;
        }
        Vec3 normal = Vec3.directionFromRotation(0.0F, getYRot());
        for (Entity entity : level.getEntities(this, getBoundingBox().inflate(0.4), candidate -> candidate.isAlive() && !(candidate instanceof PortalEntity))) {
            Vec3 offset = entity.getBoundingBox().getCenter().subtract(position().add(0.0, RADIUS, 0.0));
            boolean onPlane = Math.abs(offset.dot(normal)) < 0.5 && offset.lengthSqr() < RADIUS * RADIUS * 1.3;
            if (onPlane && level.getGameTime() - entity.getPersistentData().getLong(LAST_TRIP) > COOLDOWN) {
                transport(entity);
            }
        }
    }

    private void transport(Entity entity) {
        Vec3 exit = target.add(Vec3.directionFromRotation(0.0F, getYRot()).scale(0.9));
        entity.getPersistentData().putLong(LAST_TRIP, targetLevel.getGameTime());
        level().playSound(null, entity.blockPosition(), ModSounds.PORTAL.get(), SoundSource.PLAYERS, 0.8F, 1.3F);
        if (entity instanceof ServerPlayer player) {
            player.teleportTo(targetLevel, exit.x, exit.y, exit.z, player.getYRot(), player.getXRot());
            player.resetFallDistance();
        } else if (targetLevel == level()) {
            entity.teleportTo(exit.x, exit.y, exit.z);
        } else {
            return;
        }
        if (!twinOpen) {
            // Il gemello nasce quando qualcuno arriva: prima il chunk potrebbe non esserci
            twinOpen = true;
            create(targetLevel, target, getYRot(), (ServerLevel) level(), position(), Math.max(60, entityData.get(LIFE) - tickCount), true);
        }
        targetLevel.playSound(null, BlockPos.containing(exit), ModSounds.PORTAL.get(), SoundSource.PLAYERS, 0.8F, 1.1F);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
