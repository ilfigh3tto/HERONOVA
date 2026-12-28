package com.legacyheroes.network;

import com.legacyheroes.client.anim.AssemblyAnimations;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * I bracci si fermano, ripartono o cambiano velocità mentre si cammina sulla passerella.
 *
 * @param finished il lavoro è concluso: i pezzi in viaggio non vanno più disegnati
 */
public record AssemblySyncPacket(int entityId, float age, float speed, boolean finished) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeFloat(age);
        buffer.writeFloat(speed);
        buffer.writeBoolean(finished);
    }

    public static AssemblySyncPacket read(FriendlyByteBuf buffer) {
        return new AssemblySyncPacket(buffer.readVarInt(), buffer.readFloat(), buffer.readFloat(), buffer.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> AssemblyAnimations.sync(this));
    }
}
