package com.legacyheroes.network;

import com.legacyheroes.client.anim.HeroMotion;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Un unibeam che dura: ogni client lo disegna seguendo lo sguardo di chi lo spara, senza altri pacchetti. */
public record ChestBeamPacket(int entityId, int duration, float power) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeVarInt(duration);
        buffer.writeFloat(power);
    }

    public static ChestBeamPacket read(FriendlyByteBuf buffer) {
        return new ChestBeamPacket(buffer.readVarInt(), buffer.readVarInt(), buffer.readFloat());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> HeroMotion.beam(this));
    }
}
