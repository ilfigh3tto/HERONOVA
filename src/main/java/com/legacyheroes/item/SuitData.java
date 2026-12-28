package com.legacyheroes.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** Lettura e scrittura dei dati salvati nei pezzi del costume. */
public final class SuitData {
    private static final String ENERGY = "Energy";
    private static final String FLYING = "Flying";
    private static final String VISOR_OPEN = "VisorOpen";
    private static final String CLOAKED = "Cloaked";
    private static final String SHIELDED = "Shielded";
    private static final String FROZEN = "Frozen";
    private static final String OVERCHARGED = "Overcharged";

    private SuitData() {
    }

    private static boolean getFlag(ItemStack stack, String key) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.getBoolean(key);
    }

    private static void setFlag(ItemStack stack, String key, boolean value) {
        if (value) {
            stack.getOrCreateTag().putBoolean(key, true);
        } else if (stack.hasTag()) {
            stack.removeTagKey(key);
        }
    }

    public static int getEnergy(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0 : tag.getInt(ENERGY);
    }

    public static int getCapacity(ItemStack stack) {
        return stack.getItem() instanceof PoweredItem powered ? powered.energyCapacity() : 0;
    }

    public static float getEnergyFraction(ItemStack stack) {
        int capacity = getCapacity(stack);
        return capacity == 0 ? 0.0F : (float) getEnergy(stack) / capacity;
    }

    public static void setEnergy(ItemStack stack, int amount) {
        int clamped = Mth.clamp(amount, 0, getCapacity(stack));
        if (clamped != getEnergy(stack)) {
            stack.getOrCreateTag().putInt(ENERGY, clamped);
        }
    }

    /** Consuma tutta la quantità richiesta oppure niente. */
    public static boolean consumeEnergy(ItemStack stack, int amount) {
        int stored = getEnergy(stack);
        if (stored < amount) {
            return false;
        }
        setEnergy(stack, stored - amount);
        return true;
    }

    public static boolean isFlying(ItemStack stack) {
        return getFlag(stack, FLYING);
    }

    public static void setFlying(ItemStack stack, boolean flying) {
        setFlag(stack, FLYING, flying);
    }

    public static boolean isVisorOpen(ItemStack stack) {
        return getFlag(stack, VISOR_OPEN);
    }

    public static void setVisorOpen(ItemStack stack, boolean open) {
        setFlag(stack, VISOR_OPEN, open);
    }

    public static boolean isCloaked(ItemStack stack) {
        return getFlag(stack, CLOAKED);
    }

    public static void setCloaked(ItemStack stack, boolean cloaked) {
        setFlag(stack, CLOAKED, cloaked);
    }

    public static boolean isShielded(ItemStack stack) {
        return getFlag(stack, SHIELDED);
    }

    public static void setShielded(ItemStack stack, boolean shielded) {
        setFlag(stack, SHIELDED, shielded);
    }

    public static boolean isFrozen(ItemStack stack) {
        return getFlag(stack, FROZEN);
    }

    public static void setFrozen(ItemStack stack, boolean frozen) {
        setFlag(stack, FROZEN, frozen);
    }

    /** Thor carico della forza di Odino. */
    public static boolean isOvercharged(ItemStack stack) {
        return getFlag(stack, OVERCHARGED);
    }

    public static void setOvercharged(ItemStack stack, boolean overcharged) {
        setFlag(stack, OVERCHARGED, overcharged);
    }

    /** Trasformazione di Hulk: passo dell'animazione, crescita raggiunta (0-100) e ritorno a Banner. */
    public static int getStep(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().getInt("Step") : 0;
    }

    public static void setStep(ItemStack stack, int step) {
        stack.getOrCreateTag().putInt("Step", step);
    }

    public static int getGrowth(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().getInt("Growth") : 0;
    }

    public static void setGrowth(ItemStack stack, int growth) {
        stack.getOrCreateTag().putInt("Growth", growth);
    }

    public static boolean isShrinking(ItemStack stack) {
        return getFlag(stack, "Shrinking");
    }

    public static void setShrinking(ItemStack stack, boolean shrinking) {
        setFlag(stack, "Shrinking", shrinking);
    }

    /** Spegne gli stati temporanei quando l'armatura viene riposta. */
    public static void clearTransientState(ItemStack stack) {
        for (String key : new String[]{FLYING, VISOR_OPEN, CLOAKED, SHIELDED, FROZEN, OVERCHARGED}) {
            setFlag(stack, key, false);
        }
    }
}
