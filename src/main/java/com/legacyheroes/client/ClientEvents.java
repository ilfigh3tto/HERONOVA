package com.legacyheroes.client;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.client.render.BeamRenderer;
import com.legacyheroes.client.render.ChargeEffects;
import com.legacyheroes.client.screen.SpellWheelScreen;
import com.legacyheroes.hero.Ability;
import com.legacyheroes.hero.AbilityKey;
import com.legacyheroes.hero.Attack;
import com.legacyheroes.hero.Combat;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.HeroFlight;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.ThorHero;
import com.legacyheroes.network.AbilityPacket;
import com.legacyheroes.network.AimPacket;
import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.suit.SuitParts;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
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
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class ClientEvents {
    private static final double BOOST_RESPONSE = 0.6;
    /** Le armi con ricarica così breve sparano a ripetizione tenendo premuto il tasto. */
    private static final int REPEATABLE_COOLDOWN = 12;

    private static final Set<AbilityKey> HELD = EnumSet.noneOf(AbilityKey.class);
    private static Combat.Phase sentPhase = Combat.Phase.NONE;

    private ClientEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (event.phase != TickEvent.Phase.END || player == null) {
            return;
        }
        ClientState.tick();
        SpellCombo.tick(player);
        Hero hero = Heroes.wornBy(player);
        Map<AbilityKey, Ability> abilities = hero == null ? Map.of() : hero.abilities(player);
        PortalAim.tick(player, hero);
        openWheel(hero);
        ModKeys.ABILITIES.forEach((key, mapping) -> {
            boolean pressed = justPressed(key, mapping);
            if (pressed && key == AbilityKey.V && hero == Heroes.DOCTOR_STRANGE && PortalAim.launch()) {
                return;
            }
            // L'unibeam si carica tenendo premuto: parte quando si lascia il tasto
            boolean chargeable = key == AbilityKey.C && hero != null && hero.attack(player, Combat.Phase.CHEST) != null;
            if (!chargeable && (pressed || isHeld(mapping, abilities.get(key)))) {
                ModNetwork.CHANNEL.sendToServer(new AbilityPacket(key));
            }
        });
        updateGuard(player, hero);
        WebLines.tick(player, hero == Heroes.SPIDER_MAN && !isGuarding(player, hero) && WebLines.wantsToSwing(player));
        HulkJump.tick(player, hero);
        ThrusterSound.update(player.clientLevel);
    }

    private static void openWheel(Hero hero) {
        boolean pressed = false;
        while (ModKeys.WHEEL.consumeClick()) {
            pressed = true;
        }
        if (!pressed || hero != Heroes.DOCTOR_STRANGE || Minecraft.getInstance().screen != null) {
            return;
        }
        if (SpellCombo.isActive()) {
            SpellCombo.cancel();
        } else {
            Minecraft.getInstance().setScreen(new SpellWheelScreen());
        }
    }

    /** Minecraft ripete il clic finché il tasto resta giù: conta solo il momento in cui viene premuto. */
    private static boolean justPressed(AbilityKey key, KeyMapping mapping) {
        boolean clicked = false;
        while (mapping.consumeClick()) {
            clicked = true;
        }
        boolean wasDown = mapping.isDown() ? !HELD.add(key) : HELD.remove(key);
        return clicked && !wasDown;
    }

    // ------------------------------------------------------------ Guardia e attacchi

    private static boolean isGuarding(LocalPlayer player, Hero hero) {
        return hero != null && ModKeys.AIM.isDown() && !player.isSpectator()
                && (hero.attack(player, false) != null || hero.attack(player, true) != null);
    }

    private static void updateGuard(LocalPlayer player, Hero hero) {
        Combat.Phase wanted = Combat.Phase.NONE;
        if (isGuarding(player, hero)) {
            wanted = Combat.Phase.AIM;
            if (Minecraft.getInstance().options.keyAttack.isDown() && canCharge(player, hero, Combat.Phase.LIGHT)) {
                wanted = Combat.Phase.LIGHT;
            } else if (Minecraft.getInstance().options.keyUse.isDown() && canCharge(player, hero, Combat.Phase.HEAVY)) {
                wanted = Combat.Phase.HEAVY;
            }
        } else if (hero == Heroes.IRON_MAN && ModKeys.ABILITIES.get(AbilityKey.C).isDown() && canCharge(player, hero, Combat.Phase.CHEST)) {
            wanted = Combat.Phase.CHEST;
        }
        if (wanted != sentPhase) {
            sentPhase = wanted;
            ModNetwork.CHANNEL.sendToServer(new AimPacket(player.getId(), wanted));
        }
    }

    private static boolean canCharge(LocalPlayer player, Hero hero, Combat.Phase phase) {
        Attack attack = hero.attack(player, phase);
        return attack != null && (sentPhase == phase || ClientState.cooldownTicksLeft(attack.ability()) <= 0.0F);
    }

    /** Con R premuto i pulsanti del mouse non rompono blocchi e non usano l'oggetto in mano. */
    @SubscribeEvent
    public static void onMouseAction(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && !event.isPickBlock() && (isGuarding(player, Heroes.wornBy(player)) || event.isUseItem() && WebLines.isAttached())) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        sentPhase = Combat.Phase.NONE;
        HELD.clear();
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
            if (Heroes.SPIDER_MAN.isWornBy(local)) {
                WebLines.climb(local);
            }
            if (HeroFlight.isUnstable(local) && local.getAbilities().flying) {
                stagger(local);
            }
        }
        if (HeroFlight.isFlying(player)) {
            spawnFlightParticles(player);
        }
        Hero worn = Heroes.wornBy(player);
        if (worn != null) {
            ChargeEffects.tick(player, worn);
        }
        if (worn == Heroes.THOR && !player.isInvisible()) {
            spawnThunderAura(player);
        }
    }

    /** Il movimento del giocatore è deciso dal suo client, come per il volo in creativa. */
    private static void boost(LocalPlayer player) {
        if (!player.getAbilities().flying || !player.isSprinting() || player.isSpectator()) {
            return;
        }
        Hero hero = Heroes.wornBy(player);
        // Chi non vola da sé, in creativa conserva la velocità normale
        if (hero != null && hero.canFly(player)) {
            Vec3 target = player.getLookAngle().scale(hero.boostSpeed(player));
            player.setDeltaMovement(player.getDeltaMovement().lerp(target, BOOST_RESPONSE));
        }
    }

    /** Senza le mani a correggere l'assetto la spinta degli stivali trascina di qua e di là. */
    private static void stagger(LocalPlayer player) {
        float time = player.tickCount;
        double strength = 0.008 * (2 - SuitParts.arms(player));
        player.setDeltaMovement(player.getDeltaMovement().add(
                strength * (Mth.sin(time * 0.19F) + 0.6 * Mth.sin(time * 0.47F)),
                strength * 0.7 * Mth.sin(time * 0.31F),
                strength * (Mth.cos(time * 0.23F) + 0.6 * Mth.sin(time * 0.41F))));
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
        if (Heroes.DOCTOR_STRANGE.isWornBy(player)) {
            // Il Mantello non ha motori: lascia solo qualche scintilla di magia
            if (boosting && random.nextInt(2) == 0) {
                level.addParticle(ParticleTypes.SMALL_FLAME, player.getRandomX(0.7), player.getRandomY(), player.getRandomZ(0.7), 0.0, 0.0, 0.0);
            }
            return;
        }
        if (HeroFlight.isUnstable(player) && random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.SMOKE, player.getRandomX(0.4), player.getY() + 0.1, player.getRandomZ(0.4),
                    random.nextGaussian() * 0.05, -0.08, random.nextGaussian() * 0.05);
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
