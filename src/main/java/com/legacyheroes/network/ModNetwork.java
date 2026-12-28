package com.legacyheroes.network;

import com.legacyheroes.LegacyHeroes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModNetwork {
    private static final String PROTOCOL = "7";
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
        CHANNEL.messageBuilder(ProfilePacket.class, 5, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ProfilePacket::write).decoder(ProfilePacket::read)
                .consumerMainThread(ProfilePacket::handle).add();
        CHANNEL.messageBuilder(AssemblyPacket.class, 6, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(AssemblyPacket::write).decoder(AssemblyPacket::read)
                .consumerMainThread(AssemblyPacket::handle).add();
        CHANNEL.messageBuilder(HeroAnimationPacket.class, 7, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(HeroAnimationPacket::write).decoder(HeroAnimationPacket::read)
                .consumerMainThread(HeroAnimationPacket::handle).add();
        CHANNEL.messageBuilder(BifrostScreenPacket.class, 8, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BifrostScreenPacket::write).decoder(BifrostScreenPacket::read)
                .consumerMainThread(BifrostScreenPacket::handle).add();
        CHANNEL.messageBuilder(BifrostBeamPacket.class, 9, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BifrostBeamPacket::write).decoder(BifrostBeamPacket::read)
                .consumerMainThread(BifrostBeamPacket::handle).add();
        CHANNEL.messageBuilder(BifrostTravelPacket.class, 10, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BifrostTravelPacket::write).decoder(BifrostTravelPacket::read)
                .consumerMainThread(BifrostTravelPacket::handle).add();
        CHANNEL.messageBuilder(BifrostPlacePacket.class, 11, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BifrostPlacePacket::write).decoder(BifrostPlacePacket::read)
                .consumerMainThread(BifrostPlacePacket::handle).add();
        CHANNEL.messageBuilder(AimPacket.class, 12)
                .encoder(AimPacket::write).decoder(AimPacket::read)
                .consumerMainThread(AimPacket::handle).add();
        CHANNEL.messageBuilder(AssemblySyncPacket.class, 13, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(AssemblySyncPacket::write).decoder(AssemblySyncPacket::read)
                .consumerMainThread(AssemblySyncPacket::handle).add();
        CHANNEL.messageBuilder(GantryPacket.class, 14, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(GantryPacket::write).decoder(GantryPacket::read)
                .consumerMainThread(GantryPacket::handle).add();
        CHANNEL.messageBuilder(GantryActionPacket.class, 15, NetworkDirection.PLAY_TO_SERVER)
                .encoder(GantryActionPacket::write).decoder(GantryActionPacket::read)
                .consumerMainThread(GantryActionPacket::handle).add();
        CHANNEL.messageBuilder(SuitOrdersPacket.class, 16)
                .encoder(SuitOrdersPacket::write).decoder(SuitOrdersPacket::read)
                .consumerMainThread(SuitOrdersPacket::handle).add();
        CHANNEL.messageBuilder(EffectPacket.class, 17, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(EffectPacket::write).decoder(EffectPacket::read)
                .consumerMainThread(EffectPacket::handle).add();
        CHANNEL.messageBuilder(WebLinePacket.class, 18)
                .encoder(WebLinePacket::write).decoder(WebLinePacket::read)
                .consumerMainThread(WebLinePacket::handle).add();
        CHANNEL.messageBuilder(ChestBeamPacket.class, 19, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ChestBeamPacket::write).decoder(ChestBeamPacket::read)
                .consumerMainThread(ChestBeamPacket::handle).add();
        CHANNEL.messageBuilder(LeapPacket.class, 20, NetworkDirection.PLAY_TO_SERVER)
                .encoder(LeapPacket::write).decoder(LeapPacket::read)
                .consumerMainThread(LeapPacket::handle).add();
        CHANNEL.messageBuilder(PortalViewPacket.class, 21, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PortalViewPacket::write).decoder(PortalViewPacket::read)
                .consumerMainThread(PortalViewPacket::handle).add();
        CHANNEL.messageBuilder(PortalEntitiesPacket.class, 22, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PortalEntitiesPacket::write).decoder(PortalEntitiesPacket::read)
                .consumerMainThread(PortalEntitiesPacket::handle).add();
        CHANNEL.messageBuilder(CastSpellPacket.class, 23, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CastSpellPacket::write).decoder(CastSpellPacket::read)
                .consumerMainThread(CastSpellPacket::handle).add();
        CHANNEL.messageBuilder(PortalThrowPacket.class, 24, NetworkDirection.PLAY_TO_SERVER)
                .encoder(PortalThrowPacket::write).decoder(PortalThrowPacket::read)
                .consumerMainThread(PortalThrowPacket::handle).add();
    }

    /** A chi vede il giocatore, e al giocatore stesso. */
    public static void sendToTracking(ServerPlayer player, Object packet) {
        if (!(player instanceof FakePlayer)) {
            CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), packet);
        }
    }

    public static void sendNear(ServerLevel level, Vec3 position, double distance, Object packet) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                position.x, position.y, position.z, distance, level.dimension())), packet);
    }

    public static void sendTo(ServerPlayer player, Object packet) {
        if (!(player instanceof FakePlayer)) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }
}
