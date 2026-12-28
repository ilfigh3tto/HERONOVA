package com.legacyheroes.client;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.hero.Ability;
import com.legacyheroes.network.ProfilePacket;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Informazioni ricevute dal server che servono solo a disegnare l'interfaccia. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class ClientState {
    private static final Map<String, Long> READY_AT = new HashMap<>();
    private static final Map<Integer, ProfilePacket> PROFILES = new HashMap<>();
    private static long ticks;

    private ClientState() {
    }

    static void tick() {
        ticks++;
    }

    public static long ticks() {
        return ticks;
    }

    public static void startCooldown(String ability, int duration) {
        READY_AT.put(ability, ticks + duration);
    }

    public static float cooldownTicksLeft(Ability ability) {
        long readyAt = READY_AT.getOrDefault(ability.id(), 0L);
        return Math.max(0.0F, readyAt - ticks - Minecraft.getInstance().getFrameTime());
    }

    /** 1 = appena usata, 0 = pronta. */
    public static float cooldownFraction(Ability ability) {
        return ability.cooldownTicks() == 0 ? 0.0F : Math.min(1.0F, cooldownTicksLeft(ability) / ability.cooldownTicks());
    }

    /** Il profilo di un giocatore visibile; mai null. */
    public static ProfilePacket profile(Entity entity) {
        return entity == null ? ProfilePacket.NOBODY : PROFILES.getOrDefault(entity.getId(), ProfilePacket.NOBODY);
    }

    /** Il proprio profilo. */
    public static ProfilePacket me() {
        return profile(Minecraft.getInstance().player);
    }

    public static void setProfile(ProfilePacket profile) {
        PROFILES.put(profile.entityId(), profile);
    }

    /** Uscendo da un mondo si dimentica tutto: il prossimo server manderà i propri dati. */
    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        READY_AT.clear();
        PROFILES.clear();
    }
}
