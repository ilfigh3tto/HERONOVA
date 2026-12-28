package com.legacyheroes.hero;

import com.legacyheroes.network.CooldownPacket;
import com.legacyheroes.network.ModNetwork;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * Ricariche delle abilità, tenute dal server e comunicate al client solo quando partono.
 * Seguono il potere e non il tasto: cambiare costume non le azzera e non le passa a un altro eroe.
 */
public final class AbilityCooldowns {
    private static final Map<UUID, Map<String, Integer>> READY_AT = new HashMap<>();

    private AbilityCooldowns() {
    }

    public static boolean isReady(ServerPlayer player, Ability ability) {
        Map<String, Integer> times = READY_AT.get(player.getUUID());
        return times == null || times.getOrDefault(ability.id(), 0) <= player.server.getTickCount();
    }

    public static void start(ServerPlayer player, Ability ability) {
        READY_AT.computeIfAbsent(player.getUUID(), id -> new HashMap<>())
                .put(ability.id(), player.server.getTickCount() + ability.cooldownTicks());
        ModNetwork.sendTo(player, new CooldownPacket(ability.id(), ability.cooldownTicks()));
    }

    public static void forget(UUID player) {
        READY_AT.remove(player);
    }
}
