package com.legacyheroes.network;

import com.legacyheroes.client.render.BifrostRenderer;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Il raggio del Bifrost che scende in un punto, con il cerchio di rune che lascia a terra. */
public record BifrostBeamPacket(Vec3 position, int duration) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeDouble(position.x);
        buffer.writeDouble(position.y);
        buffer.writeDouble(position.z);
        buffer.writeVarInt(duration);
    }

    public static BifrostBeamPacket read(FriendlyByteBuf buffer) {
        return new BifrostBeamPacket(new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()), buffer.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> BifrostRenderer.add(position, duration));
    }
}
