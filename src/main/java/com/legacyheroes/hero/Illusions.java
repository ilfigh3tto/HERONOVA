package com.legacyheroes.hero;

import com.legacyheroes.network.EffectKind;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Le Immagini di Ikonn: nove posti, otto in cerchio e uno al centro. Il vero Strange finisce ogni volta in uno a caso del cerchio,
 * in tutti gli altri c'è una proiezione che ripete ogni sua mossa.
 */
public final class Illusions {
    public static final int RING = 8;
    /** Il posto al centro del cerchio, sempre occupato da una proiezione. */
    public static final int CENTER = RING;
    public static final int DURATION = 360;
    private static final double RADIUS = 3.6;
    /** Quanto danno aggiunge ogni proiezione. */
    private static final float SHARE = 0.12F;
    /** Quante volte su dieci chi attacca colpisce la persona sbagliata. */
    private static final int DECOYS_IN_TEN = 7;
    private static final Map<UUID, Casting> CASTING = new HashMap<>();

    private record Casting(int seat, long until) {
    }

    private Illusions() {
    }

    private static Vec3 seat(int index) {
        double angle = Math.PI * 2.0 * index / RING;
        return index == CENTER ? Vec3.ZERO : new Vec3(Math.cos(angle) * RADIUS, 0.0, Math.sin(angle) * RADIUS);
    }

    /** Dove sta una proiezione, sapendo dov'è il vero Strange e quale posto occupa. */
    public static Vec3 place(Level level, Vec3 real, int realSeat, int index, boolean grounded) {
        Vec3 spot = real.add(seat(index)).subtract(seat(realSeat));
        if (!grounded) {
            return spot;
        }
        BlockHitResult ground = level.clip(new ClipContext(spot.add(0.0, 2.2, 0.0), spot.add(0.0, -3.0, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
        return ground.getType() == HitResult.Type.MISS || ground.isInside() ? spot : new Vec3(spot.x, ground.getLocation().y, spot.z);
    }

    static boolean cast(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 center = player.position();
        boolean grounded = player.onGround();
        List<Integer> seats = new ArrayList<>(IntStream.range(0, RING).boxed().toList());
        Collections.shuffle(seats, new Random(level.random.nextLong()));
        int chosen = CENTER;
        for (int candidate : seats) {
            Vec3 spot = place(level, center, CENTER, candidate, grounded).add(0.0, 0.02, 0.0);
            if (level.noCollision(player, player.getBoundingBox().move(spot.subtract(center)))) {
                chosen = candidate;
                player.teleportTo(spot.x, spot.y, spot.z);
                break;
            }
        }
        CASTING.put(player.getUUID(), new Casting(chosen, level.getGameTime() + DURATION));
        // Nella direzione viaggia il posto occupato: serve ai client per disegnare gli altri
        EffectKind.CLONES.send(level, player.getId(), center, new Vec3(chosen, 0.0, 0.0), RING, DURATION, 0xFF9A2E);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(32.0), mob -> mob.getTarget() == player)) {
            mob.setTarget(null);
        }
        return true;
    }

    private static Casting active(ServerPlayer player) {
        Casting casting = CASTING.get(player.getUUID());
        if (casting != null && player.level().getGameTime() >= casting.until()) {
            CASTING.remove(player.getUUID());
            return null;
        }
        return casting;
    }

    public static boolean isActive(ServerPlayer player) {
        return active(player) != null;
    }

    /** Il posto occupato dal vero Strange, o -1 se non ci sono proiezioni. */
    public static int seatOf(ServerPlayer player) {
        Casting casting = active(player);
        return casting == null ? -1 : casting.seat();
    }

    static void forget(ServerPlayer player) {
        CASTING.remove(player.getUUID());
    }

    /** Gli occhi del vero Strange e di tutte le proiezioni: ogni incantesimo parte da ognuno di loro. */
    static List<Vec3> sources(ServerPlayer player) {
        List<Vec3> sources = new ArrayList<>();
        sources.add(player.getEyePosition());
        Casting casting = active(player);
        for (int index = 0; casting != null && index <= CENTER; index++) {
            if (index != casting.seat()) {
                sources.add(place(player.level(), player.position(), casting.seat(), index, player.onGround()).add(0.0, player.getEyeHeight(), 0.0));
            }
        }
        return sources;
    }

    static float power(ServerPlayer player) {
        return isActive(player) ? 1.0F + SHARE * RING : 1.0F;
    }

    /** Il colpo era diretto a una proiezione? */
    static boolean decoys(ServerPlayer player, DamageSource source) {
        Casting casting = active(player);
        if (casting == null || !(source.getEntity() instanceof LivingEntity) || player.getRandom().nextInt(10) >= DECOYS_IN_TEN) {
            return false;
        }
        int hit = (casting.seat() + 1 + player.getRandom().nextInt(RING)) % (RING + 1);
        Vec3 spot = place(player.level(), player.position(), casting.seat(), hit, player.onGround()).add(0.0, 1.0, 0.0);
        player.serverLevel().sendParticles(ParticleTypes.FLAME, spot.x, spot.y, spot.z, 26, 0.25, 0.5, 0.25, 0.06);
        player.level().playSound(null, BlockPos.containing(spot), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8F, 1.3F);
        return true;
    }
}
