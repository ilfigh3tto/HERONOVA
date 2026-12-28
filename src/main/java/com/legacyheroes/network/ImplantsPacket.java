package com.legacyheroes.network;

import com.legacyheroes.client.ClientState;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Dice al client se mostrare l'icona di richiamo anche senza armatura addosso. */
public record ImplantsPacket(boolean installed) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeBoolean(installed);
    }

    public static ImplantsPacket read(FriendlyByteBuf buffer) {
        return new ImplantsPacket(buffer.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientState.setImplants(installed));
    }
}
