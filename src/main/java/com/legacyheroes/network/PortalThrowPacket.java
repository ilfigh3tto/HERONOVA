package com.legacyheroes.network;

import com.legacyheroes.hero.Heroes;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** Doctor Strange scaglia il portale contro l'entità evidenziata sul suo schermo. */
public record PortalThrowPacket(int targetId) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(targetId);
    }

    public static PortalThrowPacket read(FriendlyByteBuf buffer) {
        return new PortalThrowPacket(buffer.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        ServerPlayer player = context.get().getSender();
        if (player != null) {
            Heroes.DOCTOR_STRANGE.throwPortal(player, targetId);
        }
    }
}
