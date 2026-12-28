package com.legacyheroes.network;

import com.legacyheroes.client.ClientState;
import com.legacyheroes.hero.Profile;
import com.legacyheroes.hero.Reactor;
import com.legacyheroes.suit.Hangar;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Il profilo di un giocatore, mandato a lui e a chi lo vede. */
public record ProfilePacket(int entityId, Reactor reactor, float toxicity, int valor, int flags) {
    public static final int IMPLANTS = 1;
    public static final int GAMMA = 2;
    public static final int SPIDER = 4;
    public static final int MYSTIC = 8;
    public static final ProfilePacket NOBODY = new ProfilePacket(-1, Reactor.NONE, 0.0F, 0, 0);

    public static ProfilePacket of(ServerPlayer player) {
        Profile profile = Profile.of(player);
        Hangar.Bay bay = Hangar.of(player);
        int flags = (bay.hasImplants() ? IMPLANTS : 0) | (bay.hasGamma() ? GAMMA : 0)
                | (profile.has(Profile.Power.SPIDER) ? SPIDER : 0) | (profile.has(Profile.Power.MYSTIC) ? MYSTIC : 0);
        return new ProfilePacket(player.getId(), profile.reactor(), profile.toxicity(), profile.valor(), flags);
    }

    public boolean has(int flag) {
        return (flags & flag) != 0;
    }

    public boolean isWorthy() {
        return valor >= Profile.MAX_VALOR;
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeEnum(reactor);
        buffer.writeFloat(toxicity);
        buffer.writeVarInt(valor);
        buffer.writeVarInt(flags);
    }

    public static ProfilePacket read(FriendlyByteBuf buffer) {
        return new ProfilePacket(buffer.readVarInt(), buffer.readEnum(Reactor.class), buffer.readFloat(), buffer.readVarInt(), buffer.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientState.setProfile(this));
    }
}
