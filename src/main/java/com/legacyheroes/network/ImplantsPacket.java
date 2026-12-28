package com.legacyheroes.network;

import com.legacyheroes.client.ClientState;
import com.legacyheroes.suit.Hangar;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Dice al client se mostrare l'icona di richiamo anche senza armatura addosso. */
public record ImplantsPacket(boolean installed, boolean gamma) {
    public static ImplantsPacket of(ServerPlayer player) {
        return new ImplantsPacket(Hangar.of(player).hasImplants(), Hangar.of(player).hasGamma());
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeBoolean(installed);
        buffer.writeBoolean(gamma);
    }

    public static ImplantsPacket read(FriendlyByteBuf buffer) {
        return new ImplantsPacket(buffer.readBoolean(), buffer.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientState.setCalls(installed, gamma));
    }
}
