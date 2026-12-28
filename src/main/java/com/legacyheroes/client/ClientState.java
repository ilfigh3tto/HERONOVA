package com.legacyheroes.client;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.hero.Ability;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Informazioni ricevute dal server che servono solo a disegnare l'interfaccia. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class ClientState {
    private static final Map<String, Long> READY_AT = new HashMap<>();
    private static boolean implants;
    private static boolean gamma;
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

    public static boolean hasImplants() {
        return implants;
    }

    public static boolean hasGamma() {
        return gamma;
    }

    public static void setCalls(boolean hasImplants, boolean hasGamma) {
        implants = hasImplants;
        gamma = hasGamma;
    }

    /** Uscendo da un mondo si dimentica tutto: il prossimo server manderà i propri dati. */
    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        READY_AT.clear();
        implants = false;
        gamma = false;
    }
}
