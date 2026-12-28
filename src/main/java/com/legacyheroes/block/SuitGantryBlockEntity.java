package com.legacyheroes.block;

import com.legacyheroes.mark.Mark;
import com.legacyheroes.registry.ModBlockEntities;
import com.legacyheroes.suit.GantryControl;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Le armature che la piattaforma tiene pronte, per ogni giocatore, e quale indossare in automatico. */
public class SuitGantryBlockEntity extends BlockEntity {
    public static final int MAX_SUITS = 3;

    public enum AutoMode { OFF, FIRST, LAST }

    /** @param suits dalla prima messa giù (indice 0) all'ultima */
    public static final class Dock {
        private final List<Integer> suits = new ArrayList<>();
        private AutoMode mode = AutoMode.LAST;

        public List<Integer> suits() {
            return List.copyOf(suits);
        }

        public AutoMode mode() {
            return mode;
        }

        private Dock copy() {
            Dock copy = new Dock();
            copy.suits.addAll(suits);
            copy.mode = mode;
            return copy;
        }
    }

    private final Map<UUID, Dock> docks = new HashMap<>();
    /** Solo sul client: dove si trovano le mani dei bracci, per farle muovere con continuità. */
    public Object animation;

    public SuitGantryBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUIT_GANTRY.get(), pos, state);
    }

    public Dock dock(UUID player) {
        return docks.computeIfAbsent(player, id -> new Dock());
    }

    /** Tutti i moduli della stessa piattaforma hanno gli stessi tre posti. */
    private void publish(UUID player) {
        Dock dock = dock(player);
        List<BlockPos> units = level == null ? List.of(getBlockPos()) : GantryControl.units(level, getBlockPos());
        for (BlockPos unit : units) {
            if (level != null && level.getBlockEntity(unit) instanceof SuitGantryBlockEntity other) {
                if (other != this) {
                    other.docks.put(player, dock.copy());
                }
                other.setChanged();
            }
        }
    }

    /** Quando due file si uniscono i posti si mettono in comune; le armature in più restano nella sala. */
    public static void share(Level level, List<BlockPos> units) {
        Map<UUID, Dock> common = new HashMap<>();
        for (BlockPos unit : units) {
            if (level.getBlockEntity(unit) instanceof SuitGantryBlockEntity gantry) {
                gantry.docks.forEach((player, dock) -> {
                    Dock merged = common.computeIfAbsent(player, id -> dock.copy());
                    dock.suits.stream().filter(suit -> !merged.suits.contains(suit) && merged.suits.size() < MAX_SUITS).forEach(merged.suits::add);
                });
            }
        }
        for (BlockPos unit : units) {
            if (level.getBlockEntity(unit) instanceof SuitGantryBlockEntity gantry) {
                common.forEach((player, dock) -> gantry.docks.put(player, dock.copy()));
                gantry.setChanged();
            }
        }
    }

    public boolean add(UUID player, Mark mark) {
        Dock dock = dock(player);
        dock.suits.remove((Integer) mark.number());
        if (dock.suits.size() >= MAX_SUITS) {
            return false;
        }
        dock.suits.add(mark.number());
        publish(player);
        return true;
    }

    public void remove(UUID player, int mark) {
        dock(player).suits.remove((Integer) mark);
        publish(player);
    }

    /** Sposta un'armatura nella pila: +1 verso l'alto, -1 verso il basso. */
    public void move(UUID player, int mark, int step) {
        List<Integer> suits = dock(player).suits;
        int from = suits.indexOf(mark);
        int to = from + step;
        if (from >= 0 && to >= 0 && to < suits.size()) {
            Collections.swap(suits, from, to);
            publish(player);
        }
    }

    public void setMode(UUID player, AutoMode mode) {
        dock(player).mode = mode;
        publish(player);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ListTag list = new ListTag();
        docks.forEach((player, dock) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Player", player);
            entry.putIntArray("Suits", dock.suits);
            entry.putString("Mode", dock.mode.name());
            list.add(entry);
        });
        tag.put("Docks", list);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        docks.clear();
        for (Tag element : tag.getList("Docks", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            Dock dock = dock(entry.getUUID("Player"));
            for (int mark : entry.getIntArray("Suits")) {
                dock.suits.add(mark);
            }
            dock.mode = AutoMode.valueOf(entry.getString("Mode"));
        }
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(getBlockPos()).inflate(3.5);
    }
}
