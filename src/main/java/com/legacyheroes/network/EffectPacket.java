package com.legacyheroes.network;

import com.legacyheroes.client.render.EffectRenderer;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

public record EffectPacket(EffectKind kind, int entityId, Vec3 position, Vec3 direction, float size, int duration, int color) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeEnum(kind);
        buffer.writeVarInt(entityId);
        BeamPacket.writeVector(buffer, position);
        BeamPacket.writeVector(buffer, direction);
        buffer.writeFloat(size);
        buffer.writeVarInt(duration);
        buffer.writeInt(color);
    }

    public static EffectPacket read(FriendlyByteBuf buffer) {
        return new EffectPacket(buffer.readEnum(EffectKind.class), buffer.readVarInt(), BeamPacket.readVector(buffer),
                BeamPacket.readVector(buffer), buffer.readFloat(), buffer.readVarInt(), buffer.readInt());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> EffectRenderer.add(this));
    }
}
