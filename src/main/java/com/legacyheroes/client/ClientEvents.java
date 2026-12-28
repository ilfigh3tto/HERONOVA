package com.legacyheroes.client;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.client.render.BeamRenderer;
import com.legacyheroes.hero.Ability;
import com.legacyheroes.hero.AbilityKey;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.HeroFlight;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.ThorHero;
import com.legacyheroes.network.AbilityPacket;
import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.network.ModNetwork;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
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
        if (Heroes.THOR.isWornBy(player) && !player.isInvisible()) {
            spawnThunderAura(player);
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

    /** I getti li disegna il modello: qui solo scia di condensa, polvere sollevata da terra e scariche di Thor. */
    private static void spawnFlightParticles(Player player) {
        Level level = player.level();
        RandomSource random = level.random;
        boolean boosting = HeroFlight.isBoosting(player);
        if (Heroes.THOR.isWornBy(player)) {
            if (boosting || player.tickCount % 3 == 0) {
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, player.getRandomX(0.6), player.getRandomY(), player.getRandomZ(0.6), 0.0, 0.0, 0.0);
            }
            return;
        }
        if (boosting) {
            Vec3 behind = player.position().add(0.0, player.getBbHeight() / 2.0, 0.0)
                    .subtract(player.getLookAngle().scale(player.getBbHeight() * 1.5));
            level.addParticle(ParticleTypes.CLOUD, behind.x, behind.y, behind.z, random.nextGaussian() * 0.02,
                    random.nextGaussian() * 0.02, random.nextGaussian() * 0.02);
            return;
        }
        Vec3 feet = player.position();
        BlockHitResult ground = level.clip(new ClipContext(feet, feet.add(0.0, -4.5, 0.0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
        if (ground.getType() == HitResult.Type.BLOCK && random.nextInt(4) == 0) {
            // Il getto rimbalza sul terreno e spinge via la polvere
            double angle = random.nextDouble() * Mth.TWO_PI;
            double speed = 0.12 + 0.1 * random.nextDouble();
            level.addParticle(ParticleTypes.POOF, ground.getLocation().x + Math.cos(angle) * 0.4, ground.getLocation().y + 0.1,
                    ground.getLocation().z + Math.sin(angle) * 0.4, Math.cos(angle) * speed, 0.02, Math.sin(angle) * speed);
        }
    }

    /** Le scariche che corrono sul corpo di Thor: azzurre quando si carica, dorate con la forza di Odino. */
    private static void spawnThunderAura(Player player) {
        HeroMotion motion = HeroMotion.of(player);
        boolean golden = ThorHero.isOvercharged(player);
        float charge = motion.power().equals("overcharge") ? motion.powerWeight(0.0F) : 0.0F;
        RandomSource random = player.level().random;
        boolean ownEyes = player == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        int count = golden ? 2 : charge > 0.0F ? 2 + random.nextInt(2) : random.nextInt(30) == 0 ? 1 : 0;
        if (ownEyes) {
            // In prima persona poche e lontane dagli occhi, per non abbagliare
            count = Math.min(count, random.nextInt(3) == 0 ? 1 : 0);
        }
        for (int i = 0; i < count; i++) {
            Vec3 from = bodyPoint(player, random, ownEyes);
            Vec3 to = bodyPoint(player, random, ownEyes);
            boolean late = motion.powerAge(0.0F) > 34.0F;
            BeamRenderer.add(golden || charge > 0.0F && late ? BeamStyle.GOLD_SPARK : BeamStyle.SPARK, from, to);
        }
    }

    private static Vec3 bodyPoint(Player player, RandomSource random, boolean low) {
        double angle = random.nextDouble() * Mth.TWO_PI;
        double height = player.getBbHeight() * (low ? 0.1 + 0.4 * random.nextDouble() : random.nextDouble() * 1.05);
        return player.position().add(Math.cos(angle) * 0.42, height, Math.sin(angle) * 0.42);
    }
}
