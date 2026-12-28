package com.legacyheroes.network;

import com.legacyheroes.client.ClientState;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

public record CooldownPacket(String ability, int ticks) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeUtf(ability);
        buffer.writeVarInt(ticks);
    }

    public static CooldownPacket read(FriendlyByteBuf buffer) {
        return new CooldownPacket(buffer.readUtf(), buffer.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientState.startCooldown(ability, ticks));
    }
}
