package com.legacyheroes.hero;

import com.legacyheroes.network.EffectKind;
import com.legacyheroes.registry.ModSounds;
import com.legacyheroes.util.BeamTrace;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Hulk afferra un nemico e lo sbatte a terra da una parte e dall'altra, come fece con un certo dio. */
public final class PunyGod {
    private static final int SWINGS = 5;
    private static final int SWING_TICKS = 7;
    private static final float DAMAGE = 9.0F;

    private record Grab(int target, int start) {
    }

    private static final Map<UUID, Grab> ACTIVE = new HashMap<>();

    private PunyGod() {
    }

    static boolean start(ServerPlayer player) {
        List<LivingEntity> targets = BeamTrace.cast(player, 6.5, 1.4, false).targets();
        if (targets.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.legacyheroes.no_targets"), true);
            return false;
        }
        LivingEntity target = targets.get(0);
        if (target.getBbHeight() > 5.0F || target instanceof ServerPlayer other && !player.canHarmPlayer(other)) {
            return false;
        }
        target.stopRiding();
        ACTIVE.put(player.getUUID(), new Grab(target.getId(), player.tickCount));
        return true;
    }

    /** Dove si trova la vittima: ad arco sopra la testa, da un fianco all'altro. */
    private static Vec3 position(ServerPlayer player, float age) {
        float swing = age / SWING_TICKS;
        int count = Mth.floor(swing);
        float along = swing - count;
        double side = (count % 2 == 0 ? 1.0 : -1.0) * Math.cos(Math.PI * along);
        double height = 3.4 * Math.sin(Math.PI * along);
        Vec3 right = Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F);
        Vec3 forward = Vec3.directionFromRotation(0.0F, player.getYRot());
        return player.position().add(right.scale(side * 2.4)).add(forward.scale(1.1)).add(0.0, height, 0.0);
    }

    static void tick(ServerPlayer player) {
        Grab grab = ACTIVE.get(player.getUUID());
        if (grab == null) {
            return;
        }
        int age = player.tickCount - grab.start();
        if (!(player.level().getEntity(grab.target()) instanceof LivingEntity target) || !target.isAlive() || age > SWINGS * SWING_TICKS) {
            if (player.level().getEntity(grab.target()) instanceof LivingEntity thrown && thrown.isAlive()) {
                Vec3 look = player.getLookAngle();
                thrown.setDeltaMovement(look.x * 2.2, 0.7, look.z * 2.2);
                thrown.hurtMarked = true;
            }
            ACTIVE.remove(player.getUUID());
            return;
        }
        Vec3 spot = position(player, age);
        target.teleportTo(spot.x, spot.y, spot.z);
        target.setDeltaMovement(Vec3.ZERO);
        target.resetFallDistance();
        if (age > 0 && age % SWING_TICKS == 0) {
            target.invulnerableTime = 0;
            HulkHero.hurt(player, target, DAMAGE);
            EffectKind.DEBRIS.send(player.serverLevel(), 0, spot, Vec3.ZERO, 1.8F, 22, 0xCDBB95);
            player.level().playSound(null, target.blockPosition(), ModSounds.HEAVY_HIT.get(), SoundSource.PLAYERS, 2.0F, 0.6F + 0.05F * (age / SWING_TICKS));
        }
    }

    public static void forget(ServerPlayer player) {
        ACTIVE.remove(player.getUUID());
    }
}
