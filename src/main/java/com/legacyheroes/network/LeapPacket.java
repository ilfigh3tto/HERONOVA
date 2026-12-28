package com.legacyheroes.network;

import com.legacyheroes.hero.Heroes;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.network.NetworkEvent;

/** Hulk ha spiccato il salto: gli altri devono vedere e sentire il terreno che cede. */
public record LeapPacket(float charge) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeFloat(charge);
    }

    public static LeapPacket read(FriendlyByteBuf buffer) {
        return new LeapPacket(buffer.readFloat());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        ServerPlayer player = context.get().getSender();
        if (player != null && Heroes.HULK.isWornBy(player)) {
            Heroes.HULK.onLeap(player, Mth.clamp(charge, 0.0F, 1.0F));
        }
    }
}
