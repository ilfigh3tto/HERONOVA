package com.legacyheroes.network;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

/** Aspetto dei raggi disegnati dal client. */
public enum BeamStyle {
    REPULSOR(0x4AB4FF, 0.07F, 5, false),
    UNIBEAM(0x66C8FF, 0.32F, 14, false),
    MEGA_BEAM(0x7FD4FF, 0.75F, 18, false),
    LASER(0xFF2A1E, 0.05F, 8, false),
    TRACER(0xFFC04A, 0.03F, 4, false),
    LIGHTNING(0x6A86FF, 0.06F, 8, true),
    BIFROST(0xB07CFF, 1.4F, 22, false);

    private static final double VISIBLE_DISTANCE = 128.0;

    public final int color;
    public final float width;
    public final int lifetime;
    public final boolean jagged;

    BeamStyle(int color, float width, int lifetime, boolean jagged) {
        this.color = color;
        this.width = width;
        this.lifetime = lifetime;
        this.jagged = jagged;
    }

    /** Lo vede chi si trova vicino a uno dei due estremi. */
    public void send(ServerLevel level, Vec3 start, Vec3 end) {
        BeamPacket packet = new BeamPacket(this, start, end);
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                end.x, end.y, end.z, VISIBLE_DISTANCE, level.dimension())), packet);
    }
}
