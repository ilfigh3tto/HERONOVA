package com.legacyheroes.suit;

import com.legacyheroes.item.MarkArmorItem;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.network.AssemblyPacket;
import com.legacyheroes.network.AssemblySyncPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.registry.ModSounds;
import com.legacyheroes.util.Velocity;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Vestizione un pezzo alla volta, con i tempi di {@link AssemblyTimeline}. I pezzi restano custoditi qui
 * finché non sono indossati: quelli che si vedono viaggiare sono disegnati dai client.
 * Il lavoro della piattaforma si può interrompere e riprende da dove era rimasto.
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
        private final long seed;
        /** Avanza da zero alla fine, o torna indietro quando l'armatura viene tolta. */
        private float age;
        private float speed = 1.0F;

        private Job(Mark mark, Mark.Assembly method, boolean leaving, Map<EquipmentSlot, ItemStack> pieces, BlockPos platform, long seed, float departure) {
            this.mark = mark;
            this.method = method;
            this.leaving = leaving;
            this.timeline = AssemblyTimeline.of(method, leaving, seed);
            this.pieces = new HashMap<>(pieces);
            this.platform = platform;
            this.seed = seed;
            this.age = timeline.isReversed() ? timeline.duration() : departure;
        }

        private boolean isDone() {
            return timeline.isReversed() ? age <= 0.0F : age >= timeline.duration();
        }

        /** I bracci tolgono i pezzi uno per uno; altrove spariscono tutti insieme quando l'armatura se ne va. */
        private boolean unmountsPiecewise() {
            return leaving && method == Mark.Assembly.GANTRY;
        }

        private boolean isMounted(BodyPart part) {
            return age >= timeline.end(part);
        }
    }

    private SuitAssembly() {
    }

    /** Dalla teca i pezzi partono solo quando il vetro si è aperto: il tempo comincia prima dello zero. */
    public static float departure(Vec3 origin) {
        return origin == null ? 0.0F : -12.0F;
    }

    public static boolean isRunning(ServerPlayer player) {
        return JOBS.containsKey(player.getUUID());
    }

    /** true se i bracci di una piattaforma hanno un lavoro da finire su questo giocatore. */
    public static boolean isOnGantry(ServerPlayer player) {
        Job job = JOBS.get(player.getUUID());
        return job != null && job.method == Mark.Assembly.GANTRY;
    }

    public static Set<BodyPart> pending(ServerPlayer player) {
        Job job = JOBS.get(player.getUUID());
        if (job == null || job.leaving && !job.unmountsPiecewise() && job.method != Mark.Assembly.NANO) {
            return Set.of();
        }
        Set<BodyPart> pending = EnumSet.noneOf(BodyPart.class);
        for (BodyPart part : BodyPart.values()) {
            if (!job.isMounted(part)) {
                pending.add(part);
            }
        }
        return pending;
    }

    /**
     * @param platform centro della piattaforma che esegue il montaggio, oppure null
     * @param origin   da dove arrivano i pezzi in volo, oppure null per farli scendere dal cielo
     */
    public static void start(ServerPlayer player, Mark mark, Mark.Assembly method,
                             Map<EquipmentSlot, ItemStack> pieces, BlockPos platform, Vec3 origin) {
        finishNow(player);
        Job job = new Job(mark, method, false, pieces, platform, player.getRandom().nextLong(), departure(origin));
        JOBS.put(player.getUUID(), job);
        begin(player, job, origin);
        if (method == Mark.Assembly.NANO) {
            // I pezzi ci sono subito, ma i client li scoprono poco a poco mentre i naniti avanzano
            List.copyOf(job.pieces.keySet()).forEach(slot -> wear(player, job, slot));
        }
    }

    /** L'uscita dall'armatura. Con naniti e bracci i pezzi restano addosso finché non è il loro momento. */
    public static void startLeaving(ServerPlayer player, Mark mark, Mark.Assembly method, BlockPos platform, Vec3 origin) {
        finishNow(player);
        Job job = new Job(mark, method, true, Map.of(), platform, player.getRandom().nextLong(), 0.0F);
        JOBS.put(player.getUUID(), job);
        begin(player, job, origin);
    }

    private static void begin(ServerPlayer player, Job job, Vec3 origin) {
        ModNetwork.sendToTracking(player, new AssemblyPacket(player.getId(), job.mark.number(), job.method, job.leaving,
                Optional.ofNullable(job.platform), Optional.ofNullable(origin), player.yBodyRot, job.seed));
        SoundEvent sound = switch (job.method) {
            case GANTRY -> ModSounds.SERVO.get();
            case NANO -> ModSounds.NANITES.get();
            case SUITCASE, MANUAL, AUTOPILOT -> SoundEvents.IRON_TRAPDOOR_OPEN;
            default -> SoundEvents.FIREWORK_ROCKET_LAUNCH;
        };
        play(player, sound, 0.9F, 1.1F);
    }

    /** Ferma (0) o cambia la velocità dei bracci. */
    public static void setSpeed(ServerPlayer player, float speed) {
        Job job = JOBS.get(player.getUUID());
        if (job != null && job.speed != speed) {
            job.speed = speed;
            ModNetwork.sendToTracking(player, new AssemblySyncPacket(player.getId(), job.age, speed, false));
        }
    }

    public static void tick(ServerPlayer player) {
        Job job = JOBS.get(player.getUUID());
        if (job != null && !job.leaving && job.method != Mark.Assembly.GANTRY) {
            hurryIfFalling(player, job);
        }
        if (job == null || job.speed == 0.0F) {
            return;
        }
        float before = job.age;
        job.age += job.timeline.isReversed() ? -job.speed : job.speed;
        for (BodyPart part : BodyPart.values()) {
            int contact = job.timeline.isReversed() || !job.leaving ? job.timeline.end(part) : job.timeline.start(part);
            boolean crossed = Math.min(before, job.age) < contact && Math.max(before, job.age) >= contact;
            if (crossed && job.method != Mark.Assembly.NANO) {
                playContact(player, job, part);
            }
        }
        updateSlots(player, job);
        if (job.method == Mark.Assembly.GANTRY && player.tickCount % 14 == 0) {
            play(player, ModSounds.SERVO.get(), 0.45F, 0.9F + player.getRandom().nextFloat() * 0.4F);
        }
        if (job.isDone()) {
            complete(player, job);
            play(player, job.leaving ? SoundEvents.IRON_DOOR_OPEN : ModSounds.SUIT_ONLINE.get(), 0.7F, 1.2F);
        }
    }

    /** Chi precipita riceve i pezzi molto più in fretta: devono essere al loro posto prima dell'impatto. */
    private static void hurryIfFalling(ServerPlayer player, Job job) {
        double impact = Velocity.ticksToImpact(player);
        float left = job.timeline.duration() - job.age;
        float wanted = impact > 200.0 ? Math.max(1.0F, job.speed - 0.5F) : Mth.clamp((float) (left / Math.max(2.0, impact - 6.0)), 1.0F, 9.0F);
        if (Math.abs(wanted - job.speed) > 0.3F || wanted == 1.0F && job.speed != 1.0F) {
            setSpeed(player, wanted);
        }
    }

    private static void updateSlots(ServerPlayer player, Job job) {
        if (job.unmountsPiecewise()) {
            for (EquipmentSlot slot : com.legacyheroes.hero.Hero.SUIT_SLOTS) {
                boolean stillOn = Arrays.stream(BodyPart.values()).anyMatch(part -> part.slot == slot && job.isMounted(part));
                if (!stillOn && player.getItemBySlot(slot).getItem() instanceof MarkArmorItem item && item.getMark() == job.mark) {
                    job.pieces.put(slot, player.getItemBySlot(slot).copy());
                    player.setItemSlot(slot, ItemStack.EMPTY);
                }
            }
        } else if (!job.leaving) {
            for (BodyPart part : BodyPart.values()) {
                if (job.isMounted(part) && job.pieces.containsKey(part.slot)) {
                    wear(player, job, part.slot);
                }
            }
        }
    }

    /** Completa subito: uscita dal gioco, morte, o una nuova armatura in arrivo. */
    public static void finishNow(ServerPlayer player) {
        Job job = JOBS.get(player.getUUID());
        if (job == null) {
            return;
        }
        job.age = job.timeline.isReversed() ? -1.0F : job.timeline.duration();
        updateSlots(player, job);
        complete(player, job);
    }

    private static void complete(ServerPlayer player, Job job) {
        JOBS.remove(player.getUUID());
        ModNetwork.sendToTracking(player, new AssemblySyncPacket(player.getId(), job.age, 0.0F, true));
        Hangar.Bay bay = Hangar.of(player);
        if (!job.leaving) {
            bay.markBuilt(job.mark.number());
        } else if (job.unmountsPiecewise()) {
            if (!job.pieces.isEmpty()) {
                bay.store(job.mark, job.pieces, player.level().getGameTime());
            }
            GantryControl.onSuitRemoved(player, job.platform, job.mark);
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

    private static void playContact(ServerPlayer player, Job job, BodyPart part) {
        SoundEvent sound = switch (job.method) {
            case GANTRY -> SoundEvents.SMITHING_TABLE_USE;
            case SUITCASE, MANUAL, AUTOPILOT -> SoundEvents.IRON_TRAPDOOR_CLOSE;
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
