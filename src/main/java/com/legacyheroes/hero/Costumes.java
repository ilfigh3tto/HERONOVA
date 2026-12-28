package com.legacyheroes.hero;

import com.legacyheroes.item.HeroSuitItem;
import com.legacyheroes.network.HeroAnimationPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.suit.Hangar;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** I costumi di stoffa: con B si indossano dallo zaino e ci ritornano. */
public final class Costumes {
    private Costumes() {
    }

    private static Map<EquipmentSlot, Integer> find(Player player, Hero hero) {
        Map<EquipmentSlot, Integer> found = new EnumMap<>(EquipmentSlot.class);
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            if (player.getInventory().items.get(i).getItem() instanceof HeroSuitItem piece && piece.getHero() == hero) {
                found.putIfAbsent(piece.getEquipmentSlot(), i);
            }
        }
        return found;
    }

    /** Il primo eroe di cui il giocatore porta con sé il costume completo, oppure null. */
    public static Hero carried(Player player) {
        return Heroes.ALL.stream().filter(hero -> hero != Heroes.IRON_MAN && find(player, hero).size() == Hero.SUIT_SLOTS.size())
                .findFirst().orElse(null);
    }

    static boolean wearFromInventory(ServerPlayer player, Hero hero) {
        Map<EquipmentSlot, Integer> found = find(player, hero);
        if (found.size() < Hero.SUIT_SLOTS.size()) {
            return false;
        }
        found.forEach((slot, index) -> {
            ItemStack previous = player.getItemBySlot(slot).copy();
            player.setItemSlot(slot, player.getInventory().items.get(index).copy());
            player.getInventory().items.set(index, previous);
        });
        Hangar.of(player).rememberHero(hero);
        animate(player, "dress");
        return true;
    }

    static boolean stow(ServerPlayer player, Hero hero) {
        for (EquipmentSlot slot : Hero.SUIT_SLOTS) {
            ItemStack stack = player.getItemBySlot(slot).copy();
            if (stack.getItem() instanceof HeroSuitItem piece && piece.getHero() == hero) {
                player.setItemSlot(slot, ItemStack.EMPTY);
                if (!player.getInventory().add(stack)) {
                    player.drop(stack, false);
                }
            }
        }
        animate(player, "undress");
        return true;
    }

    public static void animate(ServerPlayer player, String animation) {
        ModNetwork.sendToTracking(player, new HeroAnimationPacket(player.getId(), animation));
    }
}
