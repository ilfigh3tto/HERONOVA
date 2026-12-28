package com.legacyheroes.suit;

import com.legacyheroes.block.SuitGantryBlock;
import com.legacyheroes.block.SuitGantryBlockEntity;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.network.GantryActionPacket;
import com.legacyheroes.network.GantryPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.registry.ModBlocks;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Le piattaforme lavorano da sole: basta passarci sopra. Più piattaforme affiancate formano una passerella
 * e i bracci continuano mentre si cammina; se si scende si fermano, e riprendono al ritorno.
 */
public final class GantryControl {
    private static final int UNIT_SIZE = 3;
    private static final int MAX_UNITS = 16;
    /** Chi è già stato servito e deve prima scendere, altrimenti verrebbe svestito appena vestito. */
    private static final Set<UUID> SERVED = new HashSet<>();

    private GantryControl() {
    }

    /** Il centro della piattaforma sotto i piedi, oppure null. */
    public static BlockPos under(Entity entity) {
        for (BlockPos pos : new BlockPos[]{entity.blockPosition(), entity.blockPosition().below()}) {
            BlockState state = entity.level().getBlockState(pos);
            if (state.is(ModBlocks.SUIT_GANTRY.get())) {
                return SuitGantryBlock.centerOf(pos, state);
            }
        }
        return null;
    }

    /** Tutte le piattaforme collegate, a partire da quella indicata. */
    public static List<BlockPos> units(Level level, BlockPos center) {
        List<BlockPos> units = new ArrayList<>(List.of(center));
        for (int i = 0; i < units.size() && units.size() < MAX_UNITS; i++) {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = units.get(i).relative(direction, UNIT_SIZE);
                BlockState state = level.isLoaded(next) ? level.getBlockState(next) : Blocks.AIR.defaultBlockState();
                boolean isCenter = state.is(ModBlocks.SUIT_GANTRY.get()) && state.getValue(SuitGantryBlock.PART) == SuitGantryBlock.CENTER;
                if (isCenter && !units.contains(next)) {
                    units.add(next);
                }
            }
        }
        return units;
    }

    /** Su una passerella lunga più bracci lavorano insieme, e finiscono prima. */
    private static float speed(int units) {
        return Math.min(2.6F, 1.0F + 0.55F * (units - 1));
    }

    public static void tick(ServerPlayer player) {
        BlockPos center = under(player);
        if (SuitAssembly.isOnGantry(player)) {
            SERVED.add(player.getUUID());
            boolean wasMoving = center != null;
            SuitAssembly.setSpeed(player, center == null ? 0.0F : speed(units(player.level(), center).size()));
            if (!wasMoving && player.tickCount % 40 == 0) {
                player.displayClientMessage(Component.translatable("message.legacyheroes.gantry_paused"), true);
            }
            return;
        }
        if (center == null) {
            SERVED.remove(player.getUUID());
        } else if (!SERVED.contains(player.getUUID()) && !SuitAssembly.isRunning(player) && !player.isSpectator()
                && isStandingOn(player, center) && workAutomatically(player, center)) {
            SERVED.add(player.getUUID());
        }
    }

    /** Vale anche per chi sfiora la pedana in volo: basta avere i piedi alla sua altezza. */
    private static boolean isStandingOn(ServerPlayer player, BlockPos center) {
        return player.onGround() || player.getY() - SuitGantryBlock.standingPoint(center).y < 0.3;
    }

    private static boolean workAutomatically(ServerPlayer player, BlockPos center) {
        for (BlockPos unit : units(player.level(), center)) {
            if (!(player.level().getBlockEntity(unit) instanceof SuitGantryBlockEntity gantry)) {
                continue;
            }
            SuitGantryBlockEntity.Dock dock = gantry.dock(player.getUUID());
            if (dock.mode() == SuitGantryBlockEntity.AutoMode.OFF) {
                continue;
            }
            Mark worn = SuitPieces.wornMark(player);
            if (worn != null) {
                return SuitCommands.removeOnGantry(player, worn, unit);
            }
            List<Integer> suits = new ArrayList<>(dock.suits());
            if (dock.mode() == SuitGantryBlockEntity.AutoMode.LAST) {
                Collections.reverse(suits);
            }
            for (int number : suits) {
                if (Hangar.of(player).hasSuit(number) && Heroes.wornBy(player) == null) {
                    return SuitCommands.wearOnGantry(player, Marks.get(number), unit);
                }
            }
        }
        return false;
    }

    /** L'armatura appena tolta resta sulla piattaforma, se c'è posto; altrimenti va nella sala. */
    static void onSuitRemoved(ServerPlayer player, BlockPos platform, Mark mark) {
        if (platform != null && player.level().getBlockEntity(platform) instanceof SuitGantryBlockEntity gantry) {
            gantry.add(player.getUUID(), mark);
        }
    }

    public static void forget(ServerPlayer player) {
        SERVED.remove(player.getUUID());
    }

    // ------------------------------------------------------------ Schermata

    public static void openScreen(ServerPlayer player, BlockPos center) {
        if (player.level().getBlockEntity(center) instanceof SuitGantryBlockEntity gantry) {
            SuitGantryBlockEntity.Dock dock = gantry.dock(player.getUUID());
            Hangar.Bay bay = Hangar.of(player);
            Map<Integer, Integer> stored = new HashMap<>();
            for (int number : bay.storedNumbers()) {
                if (SuitCommands.canUseGantry(Marks.get(number))) {
                    stored.put(number, bay.energyOf(number, player.level().getGameTime()));
                }
            }
            ModNetwork.sendTo(player, new GantryPacket(center, dock.suits(), dock.mode(), stored));
        }
    }

    public static void onAction(ServerPlayer player, GantryActionPacket packet) {
        boolean near = packet.pos().getCenter().distanceTo(player.position()) <= 8.0;
        if (!near || !(player.level().getBlockEntity(packet.pos()) instanceof SuitGantryBlockEntity gantry)) {
            return;
        }
        UUID id = player.getUUID();
        Mark mark = Marks.get(packet.value());
        switch (packet.action()) {
            case MODE -> gantry.setMode(id, SuitGantryBlockEntity.AutoMode.values()[Math.floorMod(packet.value(), 3)]);
            case ADD -> {
                if (mark != null && Hangar.of(player).hasSuit(mark.number()) && SuitCommands.canUseGantry(mark)
                        && !gantry.add(id, mark)) {
                    player.displayClientMessage(Component.translatable("message.legacyheroes.gantry_full"), true);
                }
            }
            case REMOVE -> gantry.remove(id, packet.value());
            case UP -> gantry.move(id, packet.value(), 1);
            case DOWN -> gantry.move(id, packet.value(), -1);
            case WEAR -> {
                if (mark != null) {
                    SuitCommands.wearOnGantry(player, mark, packet.pos());
                }
                return;
            }
        }
        openScreen(player, packet.pos());
    }
}
