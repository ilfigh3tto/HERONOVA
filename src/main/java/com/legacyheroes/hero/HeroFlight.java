package com.legacyheroes.hero;

import com.legacyheroes.item.HeroSuitItem;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.suit.SuitParts;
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
    private static final float NORMAL_SPEED = 0.05F;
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

        // Vale solo per il volo dato dal costume: in creativa resta la velocità di sempre
        float speed = allowed && Heroes.IRON_MAN == hero ? NORMAL_SPEED * IronManHero.stability(player) : NORMAL_SPEED;
        if (Math.abs(abilities.getFlyingSpeed() - speed) > 0.001F && (allowed || granted)) {
            abilities.setFlyingSpeed(speed);
            player.onUpdateAbilities();
        }

        ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
        if (boots.getItem() instanceof HeroSuitItem) {
            SuitData.setFlying(boots, allowed && abilities.flying && !player.isSpectator());
        }
    }

    /** Vola senza entrambe le mani: più lento, sbilanciato e con le braccia che cercano l'equilibrio. */
    public static boolean isUnstable(LivingEntity entity) {
        return Heroes.wornBy(entity) == Heroes.IRON_MAN && SuitParts.arms(entity) < 2;
    }

    public static boolean isFlying(LivingEntity entity) {
        ItemStack boots = entity.getItemBySlot(EquipmentSlot.FEET);
        return boots.getItem() instanceof HeroSuitItem && SuitData.isFlying(boots);
    }

    public static boolean isBoosting(LivingEntity entity) {
        return entity.isSprinting() && !entity.onGround() && isFlying(entity);
    }
}
