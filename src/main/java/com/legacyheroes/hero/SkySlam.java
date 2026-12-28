package com.legacyheroes.hero;

import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.network.EffectKind;
import com.legacyheroes.util.BeamTrace;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * L'ira del tuono: Thor sale in cielo, i fulmini gli piombano addosso da ogni parte e lui li scarica a terra.
 * Dall'impatto parte un'onda di scintille che avanza a ventaglio nella direzione in cui guarda.
 */
public final class SkySlam {
    private static final int RISE_TICKS = 13;
    private static final int DIVE_TICK = 46;
    private static final int GIVE_UP_TICK = 130;
    /** Metà dell'apertura del ventaglio: in tutto 210 gradi. */
    public static final float HALF_ANGLE = 105.0F;
    public static final float WAVE_RANGE = 20.0F;
    public static final int WAVE_TICKS = 24;
    private static final float WAVE_DAMAGE = 34.0F;
    private static final float CORE_DAMAGE = 46.0F;

    private static final class Slam {
        private int age;
        private int impactAge = -1;
        private Vec3 center = Vec3.ZERO;
        private Vec3 direction = Vec3.ZERO;
        private final Set<Integer> hit = new HashSet<>();
    }

    private static final Map<UUID, Slam> ACTIVE = new HashMap<>();

    private SkySlam() {
    }

    static boolean start(ServerPlayer player) {
        if (ACTIVE.containsKey(player.getUUID())) {
            return false;
        }
        ACTIVE.put(player.getUUID(), new Slam());
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        push(player, new Vec3(0.0, 2.3, 0.0));
        EffectKind.DEBRIS.send(player.serverLevel(), 0, player.position(), Vec3.ZERO, 2.4F, 26, 0xCDBB95);
        player.level().playSound(null, player.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_3, SoundSource.PLAYERS, 2.0F, 0.8F);
        return true;
    }

    public static boolean isActive(ServerPlayer player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    private static void push(ServerPlayer player, Vec3 velocity) {
        player.setDeltaMovement(velocity);
        player.hurtMarked = true;
        player.resetFallDistance();
    }

    static void tick(ServerPlayer player) {
        Slam slam = ACTIVE.get(player.getUUID());
        if (slam == null) {
            return;
        }
        slam.age++;
        if (slam.impactAge >= 0) {
            advance(player, slam);
        } else if (slam.age == RISE_TICKS) {
            player.setNoGravity(true);
            push(player, Vec3.ZERO);
        } else if (slam.age > RISE_TICKS && slam.age < DIVE_TICK) {
            gather(player, slam.age - RISE_TICKS);
        } else if (slam.age == DIVE_TICK) {
            player.setNoGravity(false);
            Vec3 look = player.getLookAngle();
            push(player, new Vec3(look.x * 0.7, -3.4, look.z * 0.7));
            player.level().playSound(null, player.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 5.0F, 1.2F);
        } else if (slam.age > DIVE_TICK) {
            player.resetFallDistance();
            if (player.onGround() || player.isInWater()) {
                impact(player, slam);
            } else if (slam.age > GIVE_UP_TICK) {
                forget(player);
            }
        }
    }

    /** I fulmini arrivano da punti diversi del cielo, sempre più fitti, e si scaricano sull'arma. */
    private static void gather(ServerPlayer player, int age) {
        player.resetFallDistance();
        if (age % 6 == 0) {
            push(player, Vec3.ZERO);
        }
        if (age % (age > 18 ? 2 : 4) != 0) {
            return;
        }
        ServerLevel level = player.serverLevel();
        RandomSource random = player.getRandom();
        Vec3 weapon = ThorHero.weaponTip(player);
        Vec3 from = weapon.add(Vec3.directionFromRotation(-12.0F - random.nextFloat() * 45.0F, random.nextFloat() * 360.0F).scale(24.0 + random.nextDouble() * 14.0));
        (age > 16 ? BeamStyle.GOLD_BOLT : BeamStyle.SKY_BOLT).send(level, from, weapon);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, weapon.x, weapon.y, weapon.z, 18, 0.3, 0.3, 0.3, 0.7);
        level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 2.0F, 0.9F + 0.02F * age);
    }

    private static void impact(ServerPlayer player, Slam slam) {
        ServerLevel level = player.serverLevel();
        slam.impactAge = 0;
        slam.center = player.position();
        slam.direction = Vec3.directionFromRotation(0.0F, player.getYRot());
        for (LivingEntity target : BeamTrace.livingAround(player, slam.center, 5.0)) {
            slam.hit.add(target.getId());
            strike(player, target, CORE_DAMAGE, target.position().subtract(slam.center));
        }
        for (int i = 0; i < 6; i++) {
            Vec3 around = Vec3.directionFromRotation(0.0F, i * 60.0F).scale(2.5);
            BeamStyle.GOLD_BOLT.send(level, slam.center.add(around.scale(3.0)).add(0.0, 40.0, 0.0), slam.center.add(around));
        }
        EffectKind.DEBRIS.send(level, 0, slam.center, Vec3.ZERO, 6.0F, 40, 0xCDBB95);
        EffectKind.SPARK_WAVE.send(level, player.getId(), slam.center, slam.direction, WAVE_RANGE, WAVE_TICKS, 0xFFC63A);
        Costumes.animate(player, "sky_slam_impact");
        level.playSound(null, player.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 8.0F, 0.6F);
        level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3.0F, 0.7F);
    }

    /** Fin dove è arrivata l'onda: la stessa formula serve al client per disegnarla. */
    public static float front(float age) {
        return 1.5F + (WAVE_RANGE - 1.5F) * Math.min(1.0F, age / WAVE_TICKS);
    }

    private static void advance(ServerPlayer player, Slam slam) {
        slam.impactAge++;
        float front = front(slam.impactAge);
        for (LivingEntity target : BeamTrace.livingAround(player, slam.center, front)) {
            Vec3 away = target.position().subtract(slam.center).multiply(1.0, 0.0, 1.0);
            boolean inside = away.lengthSqr() < 0.01 || away.normalize().dot(slam.direction) >= Math.cos(HALF_ANGLE * Mth.DEG_TO_RAD);
            if (inside && slam.hit.add(target.getId())) {
                strike(player, target, WAVE_DAMAGE, away);
                BeamStyle.GOLD_LIGHTNING.send(player.serverLevel(), target.position(), target.getBoundingBox().getCenter().add(0.0, 1.0, 0.0));
            }
        }
        if (slam.impactAge >= WAVE_TICKS) {
            ACTIVE.remove(player.getUUID());
        }
    }

    private static void strike(ServerPlayer player, LivingEntity target, float damage, Vec3 away) {
        target.invulnerableTime = 0;
        if (ThorHero.hurt(player, target, damage)) {
            Vec3 direction = away.lengthSqr() < 0.01 ? Vec3.ZERO : away.normalize();
            target.setDeltaMovement(direction.x * 0.9, 0.95, direction.z * 0.9);
            target.hurtMarked = true;
        }
    }

    public static void forget(ServerPlayer player) {
        if (ACTIVE.remove(player.getUUID()) != null) {
            player.setNoGravity(false);
        }
    }
}
