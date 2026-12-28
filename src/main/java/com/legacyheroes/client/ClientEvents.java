package com.legacyheroes.client;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.hero.Ability;
import com.legacyheroes.hero.AbilityKey;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.HeroFlight;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.network.AbilityPacket;
import com.legacyheroes.network.ModNetwork;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class ClientEvents {
    private static final double BOOST_RESPONSE = 0.6;
    /** Le armi con ricarica così breve sparano a ripetizione tenendo premuto il tasto. */
    private static final int REPEATABLE_COOLDOWN = 12;

    private ClientEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (event.phase != TickEvent.Phase.END || player == null) {
            return;
        }
        ClientState.tick();
        Hero hero = Heroes.wornBy(player);
        Map<AbilityKey, Ability> abilities = hero == null ? Map.of() : hero.abilities(player);
        ModKeys.ABILITIES.forEach((key, mapping) -> {
            boolean pressed = false;
            while (mapping.consumeClick()) {
                pressed = true;
            }
            if (pressed || isHeld(mapping, abilities.get(key))) {
                ModNetwork.CHANNEL.sendToServer(new AbilityPacket(key));
            }
        });
    }

    private static boolean isHeld(KeyMapping mapping, Ability ability) {
        return ability != null && ability.cooldownTicks() > 0 && ability.cooldownTicks() <= REPEATABLE_COOLDOWN
                && mapping.isDown() && ClientState.cooldownTicksLeft(ability) <= 0.0F;
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        if (event.phase != TickEvent.Phase.START || !player.level().isClientSide) {
            return;
        }
        if (player instanceof LocalPlayer local && local.isLocalPlayer()) {
            boost(local);
        }
        if (HeroFlight.isFlying(player)) {
            spawnFlightParticles(player);
        }
    }

    /** Il movimento del giocatore è deciso dal suo client, come per il volo in creativa. */
    private static void boost(LocalPlayer player) {
        if (!player.getAbilities().flying || !player.isSprinting() || player.isSpectator()) {
            return;
        }
        Hero hero = Heroes.wornBy(player);
        if (hero != null) {
            Vec3 target = player.getLookAngle().scale(hero.boostSpeed(player));
            player.setDeltaMovement(player.getDeltaMovement().lerp(target, BOOST_RESPONSE));
        }
    }

    private static void spawnFlightParticles(Player player) {
        boolean boosting = HeroFlight.isBoosting(player);
        double halfHeight = player.getBbHeight() / 2.0;
        Vec3 center = player.position().add(0.0, halfHeight, 0.0);
        Vec3 down = boosting ? player.getLookAngle().scale(-1.0) : new Vec3(0.0, -1.0, 0.0);
        Vec3 right = Vec3.directionFromRotation(0.0F, player.yBodyRot + 90.0F);
        ParticleOptions particle = Heroes.THOR.isWornBy(player)
                ? ParticleTypes.ELECTRIC_SPARK
                : new DustParticleOptions(Vec3.fromRGB24(0x9FF2FF).toVector3f(), 0.9F);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 boot = center.add(down.scale(halfHeight * 1.05)).add(right.scale(0.15 * halfHeight * side));
            player.level().addParticle(particle, boot.x, boot.y, boot.z, down.x * 0.1, down.y * 0.1, down.z * 0.1);
        }
    }
}
