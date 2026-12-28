package com.legacyheroes.network;

import com.legacyheroes.hero.AbilityKey;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.suit.SuitCommands;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** Il client comunica solo il tasto premuto: costume, energia e attese li controlla il server. */
public record AbilityPacket(AbilityKey key) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeEnum(key);
    }

    public static AbilityPacket read(FriendlyByteBuf buffer) {
        return new AbilityPacket(buffer.readEnum(AbilityKey.class));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        ServerPlayer player = context.get().getSender();
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return;
        }
        Hero hero = Heroes.wornBy(player);
        if (key == AbilityKey.K) {
            SuitCommands.onCostumeKey(player);
        } else if (hero != null) {
            hero.useAbility(player, key);
        } else if (key == AbilityKey.B) {
            // Senza costume lo stesso tasto lo richiama
            SuitCommands.onSuitKey(player);
        } else if (key == AbilityKey.N) {
            SuitCommands.openNearestOrders(player);
        }
    }
}
