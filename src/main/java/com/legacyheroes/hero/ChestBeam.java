package com.legacyheroes.hero;

import com.legacyheroes.mark.Mark;
import com.legacyheroes.network.ChestBeamPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.registry.ModDamageTypes;
import com.legacyheroes.registry.ModSounds;
import com.legacyheroes.suit.SuitPieces;
import com.legacyheroes.util.BeamTrace;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** L'unibeam che continua per tutta la sua durata e segue lo sguardo di chi lo spara. */
public final class ChestBeam {
    private static final int HIT_INTERVAL = 3;
    private static final double RANGE = 64.0;

    private record Firing(int until, float damagePerHit, double radius) {
    }

    private static final Map<UUID, Firing> ACTIVE = new HashMap<>();

    private ChestBeam() {
    }

    /**
     * @param damage danno di un raggio appena toccato; caricato al massimo arriva al triplo, distribuito nel tempo
     * @param charge da 0 a 1
     */
    static boolean fire(ServerPlayer player, float charge, float damage, double radius, boolean heavy) {
        int duration = 14 + Math.round(52.0F * charge);
        float total = damage * (1.0F + 2.0F * charge);
        ACTIVE.put(player.getUUID(), new Firing(player.tickCount + duration, total / Mth.ceil((float) duration / HIT_INTERVAL), radius * (1.0 + 0.6 * charge)));
        ModNetwork.sendToTracking(player, new ChestBeamPacket(player.getId(), duration, (heavy ? 1.7F : 1.0F) * (0.7F + 0.8F * charge)));
        player.level().playSound(null, player.blockPosition(), ModSounds.UNIBEAM.get(), SoundSource.PLAYERS, 1.2F + charge, 1.15F - 0.25F * charge);
        // Il contraccolpo
        Vec3 look = player.getLookAngle();
        player.push(-look.x * 0.35 * charge, 0.05, -look.z * 0.35 * charge);
        player.hurtMarked = true;
        return true;
    }

    static void tick(ServerPlayer player) {
        Firing firing = ACTIVE.get(player.getUUID());
        if (firing == null) {
            return;
        }
        if (player.tickCount > firing.until() || !player.isAlive()) {
            ACTIVE.remove(player.getUUID());
            return;
        }
        if (player.tickCount % HIT_INTERVAL != 0) {
            return;
        }
        BeamTrace trace = BeamTrace.cast(player, RANGE, firing.radius(), true);
        Mark mark = SuitPieces.wornMark(player);
        float power = mark == null ? 1.0F : mark.power();
        for (LivingEntity target : trace.targets()) {
            target.invulnerableTime = 0;
            if (target.hurt(ModDamageTypes.source(player.level(), ModDamageTypes.ENERGY_BEAM, player, player), firing.damagePerHit() * power)) {
                Vec3 look = player.getLookAngle();
                target.knockback(0.45, -look.x, -look.z);
            }
        }
        player.serverLevel().sendParticles(ParticleTypes.EXPLOSION, trace.end().x, trace.end().y, trace.end().z, 1, 0.2, 0.2, 0.2, 0.0);
        player.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, trace.end().x, trace.end().y, trace.end().z, 12, 0.3, 0.3, 0.3, 0.6);
    }

    public static void forget(ServerPlayer player) {
        ACTIVE.remove(player.getUUID());
    }
}
