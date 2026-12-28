package com.legacyheroes.network;

import com.legacyheroes.hero.Spell;
import com.legacyheroes.hero.Spells;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** Un incantesimo della ruota, con la sequenza di tasti appena completata. */
public record CastSpellPacket(Spell spell, String combination) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeEnum(spell);
        buffer.writeUtf(combination, 16);
    }

    public static CastSpellPacket read(FriendlyByteBuf buffer) {
        return new CastSpellPacket(buffer.readEnum(Spell.class), buffer.readUtf(16));
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        ServerPlayer player = context.get().getSender();
        if (player != null) {
            Spells.cast(player, spell, combination);
        }
    }
}
