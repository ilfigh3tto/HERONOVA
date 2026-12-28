package com.legacyheroes.network;

import com.legacyheroes.hero.BifrostTravel;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** Richiesta di viaggio dalla schermata. Il server ricontrolla tutto: eroe, arma, ricarica e destinazione. */
public record BifrostTravelPacket(ResourceLocation dimension, double x, double y, double z, boolean surface) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(dimension);
        buffer.writeDouble(x);
        buffer.writeDouble(y);
        buffer.writeDouble(z);
        buffer.writeBoolean(surface);
    }

    public static BifrostTravelPacket read(FriendlyByteBuf buffer) {
        return new BifrostTravelPacket(buffer.readResourceLocation(), buffer.readDouble(), buffer.readDouble(),
                buffer.readDouble(), buffer.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        ServerPlayer player = context.get().getSender();
        if (player != null) {
            BifrostTravel.request(player, dimension, x, y, z, surface);
        }
    }
}
