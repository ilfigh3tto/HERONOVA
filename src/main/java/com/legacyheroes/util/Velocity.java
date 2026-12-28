package com.legacyheroes.util;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** La velocità vera dei giocatori: sul server getDeltaMovement non la dice, perché a muoversi sono i client. */
public final class Velocity {
    private record Sample(Vec3 position, Vec3 velocity, int tick) {
    }

    private static final Map<UUID, Sample> SAMPLES = new HashMap<>();

    private Velocity() {
    }

    public static void track(ServerPlayer player) {
        Sample last = SAMPLES.get(player.getUUID());
        Vec3 moved = last == null ? Vec3.ZERO : player.position().subtract(last.position());
        // Un teletrasporto non è una corsa
        Vec3 velocity = moved.lengthSqr() > 100.0 || last == null ? Vec3.ZERO : last.velocity().lerp(moved, 0.6);
        SAMPLES.put(player.getUUID(), new Sample(player.position(), velocity, player.tickCount));
    }

    public static Vec3 of(Player player) {
        Sample sample = SAMPLES.get(player.getUUID());
        return sample == null ? player.getDeltaMovement() : sample.velocity();
    }

    public static void forget(Player player) {
        SAMPLES.remove(player.getUUID());
    }

    /** Fra quanti tick chi sta precipitando toccherà terra; un numero enorme se non sta cadendo. */
    public static double ticksToImpact(Player player) {
        double fall = -of(player).y;
        if (fall < 0.45 || player.onGround() || player.getAbilities().flying) {
            return Double.MAX_VALUE;
        }
        Vec3 feet = player.position();
        BlockHitResult ground = player.level().clip(new ClipContext(feet, feet.add(0.0, -160.0, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
        double height = ground.getType() == HitResult.Type.MISS ? 160.0 : feet.y - ground.getLocation().y;
        // La caduta accelera ancora: una stima prudente
        return height / Math.min(3.9, fall * 1.25 + 0.2);
    }
}
