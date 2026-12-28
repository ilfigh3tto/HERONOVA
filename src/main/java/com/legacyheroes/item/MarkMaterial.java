package com.legacyheroes.item;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.registry.ModItems;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;

/** Protezione di una Mark: valori base della netherite corretti dal campo "defense". */
public record MarkMaterial(Mark mark) implements ArmorMaterial {
    @Override
    public int getDurabilityForType(ArmorItem.Type type) {
        return 0;
    }

    @Override
    public int getDefenseForType(ArmorItem.Type type) {
        int bonus = mark.defense();
        return Math.max(1, switch (type) {
            case HELMET -> 4 + bonus / 2;
            case CHESTPLATE -> 9 + bonus;
            case LEGGINGS -> 7 + bonus;
            case BOOTS -> 4 + bonus / 2;
        });
    }

    @Override
    public int getEnchantmentValue() {
        return 15;
    }

    @Override
    public SoundEvent getEquipSound() {
        return SoundEvents.ARMOR_EQUIP_NETHERITE;
    }

    @Override
    public Ingredient getRepairIngredient() {
        return Ingredient.of(ModItems.GOLD_TITANIUM_INGOT.get());
    }

    @Override
    public String getName() {
        return LegacyHeroes.MOD_ID + ":" + mark.modelId();
    }

    @Override
    public float getToughness() {
        return Math.max(1.0F, 3.5F + mark.defense() * 0.5F);
    }

    @Override
    public float getKnockbackResistance() {
        return mark.has(Mark.Trait.HEAVY) ? 0.25F : 0.1F;
    }
}
