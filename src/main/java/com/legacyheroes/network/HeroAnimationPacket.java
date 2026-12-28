package com.legacyheroes.network;

import com.legacyheroes.client.anim.HeroMotion;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Un personaggio ha usato un potere: i client gli fanno assumere la posa giusta. */
public record HeroAnimationPacket(int entityId, String animation) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeUtf(animation, 64);
    }

    public static HeroAnimationPacket read(FriendlyByteBuf buffer) {
        return new HeroAnimationPacket(buffer.readVarInt(), buffer.readUtf(64));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> HeroMotion.play(entityId, animation));
    }
}
