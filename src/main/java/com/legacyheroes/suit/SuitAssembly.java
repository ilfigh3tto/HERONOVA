package com.legacyheroes.suit;

import com.legacyheroes.block.SuitGantryBlock;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.network.AssemblyPacket;
import com.legacyheroes.network.ModNetwork;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Vestizione un pezzo alla volta, con i tempi di {@link AssemblyTimeline}. I pezzi restano custoditi qui
 * finché non sono indossati: quelli che si vedono viaggiare sono disegnati dai client.
 */
public final class SuitAssembly {
    private static final Map<UUID, Job> JOBS = new HashMap<>();

    private static final class Job {
        private final Mark mark;
        private final Mark.Assembly method;
        private final boolean leaving;
        private final AssemblyTimeline timeline;
        private final Map<EquipmentSlot, ItemStack> pieces;
        private final BlockPos platform;
        private int age;

        private Job(Mark mark, Mark.Assembly method, boolean leaving, Map<EquipmentSlot, ItemStack> pieces, BlockPos platform) {
            this.mark = mark;
            this.method = method;
            this.leaving = leaving;
            this.timeline = AssemblyTimeline.of(method, leaving);
            this.pieces = new HashMap<>(pieces);
            this.platform = platform;
        }
    }

    private SuitAssembly() {
    }

    public static boolean isRunning(ServerPlayer player) {
        return JOBS.containsKey(player.getUUID());
    }

    public static boolean isPlatformBusy(BlockPos platform) {
        return JOBS.values().stream().anyMatch(job -> platform.equals(job.platform));
    }

    /** @param platform centro della piattaforma che esegue il montaggio, oppure null */
    public static void start(ServerPlayer player, Mark mark, Mark.Assembly method,
                             Map<EquipmentSlot, ItemStack> pieces, BlockPos platform) {
        finishNow(player);
        Job job = new Job(mark, method, false, pieces, platform);
        JOBS.put(player.getUUID(), job);
        begin(player, job);
        if (method == Mark.Assembly.NANO) {
            // I pezzi ci sono subito, ma i client li scoprono poco a poco mentre i naniti avanzano
            List.copyOf(job.pieces.keySet()).forEach(slot -> wear(player, job, slot));
        }
    }

    /** L'uscita dall'armatura. Con i naniti i pezzi restano addosso finché non si sono ritirati. */
    public static void startLeaving(ServerPlayer player, Mark mark, Mark.Assembly method, BlockPos platform) {
        finishNow(player);
        Job job = new Job(mark, method, true, Map.of(), platform);
        JOBS.put(player.getUUID(), job);
        begin(player, job);
    }

    private static void begin(ServerPlayer player, Job job) {
        if (job.platform != null) {
            // Al centro della pedana, rivolti verso un lato: così ogni braccio ha il suo angolo
            float yaw = Math.round(player.getYRot() / 90.0F) * 90.0F;
            Vec3 center = SuitGantryBlock.standingPoint(job.platform);
            player.teleportTo(player.serverLevel(), center.x, center.y, center.z, yaw, 0.0F);
        }
        ModNetwork.sendToTracking(player, new AssemblyPacket(player.getId(), job.mark.number(), job.method, job.leaving,
                Optional.ofNullable(job.platform), Math.round(player.getYRot() / 90.0F) * 90.0F));
        SoundEvent sound = switch (job.method) {
            case GANTRY -> SoundEvents.PISTON_EXTEND;
            case NANO -> SoundEvents.BEACON_POWER_SELECT;
            case SUITCASE, MANUAL -> SoundEvents.IRON_TRAPDOOR_OPEN;
            default -> SoundEvents.FIREWORK_ROCKET_LAUNCH;
        };
        play(player, sound, 0.9F, job.method == Mark.Assembly.NANO ? 1.9F : 1.2F);
    }

    public static void tick(ServerPlayer player) {
        Job job = JOBS.get(player.getUUID());
        if (job == null) {
            return;
        }
        job.age++;
        for (BodyPart part : BodyPart.values()) {
            int moment = job.leaving ? job.timeline.start(part) : job.timeline.end(part);
            if (job.method != Mark.Assembly.NANO && moment == job.age) {
                playArrival(player, job, part);
            }
        }
        for (EquipmentSlot slot : List.copyOf(job.pieces.keySet())) {
            if (job.age >= job.timeline.arrival(slot)) {
                wear(player, job, slot);
            }
        }
        if (job.method == Mark.Assembly.NANO && job.age % 4 == 0) {
            play(player, SoundEvents.AMETHYST_BLOCK_CHIME, 0.5F, 1.4F + job.age * 0.01F);
            play(player, SoundEvents.CHAIN_STEP, 0.5F, 1.9F);
        }
        if (job.method == Mark.Assembly.GANTRY && job.age % 11 == 0) {
            play(player, SoundEvents.PISTON_CONTRACT, 0.25F, 1.8F);
        }
        if (job.age >= job.timeline.duration()) {
            complete(player, job);
            play(player, job.leaving ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.BEACON_ACTIVATE, 0.7F, 1.8F);
        }
    }

    /** Completa subito: uscita dal gioco, morte, o una nuova armatura in arrivo. */
    public static void finishNow(ServerPlayer player) {
        Job job = JOBS.get(player.getUUID());
        if (job != null) {
            List.copyOf(job.pieces.keySet()).forEach(slot -> wear(player, job, slot));
            complete(player, job);
        }
    }

    private static void complete(ServerPlayer player, Job job) {
        JOBS.remove(player.getUUID());
        if (!job.leaving) {
            Hangar.of(player).markBuilt(job.mark.number());
        } else if (job.method == Mark.Assembly.NANO && SuitPieces.wornMark(player) == job.mark) {
            SuitCommands.stow(player, job.mark);
        }
    }

    private static void wear(ServerPlayer player, Job job, EquipmentSlot slot) {
        ItemStack piece = job.pieces.remove(slot);
        ItemStack previous = player.getItemBySlot(slot).copy();
        player.setItemSlot(slot, piece);
        if (!previous.isEmpty()) {
            SuitCommands.give(player, previous);
        }
    }

    private static void playArrival(ServerPlayer player, Job job, BodyPart part) {
        SoundEvent sound = switch (job.method) {
            case GANTRY -> SoundEvents.SMITHING_TABLE_USE;
            case SUITCASE, MANUAL -> SoundEvents.IRON_TRAPDOOR_CLOSE;
            case DROP -> SoundEvents.ANVIL_LAND;
            default -> SoundEvents.NETHERITE_BLOCK_PLACE;
        };
        float pitch = part == BodyPart.HELMET ? 1.7F : 1.1F + 0.07F * part.ordinal();
        play(player, sound, 0.8F, pitch);
        play(player, SoundEvents.IRON_DOOR_CLOSE, 0.4F, 1.8F);
    }

    private static void play(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
    }
}
