package com.legacyheroes.suit;

import com.legacyheroes.entity.SuitPieceEntity;
import com.legacyheroes.mark.Mark;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Vestizione un pezzo alla volta. I pezzi restano custoditi qui finché non sono indossati:
 * quelli che si vedono volare sono solo una rappresentazione.
 */
public final class SuitAssembly {
    private static final Map<UUID, Job> JOBS = new HashMap<>();
    private static final int FLIGHT_TIMEOUT = 90;

    /** @param order ordine dei pezzi; @param interval tick fra un pezzo e il successivo */
    private record Style(List<EquipmentSlot> order, int interval, boolean flying) {
    }

    private static final List<EquipmentSlot> FROM_FEET =
            List.of(EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD);
    private static final List<EquipmentSlot> FROM_CHEST =
            List.of(EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HEAD);
    private static final Map<Mark.Assembly, Style> STYLES = Map.of(
            Mark.Assembly.GANTRY, new Style(FROM_FEET, 16, false),
            Mark.Assembly.SUITCASE, new Style(FROM_CHEST, 7, false),
            Mark.Assembly.NANO, new Style(FROM_CHEST, 5, false),
            Mark.Assembly.BRACELETS, new Style(FROM_CHEST, 7, true),
            Mark.Assembly.IMPLANTS, new Style(FROM_CHEST, 6, true),
            Mark.Assembly.DROP, new Style(FROM_FEET, 9, true));

    private static final class Job {
        private final Mark mark;
        private final Mark.Assembly method;
        private final Style style;
        private final Map<EquipmentSlot, ItemStack> pieces;
        private final Deque<EquipmentSlot> toLaunch;
        private int age;
        private int sinceLastLaunch;

        private Job(Mark mark, Mark.Assembly method, Map<EquipmentSlot, ItemStack> pieces) {
            this.mark = mark;
            this.method = method;
            this.style = STYLES.get(method);
            this.pieces = new HashMap<>(pieces);
            this.toLaunch = new ArrayDeque<>(style.order().stream().filter(pieces::containsKey).toList());
            this.sinceLastLaunch = style.interval();
        }
    }

    private SuitAssembly() {
    }

    public static boolean isRunning(ServerPlayer player) {
        return JOBS.containsKey(player.getUUID());
    }

    public static void start(ServerPlayer player, Mark mark, Mark.Assembly method, Map<EquipmentSlot, ItemStack> pieces) {
        finishNow(player);
        JOBS.put(player.getUUID(), new Job(mark, method, pieces));
    }

    public static void tick(ServerPlayer player) {
        Job job = JOBS.get(player.getUUID());
        if (job == null) {
            return;
        }
        job.age++;
        if (job.method == Mark.Assembly.GANTRY) {
            // I bracci tengono fermo chi sta sulla piattaforma
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 9, false, false));
        }
        if (!job.toLaunch.isEmpty() && ++job.sinceLastLaunch >= job.style.interval()) {
            job.sinceLastLaunch = 0;
            EquipmentSlot slot = job.toLaunch.poll();
            if (job.style.flying()) {
                SuitPieceEntity.launchTowards(player, job.pieces.get(slot), slot, job.method);
            } else {
                attach(player, job, slot);
            }
        }
        if (job.style.flying() && job.age > FLIGHT_TIMEOUT) {
            finishNow(player);
        }
    }

    /** Chiamato dal pezzo in volo quando raggiunge il corpo. */
    public static void onPieceArrived(ServerPlayer player, EquipmentSlot slot) {
        Job job = JOBS.get(player.getUUID());
        if (job != null && job.pieces.containsKey(slot)) {
            attach(player, job, slot);
        }
    }

    /** Completa subito la vestizione: uscita dal gioco, morte, o pezzi rimasti indietro. */
    public static void finishNow(ServerPlayer player) {
        Job job = JOBS.get(player.getUUID());
        if (job != null) {
            for (EquipmentSlot slot : List.copyOf(job.pieces.keySet())) {
                attach(player, job, slot);
            }
        }
    }

    private static void attach(ServerPlayer player, Job job, EquipmentSlot slot) {
        ItemStack piece = job.pieces.remove(slot);
        ItemStack previous = player.getItemBySlot(slot).copy();
        player.setItemSlot(slot, piece);
        if (!previous.isEmpty()) {
            SuitCommands.give(player, previous);
        }
        playEffects(player, job, slot);
        if (job.pieces.isEmpty()) {
            JOBS.remove(player.getUUID());
            Hangar.of(player).markBuilt(job.mark.number());
        }
    }

    private static void playEffects(ServerPlayer player, Job job, EquipmentSlot slot) {
        ServerLevel level = player.serverLevel();
        Vec3 position = player.position().add(0.0, heightOf(slot) * player.getBbHeight() / 1.8, 0.0);
        ParticleOptions particle = job.method == Mark.Assembly.NANO
                ? new DustParticleOptions(Vec3.fromRGB24(job.mark.primaryColor()).toVector3f(), 0.7F)
                : ParticleTypes.ELECTRIC_SPARK;
        level.sendParticles(particle, position.x, position.y, position.z, 40, 0.35, 0.25, 0.35, 0.05);

        SoundEvent sound = switch (job.method) {
            case GANTRY -> SoundEvents.PISTON_EXTEND;
            case SUITCASE -> SoundEvents.IRON_TRAPDOOR_CLOSE;
            case NANO -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case DROP -> SoundEvents.ANVIL_LAND;
            default -> SoundEvents.IRON_DOOR_CLOSE;
        };
        level.playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, 0.7F, 1.5F);
        if (job.method == Mark.Assembly.GANTRY) {
            level.playSound(null, player.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.PLAYERS, 0.6F, 1.4F);
        }
    }

    public static double heightOf(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> 1.65;
            case CHEST -> 1.15;
            case LEGS -> 0.6;
            default -> 0.15;
        };
    }
}
