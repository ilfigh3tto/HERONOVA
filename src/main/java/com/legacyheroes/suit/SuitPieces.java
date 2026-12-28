package com.legacyheroes.suit;

import com.legacyheroes.hero.Hero;
import com.legacyheroes.item.MarkArmorItem;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.registry.ModItems;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

/** Operazioni sui quattro pezzi di un'armatura. */
public final class SuitPieces {
    private SuitPieces() {
    }

    /** Un'armatura nuova con il reattore carico. */
    public static Map<EquipmentSlot, ItemStack> createNew(Mark mark) {
        Map<EquipmentSlot, ItemStack> pieces = new EnumMap<>(EquipmentSlot.class);
        for (ArmorItem.Type type : ArmorItem.Type.values()) {
            pieces.put(type.getSlot(), new ItemStack(ModItems.markPiece(mark, type)));
        }
        SuitData.setEnergy(pieces.get(EquipmentSlot.CHEST), mark.capacity());
        return pieces;
    }

    /** La Mark a cui appartiene almeno un pezzo indossato, oppure null. */
    public static Mark wornMark(LivingEntity entity) {
        // La corazza ha la precedenza: è lei a portare il reattore
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (entity.getItemBySlot(slot).getItem() instanceof MarkArmorItem item) {
                return item.getMark();
            }
        }
        return null;
    }

    /** La Mark indossata al completo, oppure null. */
    public static Mark completeMark(LivingEntity entity) {
        Mark found = null;
        for (EquipmentSlot slot : Hero.SUIT_SLOTS) {
            if (!(entity.getItemBySlot(slot).getItem() instanceof MarkArmorItem item)
                    || found != null && found != item.getMark()) {
                return null;
            }
            found = item.getMark();
        }
        return found;
    }

    /** Toglie dal giocatore i pezzi di quella Mark, indossati o sparsi nell'inventario. */
    public static Map<EquipmentSlot, ItemStack> collect(net.minecraft.world.entity.player.Player player, Mark mark) {
        Map<EquipmentSlot, ItemStack> pieces = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : Hero.SUIT_SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.getItem() instanceof MarkArmorItem item && item.getMark() == mark) {
                pieces.put(slot, stack.copy());
                player.setItemSlot(slot, ItemStack.EMPTY);
            }
        }
        collectLoose(player.getInventory(), mark, pieces);
        return pieces;
    }

    private static void collectLoose(Inventory inventory, Mark mark, Map<EquipmentSlot, ItemStack> pieces) {
        for (int i = 0; i < inventory.items.size(); i++) {
            ItemStack stack = inventory.items.get(i);
            if (stack.getItem() instanceof MarkArmorItem item && item.getMark() == mark
                    && !pieces.containsKey(item.getEquipmentSlot())) {
                pieces.put(item.getEquipmentSlot(), stack.copy());
                inventory.items.set(i, ItemStack.EMPTY);
            }
        }
    }

    /** True se nell'inventario ci sono tutti e quattro i pezzi sciolti di quella Mark. */
    public static boolean hasLooseSet(Inventory inventory, Mark mark) {
        long found = inventory.items.stream()
                .filter(stack -> stack.getItem() instanceof MarkArmorItem item && item.getMark() == mark)
                .map(stack -> ((MarkArmorItem) stack.getItem()).getEquipmentSlot())
                .distinct().count();
        return found == Hero.SUIT_SLOTS.size();
    }

    public static ListTag save(Map<EquipmentSlot, ItemStack> pieces) {
        ListTag list = new ListTag();
        pieces.values().forEach(stack -> list.add(stack.save(new CompoundTag())));
        return list;
    }

    public static Map<EquipmentSlot, ItemStack> load(ListTag list) {
        Map<EquipmentSlot, ItemStack> pieces = new EnumMap<>(EquipmentSlot.class);
        for (Tag tag : list) {
            ItemStack stack = ItemStack.of((CompoundTag) tag);
            if (stack.getItem() instanceof MarkArmorItem item) {
                pieces.put(item.getEquipmentSlot(), stack);
            }
        }
        return pieces;
    }
}
