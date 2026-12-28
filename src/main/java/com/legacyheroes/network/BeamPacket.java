package com.legacyheroes.network;

import com.legacyheroes.client.render.BeamRenderer;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

public record BeamPacket(BeamStyle style, Vec3 start, Vec3 end) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeEnum(style);
        writeVector(buffer, start);
        writeVector(buffer, end);
    }

    public static BeamPacket read(FriendlyByteBuf buffer) {
        return new BeamPacket(buffer.readEnum(BeamStyle.class), readVector(buffer), readVector(buffer));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> BeamRenderer.add(style, start, end));
    }

    private static void writeVector(FriendlyByteBuf buffer, Vec3 vector) {
        buffer.writeDouble(vector.x);
        buffer.writeDouble(vector.y);
        buffer.writeDouble(vector.z);
    }

    private static Vec3 readVector(FriendlyByteBuf buffer) {
        return new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }
}
