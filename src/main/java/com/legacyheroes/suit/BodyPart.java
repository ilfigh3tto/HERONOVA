package com.legacyheroes.suit;

import net.minecraft.world.entity.EquipmentSlot;

/** Le otto sezioni in cui si divide un'armatura mentre viene montata. */
public enum BodyPart {
    LEFT_BOOT(EquipmentSlot.FEET), RIGHT_BOOT(EquipmentSlot.FEET),
    LEFT_LEG(EquipmentSlot.LEGS), RIGHT_LEG(EquipmentSlot.LEGS),
    TORSO(EquipmentSlot.CHEST), LEFT_ARM(EquipmentSlot.CHEST), RIGHT_ARM(EquipmentSlot.CHEST),
    HELMET(EquipmentSlot.HEAD);

    public final EquipmentSlot slot;

    BodyPart(EquipmentSlot slot) {
        this.slot = slot;
    }

    /** -1 a destra del corpo, +1 a sinistra, 0 al centro. */
    public int side() {
        return switch (this) {
            case RIGHT_BOOT, RIGHT_LEG, RIGHT_ARM -> -1;
            case LEFT_BOOT, LEFT_LEG, LEFT_ARM -> 1;
            default -> 0;
        };
    }
}
