package com.legacyheroes.entity;

import com.legacyheroes.registry.ModDamageTypes;
import com.legacyheroes.registry.ModEntities;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.util.BeamTrace;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Micromissile a ricerca. L'esplosione ferisce i nemici ma non rompe i blocchi e risparmia chi l'ha lanciato. */
public class MissileEntity extends ThrowableItemProjectile {
    private static final int MAX_AGE = 80;
    private static final int HOMING_DELAY = 5;

    private LivingEntity target;
    private float damage;
    private double radius;
    private double speed;

    public MissileEntity(EntityType<? extends MissileEntity> type, Level level) {
        super(type, level);
    }

    public static void launch(ServerPlayer owner, Vec3 from, Vec3 velocity, LivingEntity target, float damage, double radius) {
        MissileEntity missile = new MissileEntity(ModEntities.MISSILE.get(), owner.level());
        missile.setOwner(owner);
        missile.setPos(from);
        missile.target = target;
        missile.damage = damage;
        missile.radius = radius;
        missile.speed = velocity.length();
        missile.setDeltaMovement(velocity);
        owner.level().addFreshEntity(missile);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.MICRO_MISSILE.get();
    }

    @Override
    protected float getGravity() {
        return 0.0F;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (tickCount > 2) {
                level().addParticle(tickCount % 3 == 0 ? ParticleTypes.SMOKE : ParticleTypes.SMALL_FLAME,
                        getX(), getY(), getZ(), 0.0, 0.0, 0.0);
            }
            return;
        }
        if (tickCount > MAX_AGE) {
            explode();
        } else if (tickCount > HOMING_DELAY && target != null && target.isAlive()) {
            speed = Math.min(2.0, speed + 0.08);
            Vec3 toTarget = target.getBoundingBox().getCenter().subtract(position()).normalize();
            setDeltaMovement(getDeltaMovement().normalize().lerp(toTarget, 0.35).normalize().scale(speed));
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide) {
            explode();
        }
    }

    private void explode() {
        if (level() instanceof ServerLevel level && getOwner() instanceof ServerPlayer owner) {
            for (LivingEntity victim : BeamTrace.livingAround(owner, position(), radius)) {
                // Più missili possono colpire insieme lo stesso bersaglio
                victim.invulnerableTime = 0;
                victim.hurt(ModDamageTypes.source(level, ModDamageTypes.MISSILE, this, owner), damage);
            }
            level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY(), getZ(), radius > 3.0 ? 6 : 1, 0.5, 0.5, 0.5, 0.0);
            level.playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE, getSoundSource(), 0.8F, 1.3F);
        }
        discard();
    }
}
