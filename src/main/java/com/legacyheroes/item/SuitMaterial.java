package com.legacyheroes.item;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.registry.ModItems;
import java.util.function.Supplier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;

/** Materiali dei costumi; quelli di Iron Man stanno in MarkMaterial. */
public enum SuitMaterial implements ArmorMaterial {
    ASGARDIAN("asgardian", 4, 9, 7, 4, 4.0F, 0.15F, () -> Ingredient.of(ModItems.URU_INGOT.get())),
    /** Tessuto Stark: leggero ma resistente. */
    WEB_WEAVE("web_weave", 3, 7, 5, 3, 1.0F, 0.0F, () -> Ingredient.of(ModItems.WEB_SHOOTER.get())),
    MYSTIC("mystic", 3, 7, 5, 3, 2.0F, 0.05F, () -> Ingredient.of(ModItems.SLING_RING.get())),
    GAMMA("gamma", 5, 10, 8, 5, 6.0F, 0.25F, () -> Ingredient.EMPTY);

    private final String name;
    private final int helmet;
    private final int chestplate;
    private final int leggings;
    private final int boots;
    private final float toughness;
    private final float knockbackResistance;
    private final Supplier<Ingredient> repairIngredient;

    SuitMaterial(String name, int helmet, int chestplate, int leggings, int boots,
                 float toughness, float knockbackResistance, Supplier<Ingredient> repairIngredient) {
        this.name = name;
        this.helmet = helmet;
        this.chestplate = chestplate;
        this.leggings = leggings;
        this.boots = boots;
        this.toughness = toughness;
        this.knockbackResistance = knockbackResistance;
        this.repairIngredient = repairIngredient;
    }

    /** Zero = indistruttibile: il limite di Iron Man è l'energia, non l'usura. */
    @Override
    public int getDurabilityForType(ArmorItem.Type type) {
        return 0;
    }

    @Override
    public int getDefenseForType(ArmorItem.Type type) {
        return switch (type) {
            case HELMET -> helmet;
            case CHESTPLATE -> chestplate;
            case LEGGINGS -> leggings;
            case BOOTS -> boots;
        };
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
        return repairIngredient.get();
    }

    @Override
    public String getName() {
        return LegacyHeroes.MOD_ID + ":" + name;
    }

    @Override
    public float getToughness() {
        return toughness;
    }

    @Override
    public float getKnockbackResistance() {
        return knockbackResistance;
    }
}
