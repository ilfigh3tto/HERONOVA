package com.legacyheroes.entity;

import com.legacyheroes.network.EffectKind;
import com.legacyheroes.registry.ModEntities;
import com.legacyheroes.registry.ModSounds;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Il masso che Hulk strappa dal terreno e lancia. */
public class BoulderEntity extends ThrowableProjectile {
    private static final EntityDataAccessor<BlockState> BLOCK = SynchedEntityData.defineId(BoulderEntity.class, EntityDataSerializers.BLOCK_STATE);
    private static final float DAMAGE = 26.0F;
    private static final double BLAST_RADIUS = 4.0;

    public BoulderEntity(EntityType<? extends BoulderEntity> type, Level level) {
        super(type, level);
    }

    public static void launch(ServerPlayer hulk, BlockState block) {
        BoulderEntity boulder = new BoulderEntity(ModEntities.BOULDER.get(), hulk.level());
        boulder.setOwner(hulk);
        boulder.entityData.set(BLOCK, block);
        Vec3 start = hulk.getEyePosition().add(hulk.getLookAngle().scale(1.8)).add(0.0, 0.5, 0.0);
        boulder.setPos(start.x, start.y, start.z);
        boulder.shootFromRotation(hulk, hulk.getXRot() - 4.0F, hulk.getYRot(), 0.0F, 1.9F, 0.2F);
        hulk.level().addFreshEntity(boulder);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(BLOCK, Blocks.STONE.defaultBlockState());
    }

    public BlockState block() {
        return entityData.get(BLOCK);
    }

    @Override
    protected float getGravity() {
        return 0.045F;
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && target != getOwner();
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!(level() instanceof ServerLevel level) || !(getOwner() instanceof ServerPlayer hulk)) {
            return;
        }
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(BLAST_RADIUS), entity -> entity != hulk)) {
            target.invulnerableTime = 0;
            target.hurt(damageSources().thrown(this, hulk), DAMAGE);
            Vec3 away = target.position().subtract(position());
            target.knockback(1.6, -away.x, -away.z);
        }
        EffectKind.DEBRIS.send(level, 0, position(), Vec3.ZERO, 4.0F, 34, 0xCDBB95);
        playSound(ModSounds.HEAVY_HIT.get(), 2.0F, 0.7F);
        discard();
    }
}
