package com.legacyheroes.network;

import com.legacyheroes.client.WebLines;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.registry.ModSounds;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Il filo con cui Spider-Man dondola: il suo client decide il movimento, gli altri vedono il filo. */
public record WebLinePacket(int entityId, Optional<Vec3> anchor) {
    private static final double MAX_LENGTH = 80.0;

    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeOptional(anchor, BeamPacket::writeVector);
    }

    public static WebLinePacket read(FriendlyByteBuf buffer) {
        return new WebLinePacket(buffer.readVarInt(), buffer.readOptional(BeamPacket::readVector));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> WebLines.set(entityId, anchor.orElse(null)));
        } else if (Heroes.SPIDER_MAN.isWornBy(sender) && anchor.map(point -> point.distanceTo(sender.position()) < MAX_LENGTH).orElse(true)) {
            sender.resetFallDistance();
            anchor.ifPresent(point -> sender.level().playSound(null, sender.blockPosition(), ModSounds.WEB.get(), SoundSource.PLAYERS, 0.8F, 1.0F));
            ModNetwork.sendToTracking(sender, new WebLinePacket(sender.getId(), anchor));
        }
    }
}
