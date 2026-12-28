package com.legacyheroes.suit;

import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Mark;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/** La sala delle armature: ogni giocatore ha il proprio settore, salvato con il mondo. */
public class Hangar extends SavedData {
    private static final String FILE_NAME = "legacyheroes_hangar";
    /** Le armature riposte si ricaricano da sole. */
    private static final int DOCK_CHARGE_PER_TICK = 100;
    private static final int EQUIPMENT_PIECES = 4;

    private final Map<UUID, Bay> bays = new HashMap<>();

    public static Bay of(ServerPlayer player) {
        return get(player.server).bay(player.getUUID());
    }

    public static Hangar get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Hangar::load, Hangar::new, FILE_NAME);
    }

    public Bay bay(UUID player) {
        return bays.computeIfAbsent(player, id -> new Bay());
    }

    public static Hangar load(CompoundTag tag) {
        Hangar hangar = new Hangar();
        for (Tag element : tag.getList("Bays", Tag.TAG_COMPOUND)) {
            CompoundTag bayTag = (CompoundTag) element;
            Bay bay = hangar.new Bay();
            bay.load(bayTag);
            hangar.bays.put(bayTag.getUUID("Player"), bay);
        }
        return hangar;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        bays.forEach((player, bay) -> {
            CompoundTag bayTag = bay.save();
            bayTag.putUUID("Player", player);
            list.add(bayTag);
        });
        tag.put("Bays", list);
        return tag;
    }

    private record StoredSuit(Map<EquipmentSlot, ItemStack> pieces, long storedAt) {
    }

    public class Bay {
        private final Map<Integer, StoredSuit> suits = new TreeMap<>();
        private final Set<Integer> built = new TreeSet<>();
        private boolean implants;
        /** L'ultimo eroe indossato, se non era una Mark. */
        private String lastHero = "";
        private boolean gamma;
        /** Le teche assegnate: da lì escono le armature e lì ritornano. */
        private final Map<Integer, GlobalPos> homes = new HashMap<>();
        /** L'ultima Mark indossata: è quella che il tasto B richiama. */
        private int selected;

        public boolean hasImplants() {
            return implants;
        }

        public void installImplants() {
            implants = true;
            setDirty();
        }

        public int getSelected() {
            return selected;
        }

        public void setSelected(int number) {
            if (selected != number || !lastHero.isEmpty()) {
                selected = number;
                lastHero = "";
                setDirty();
            }
        }

        public Hero lastHero() {
            return Heroes.byId(lastHero);
        }

        public void rememberHero(Hero hero) {
            if (!lastHero.equals(hero.id())) {
                lastHero = hero.id();
                setDirty();
            }
        }

        /** Chi ha usato il siero gamma può trasformarsi in Hulk quando vuole. */
        public boolean hasGamma() {
            return gamma;
        }

        public void exposeToGamma() {
            gamma = true;
            setDirty();
        }

        public GlobalPos home(int number) {
            return homes.get(number);
        }

        public void setHome(int number, GlobalPos position) {
            homes.values().removeIf(position::equals);
            homes.put(number, position);
            setDirty();
        }

        public void removeHome(GlobalPos position) {
            if (homes.values().removeIf(position::equals)) {
                setDirty();
            }
        }

        /** Le Mark già costruite almeno una volta: sbloccano quelle successive. */
        public boolean hasBuilt(int number) {
            return number == 0 || built.contains(number);
        }

        public void markBuilt(int number) {
            if (built.add(number)) {
                setDirty();
            }
        }

        public Set<Integer> builtNumbers() {
            return Set.copyOf(built);
        }

        public boolean hasSuit(int number) {
            return suits.containsKey(number);
        }

        public boolean hasCompleteSuit(int number) {
            return hasSuit(number) && suits.get(number).pieces().size() == EQUIPMENT_PIECES;
        }

        public Set<Integer> storedNumbers() {
            return Set.copyOf(suits.keySet());
        }

        public void store(Mark mark, Map<EquipmentSlot, ItemStack> pieces, long gameTime) {
            Map<EquipmentSlot, ItemStack> copies = new EnumMap<>(EquipmentSlot.class);
            pieces.forEach((slot, stack) -> {
                ItemStack copy = stack.copy();
                SuitData.clearTransientState(copy);
                copies.put(slot, copy);
            });
            suits.put(mark.number(), new StoredSuit(copies, gameTime));
            markBuilt(mark.number());
            setSelected(mark.number());
            setDirty();
        }

        /** Toglie l'armatura dall'hangar e la restituisce, con la carica accumulata nel frattempo. */
        public Map<EquipmentSlot, ItemStack> take(int number, long gameTime) {
            StoredSuit suit = suits.remove(number);
            if (suit == null) {
                return Map.of();
            }
            setDirty();
            ItemStack chestplate = suit.pieces().get(EquipmentSlot.CHEST);
            if (chestplate != null) {
                SuitData.setEnergy(chestplate, chargedEnergy(suit, gameTime));
            }
            return suit.pieces();
        }

        public int energyOf(int number, long gameTime) {
            StoredSuit suit = suits.get(number);
            return suit == null ? 0 : chargedEnergy(suit, gameTime);
        }

        private int chargedEnergy(StoredSuit suit, long gameTime) {
            ItemStack chestplate = suit.pieces().getOrDefault(EquipmentSlot.CHEST, ItemStack.EMPTY);
            long charged = SuitData.getEnergy(chestplate)
                    + Math.max(0L, gameTime - suit.storedAt()) * DOCK_CHARGE_PER_TICK;
            return (int) Math.min(charged, SuitData.getCapacity(chestplate));
        }

        private CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("Implants", implants);
            tag.putInt("Selected", selected);
            tag.putString("LastHero", lastHero);
            tag.putBoolean("Gamma", gamma);
            ListTag homeList = new ListTag();
            homes.forEach((number, position) -> {
                CompoundTag home = new CompoundTag();
                home.putInt("Mark", number);
                home.putString("Dimension", position.dimension().location().toString());
                home.putLong("Pos", position.pos().asLong());
                homeList.add(home);
            });
            tag.put("Homes", homeList);
            tag.putIntArray("Built", built.stream().mapToInt(Integer::intValue).toArray());
            ListTag list = new ListTag();
            suits.forEach((number, suit) -> {
                CompoundTag suitTag = new CompoundTag();
                suitTag.putInt("Mark", number);
                suitTag.putLong("StoredAt", suit.storedAt());
                suitTag.put("Pieces", SuitPieces.save(suit.pieces()));
                list.add(suitTag);
            });
            tag.put("Suits", list);
            return tag;
        }

        private void load(CompoundTag tag) {
            implants = tag.getBoolean("Implants");
            selected = tag.getInt("Selected");
            lastHero = tag.getBoolean("ThorLast") ? "thor" : tag.getString("LastHero");
            gamma = tag.getBoolean("Gamma");
            for (Tag element : tag.getList("Homes", Tag.TAG_COMPOUND)) {
                CompoundTag home = (CompoundTag) element;
                ResourceLocation dimension = ResourceLocation.tryParse(home.getString("Dimension"));
                if (dimension != null) {
                    homes.put(home.getInt("Mark"), GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension),
                            BlockPos.of(home.getLong("Pos"))));
                }
            }
            for (int number : tag.getIntArray("Built")) {
                built.add(number);
            }
            for (Tag element : tag.getList("Suits", Tag.TAG_COMPOUND)) {
                CompoundTag suitTag = (CompoundTag) element;
                suits.put(suitTag.getInt("Mark"), new StoredSuit(
                        SuitPieces.load(suitTag.getList("Pieces", Tag.TAG_COMPOUND)), suitTag.getLong("StoredAt")));
            }
        }
    }
}
