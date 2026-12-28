package com.legacyheroes.hero;

import com.legacyheroes.item.HeroSuitItem;
import com.legacyheroes.item.SuitData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.item.ItemStack;

/**
 * Volo comune a tutti gli eroi: doppio salto per alzarsi, corsa per lo scatto.
 * Lo stato "in volo" è salvato nella corazza, così lo vedono anche gli altri giocatori.
 */
public final class HeroFlight {
    private static final String GRANTED_KEY = "legacyheroes_flight_granted";

    private HeroFlight() {
    }

    public static void serverTick(ServerPlayer player, Hero hero) {
        boolean allowed = hero != null && hero.canFly(player);
        boolean freeFlight = player.isCreative() || player.isSpectator();
        boolean granted = player.getPersistentData().getBoolean(GRANTED_KEY);
        Abilities abilities = player.getAbilities();

        if (allowed && !abilities.mayfly) {
            abilities.mayfly = true;
            player.getPersistentData().putBoolean(GRANTED_KEY, true);
            player.onUpdateAbilities();
        } else if (!allowed && granted) {
            player.getPersistentData().remove(GRANTED_KEY);
            if (!freeFlight) {
                abilities.mayfly = false;
                abilities.flying = false;
                player.onUpdateAbilities();
            }
        }

        ItemStack chestplate = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chestplate.getItem() instanceof HeroSuitItem) {
            SuitData.setFlying(chestplate, allowed && abilities.flying && !player.isSpectator());
        }
    }

    public static boolean isFlying(LivingEntity entity) {
        ItemStack chestplate = entity.getItemBySlot(EquipmentSlot.CHEST);
        return chestplate.getItem() instanceof HeroSuitItem && SuitData.isFlying(chestplate);
    }

    public static boolean isBoosting(LivingEntity entity) {
        return entity.isSprinting() && !entity.onGround() && isFlying(entity);
    }
}
