package com.legacyheroes.network;

import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.hero.Combat;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Dal client: quali tasti d'attacco sono premuti. Dal server: la guardia di un personaggio, per mostrarne la posa. */
public record AimPacket(int entityId, Combat.Phase phase) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeEnum(phase);
    }

    public static AimPacket read(FriendlyByteBuf buffer) {
        return new AimPacket(buffer.readVarInt(), buffer.readEnum(Combat.Phase.class));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            Combat.update(sender, phase);
        } else {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> HeroMotion.aim(entityId, phase));
        }
    }
}
