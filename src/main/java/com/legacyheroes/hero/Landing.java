package com.legacyheroes.hero;

import com.legacyheroes.util.BeamTrace;
import com.legacyheroes.util.Velocity;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Chi scende dal cielo a gran velocità fa sentire l'impatto a chi gli sta vicino: lo solleva e lo scaraventa via. */
public final class Landing {
    private static final double MIN_SPEED = 0.62;
    private static final double FULL_SPEED = 2.2;
    /** Velocità di discesa dei tick precedenti: a terra è già zero. */
    private static final Map<UUID, Double> FALLING = new HashMap<>();

    private Landing() {
    }

    static void tick(ServerPlayer player, Hero hero) {
        double speed = FALLING.getOrDefault(player.getUUID(), 0.0);
        if (!player.onGround()) {
            FALLING.put(player.getUUID(), Math.max(-Velocity.of(player).y, speed * 0.8));
            return;
        }
        FALLING.remove(player.getUUID());
        // Spider-Man atterra leggero e Hulk ha già il suo schianto
        boolean strong = hero != null && hero != Heroes.SPIDER_MAN && hero != Heroes.HULK && hero.canFly(player);
        if (strong && speed > MIN_SPEED && !player.isInWater()) {
            impact(player, hero, (float) Mth.clamp((speed - MIN_SPEED) / (FULL_SPEED - MIN_SPEED), 0.0, 1.0));
        }
    }

    private static void impact(ServerPlayer player, Hero hero, float power) {
        float strength = hero == Heroes.DOCTOR_STRANGE ? 0.6F : 1.0F;
        double radius = 3.0 + 4.5 * power;
        for (LivingEntity target : BeamTrace.livingAround(player, player.position(), radius)) {
            Vec3 away = target.position().subtract(player.position()).multiply(1.0, 0.0, 1.0);
            double near = 1.0 - Math.min(1.0, away.length() / (radius + 1.0));
            Vec3 direction = away.lengthSqr() < 0.01 ? player.getLookAngle() : away.normalize();
            if (target.hurt(player.damageSources().playerAttack(player), (4.0F + 14.0F * power) * strength * (float) (0.4 + 0.6 * near))) {
                target.setDeltaMovement(direction.x * (0.35 + 0.8 * power), 0.4 + 0.5 * power * near, direction.z * (0.35 + 0.8 * power));
                target.hurtMarked = true;
            }
        }
    }

    static void forget(ServerPlayer player) {
        FALLING.remove(player.getUUID());
    }
}
