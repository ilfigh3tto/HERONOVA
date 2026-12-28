package com.legacyheroes.network;

import com.legacyheroes.LegacyHeroes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModNetwork {
    private static final String PROTOCOL = "2";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            LegacyHeroes.id("main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private ModNetwork() {
    }

    public static void register() {
        CHANNEL.messageBuilder(AbilityPacket.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(AbilityPacket::write).decoder(AbilityPacket::read)
                .consumerMainThread(AbilityPacket::handle).add();
        CHANNEL.messageBuilder(ArmoryActionPacket.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ArmoryActionPacket::write).decoder(ArmoryActionPacket::read)
                .consumerMainThread(ArmoryActionPacket::handle).add();
        CHANNEL.messageBuilder(BeamPacket.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BeamPacket::write).decoder(BeamPacket::read)
                .consumerMainThread(BeamPacket::handle).add();
        CHANNEL.messageBuilder(CooldownPacket.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CooldownPacket::write).decoder(CooldownPacket::read)
                .consumerMainThread(CooldownPacket::handle).add();
        CHANNEL.messageBuilder(ArmoryPacket.class, 4, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ArmoryPacket::write).decoder(ArmoryPacket::read)
                .consumerMainThread(ArmoryPacket::handle).add();
        CHANNEL.messageBuilder(ImplantsPacket.class, 5, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ImplantsPacket::write).decoder(ImplantsPacket::read)
                .consumerMainThread(ImplantsPacket::handle).add();
    }

    public static void sendTo(ServerPlayer player, Object packet) {
        if (!(player instanceof FakePlayer)) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }
}
