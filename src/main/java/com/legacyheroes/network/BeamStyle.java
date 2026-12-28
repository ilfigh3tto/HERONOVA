package com.legacyheroes.network;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Aspetto dei raggi e dei fulmini: colore, spessore, durata in tick e forma. */
public enum BeamStyle {
    REPULSOR(0x4AB4FF, 0.07F, 6, Shape.STRAIGHT),
    CHARGED_REPULSOR(0x5CC4FF, 0.15F, 10, Shape.STRAIGHT),
    WEB(0xF2F6FA, 0.022F, 12, Shape.STRAIGHT),
    ELDRITCH(0xFF9A2E, 0.09F, 9, Shape.STRAIGHT),
    CYTTORAK(0xE01828, 0.05F, 14, Shape.ARC),
    BALTHAKK(0xC25CFF, 0.24F, 16, Shape.STRAIGHT),
    BALTHAKK_ARC(0xD79CFF, 0.05F, 13, Shape.ARC),
    FALTINE(0xFF5A1E, 0.2F, 9, Shape.STRAIGHT),
    MIRROR(0xCDEBFF, 0.06F, 8, Shape.STRAIGHT),
    UNIBEAM(0x66C8FF, 0.32F, 16, Shape.STRAIGHT),
    MEGA_BEAM(0x7FD4FF, 0.75F, 20, Shape.STRAIGHT),
    LASER(0xFF2A1E, 0.05F, 8, Shape.STRAIGHT),
    TRACER(0xFFC04A, 0.03F, 4, Shape.STRAIGHT),
    LIGHTNING(0x6A86FF, 0.05F, 9, Shape.ARC),
    /** Fulmine che scende dal cielo, con ramificazioni e lampo. */
    SKY_BOLT(0x7C9BFF, 0.11F, 11, Shape.BOLT),
    /** La forza di Odino: fulmini dorati. */
    GOLD_BOLT(0xFFB81E, 0.12F, 12, Shape.BOLT),
    GOLD_LIGHTNING(0xFFC02A, 0.06F, 10, Shape.ARC),
    /** Scariche sottili che corrono sul corpo. */
    SPARK(0x8FB0FF, 0.012F, 4, Shape.SPARK),
    GOLD_SPARK(0xFFC733, 0.014F, 4, Shape.SPARK);

    public enum Shape { STRAIGHT, ARC, BOLT, SPARK }

    private static final double VISIBLE_DISTANCE = 128.0;

    public final int color;
    public final float width;
    public final int lifetime;
    public final Shape shape;

    BeamStyle(int color, float width, int lifetime, Shape shape) {
        this.color = color;
        this.width = width;
        this.lifetime = lifetime;
        this.shape = shape;
    }

    /** Lo vede chi si trova vicino al punto d'arrivo. */
    public void send(ServerLevel level, Vec3 start, Vec3 end) {
        ModNetwork.sendNear(level, end, VISIBLE_DISTANCE, new BeamPacket(this, start, end));
    }
}
