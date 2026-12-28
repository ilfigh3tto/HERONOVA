package com.legacyheroes.network;

import com.legacyheroes.hero.BifrostTravel;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** Salva la posizione attuale fra le mete del Bifrost, oppure ne cancella una. */
public record BifrostPlacePacket(String name, boolean remove) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeUtf(name, BifrostTravel.MAX_NAME_LENGTH);
        buffer.writeBoolean(remove);
    }

    public static BifrostPlacePacket read(FriendlyByteBuf buffer) {
        return new BifrostPlacePacket(buffer.readUtf(BifrostTravel.MAX_NAME_LENGTH), buffer.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        ServerPlayer player = context.get().getSender();
        if (player != null) {
            BifrostTravel.editPlace(player, name, remove);
        }
    }
}
