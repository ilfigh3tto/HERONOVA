package com.legacyheroes.entity;

import com.legacyheroes.mark.Mark;
import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.registry.ModDamageTypes;
import com.legacyheroes.registry.ModEntities;
import com.legacyheroes.suit.SuitPieces;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Armatura pilotata dall'IA: vola attorno al proprietario, spara ai nemici e dopo un po' se ne va. */
public class IronLegionEntity extends PathfinderMob implements OwnableEntity {
    private static final int FIRE_INTERVAL = 14;
    private static final int DEPARTURE_TICKS = 40;
    private static final double SIGHT_RANGE = 24.0;
    private static final float BEAM_DAMAGE = 7.0F;

    private ServerPlayer owner;
    private int lifetime = 1200;
    private double formationAngle;
    private float power = 1.0F;

    public IronLegionEntity(EntityType<? extends IronLegionEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 60.0)
                .add(Attributes.ARMOR, 12.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    public static void deploy(ServerPlayer owner, Mark mark, int index, int count, int lifetime) {
        IronLegionEntity drone = new IronLegionEntity(ModEntities.IRON_LEGION.get(), owner.level());
        drone.owner = owner;
        drone.lifetime = lifetime;
        drone.power = mark.power();
        drone.formationAngle = Math.PI * 2.0 * index / count;
        drone.setCustomName(mark.displayName());
        SuitPieces.createNew(mark).forEach((slot, stack) -> {
            drone.setItemSlot(slot, stack);
            drone.setDropChance(slot, 0.0F);
        });
        Vec3 start = owner.position().add(Math.cos(drone.formationAngle) * 14.0, 16.0, Math.sin(drone.formationAngle) * 14.0);
        drone.moveTo(start.x, start.y, start.z, owner.getYRot(), 0.0F);
        owner.level().addFreshEntity(drone);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (owner == null || owner.isRemoved() || owner.level() != level()) {
            discard();
            return;
        }
        if (--lifetime <= 0) {
            setDeltaMovement(getDeltaMovement().multiply(0.8, 1.0, 0.8).add(0.0, 0.08, 0.0));
            if (lifetime < -DEPARTURE_TICKS) {
                discard();
            }
            return;
        }
        LivingEntity enemy = findEnemy();
        setTarget(enemy);
        LivingEntity center = enemy != null ? enemy : owner;
        double distance = enemy != null ? 6.0 : 3.5;
        double angle = formationAngle + tickCount * 0.02;
        Vec3 station = center.position().add(Math.cos(angle) * distance, 2.5, Math.sin(angle) * distance);
        Vec3 offset = station.subtract(position());
        setDeltaMovement(getDeltaMovement().scale(0.75).add(offset.normalize().scale(Math.min(0.35, offset.length() * 0.08))));

        LivingEntity lookTarget = enemy != null ? enemy : owner;
        lookAt(lookTarget, 30.0F, 30.0F);
        if (enemy != null && tickCount % FIRE_INTERVAL == getId() % FIRE_INTERVAL && hasLineOfSight(enemy)) {
            fireAt(enemy);
        }
    }

    private LivingEntity findEnemy() {
        LivingEntity marked = owner.getLastHurtMob();
        if (isValidEnemy(marked)) {
            return marked;
        }
        LivingEntity attacker = owner.getLastHurtByMob();
        if (isValidEnemy(attacker)) {
            return attacker;
        }
        return level().getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(SIGHT_RANGE),
                        mob -> mob instanceof Enemy && isValidEnemy(mob) && hasLineOfSight(mob))
                .stream().min(Comparator.comparingDouble(owner::distanceToSqr)).orElse(null);
    }

    private boolean isValidEnemy(LivingEntity entity) {
        boolean friendly = entity == owner || entity instanceof OwnableEntity pet && owner.getUUID().equals(pet.getOwnerUUID());
        boolean allowedPlayer = !(entity instanceof Player player) || owner.canHarmPlayer(player) && !player.isCreative();
        return entity != null && entity.isAlive() && !friendly && allowedPlayer
                && entity.level() == level() && entity.distanceTo(owner) <= SIGHT_RANGE * 1.5;
    }

    private void fireAt(LivingEntity enemy) {
        Vec3 aim = enemy.getBoundingBox().getCenter();
        enemy.hurt(ModDamageTypes.source(level(), ModDamageTypes.ENERGY_BEAM, this, owner), BEAM_DAMAGE * power);
        BeamStyle.REPULSOR.send((ServerLevel) level(), getEyePosition().add(0.0, -0.3, 0.0), aim);
        playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 0.6F, 1.8F);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return super.isInvulnerableTo(source) || owner != null && source.getEntity() == owner;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public UUID getOwnerUUID() {
        return owner == null ? null : owner.getUUID();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }
}
