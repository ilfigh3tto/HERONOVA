package com.legacyheroes.client.anim;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.render.BifrostRenderer;
import com.legacyheroes.client.render.ShockwaveRenderer;
import com.legacyheroes.hero.HeroFlight;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.item.SuitData;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Cosa sta facendo ogni eroe visibile: volo, atterraggi e poteri, con passaggi morbidi da una posa all'altra. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class HeroMotion {
    public static final int LANDING_TICKS = 30;
    private static final int LANDING_HOLD = 15;
    /** Quanto a lungo dopo l'impatto i comandi restano fermi. */
    private static final int LANDING_LOCK = 9;
    private static final int TRIP_LOCK = 26;
    private static final int MIN_AIR_TICKS = 6;
    private static final double FLIGHT_LANDING_SPEED = 0.18;
    private static final double FALL_LANDING_SPEED = 0.75;
    private static final float BLEND_SPEED = 0.22F;
    private static final Map<Entity, HeroMotion> MOTIONS = new WeakHashMap<>();

    /** Durata in tick della posa di ogni potere. */
    private static final Map<String, Integer> POSE_TICKS = Map.ofEntries(
            Map.entry("repulsor", 9), Map.entry("flamethrower", 7), Map.entry("rocket", 12), Map.entry("claw", 14),
            Map.entry("laser", 14), Map.entry("unibeam", 20), Map.entry("mega_beam", 24), Map.entry("emp", 16),
            Map.entry("lightning_strike", 12), Map.entry("storm", 34), Map.entry("overcharge", 78), Map.entry("overcharge_release", 16),
            Map.entry("bifrost", 36), Map.entry("thor_dress", 24), Map.entry("nano_lightning", 16));

    private float hover;
    private float hoverO;
    private float boost;
    private float boostO;
    private float roll;
    private float rollO;
    private int airTicks;
    private int sinceFlight = 100;
    private double fallSpeed;
    private int landingAge = LANDING_TICKS;
    private float landingStrength;
    private String power = "";
    private int powerAge;
    private boolean visorOpen;
    private float visor;
    private float visorO;

    private HeroMotion() {
    }

    public static HeroMotion of(Entity entity) {
        return MOTIONS.computeIfAbsent(entity, key -> new HeroMotion());
    }

    /** Arriva dal server quando qualcuno usa un potere. */
    public static void play(int entityId, String animation) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(entityId) instanceof LivingEntity entity)) {
            return;
        }
        HeroMotion motion = of(entity);
        if (Set.of("bifrost_arrive", "ground_slam", "thunder_clap").contains(animation)) {
            motion.land(entity, 1.0F);
        } else if (POSE_TICKS.containsKey(animation)) {
            motion.power = animation;
            motion.powerAge = 0;
        }
        if (animation.equals("overcharge_release")) {
            ShockwaveRenderer.add(entity.position(), 11.0F, 0xFFC63A);
            ShockwaveRenderer.add(entity.position().add(0.0, 1.0, 0.0), 6.0F, 0xFFE9A0);
        }
        if (animation.equals("bifrost") && entity == Minecraft.getInstance().player) {
            BifrostRenderer.startTunnel();
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player.level().isClientSide) {
            of(event.player).tick(event.player);
        }
    }

    private void tick(Player player) {
        boolean flying = HeroFlight.isFlying(player) && !player.onGround();
        boolean boosting = HeroFlight.isBoosting(player);
        hoverO = hover;
        boostO = boost;
        rollO = roll;
        visorO = visor;
        hover += ((flying && !boosting ? 1.0F : 0.0F) - hover) * BLEND_SPEED;
        boost += ((boosting ? 1.0F : 0.0F) - boost) * BLEND_SPEED;
        float turn = Mth.clamp(Mth.wrapDegrees(player.yBodyRot - player.yBodyRotO) * 4.5F, -45.0F, 45.0F);
        roll += ((boosting ? turn : 0.0F) - roll) * 0.18F;
        visorOpen = SuitData.isVisorOpen(player.getItemBySlot(EquipmentSlot.HEAD));
        visor = Mth.clamp(visor + (visorOpen ? 0.085F : -0.085F), 0.0F, 1.0F);
        powerAge++;
        landingAge = Math.min(LANDING_TICKS, landingAge + 1);
        detectLanding(player, flying);
    }

    private void detectLanding(Player player, boolean flying) {
        if (player.onGround()) {
            boolean heroic = Heroes.wornBy(player) != null && !player.isInWater() && !player.isSpectator();
            boolean fromFlight = sinceFlight < 5 && fallSpeed > FLIGHT_LANDING_SPEED;
            if (heroic && airTicks > MIN_AIR_TICKS && (fromFlight || fallSpeed > FALL_LANDING_SPEED)) {
                land(player, Mth.clamp((float) fallSpeed * 0.8F, 0.25F, 1.0F));
            }
            airTicks = 0;
            fallSpeed = 0.0;
        } else {
            airTicks++;
            fallSpeed = Math.max(fallSpeed * 0.8, player.yo - player.getY());
        }
        sinceFlight = flying ? 0 : sinceFlight + 1;
    }

    /** Polvere a raggiera, tonfo e un piccolo scossone per chi atterra. */
    private void land(LivingEntity entity, float strength) {
        landingAge = 0;
        landingStrength = strength;
        Level level = entity.level();
        BlockPos below = BlockPos.containing(entity.getX(), entity.getY() - 0.3, entity.getZ());
        BlockState ground = level.getBlockState(below);
        RandomSource random = entity.getRandom();
        int count = Math.round(26.0F + 60.0F * strength);
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double speed = 0.12 + random.nextDouble() * 0.35 * strength;
            double x = entity.getX() + Math.cos(angle) * 0.4;
            double z = entity.getZ() + Math.sin(angle) * 0.4;
            if (!ground.isAir()) {
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), x, entity.getY() + 0.1, z,
                        Math.cos(angle) * speed * 12.0, 1.5 + random.nextDouble() * 3.0, Math.sin(angle) * speed * 12.0);
            }
            if (i % 7 == 0) {
                level.addParticle(ParticleTypes.POOF, x, entity.getY() + 0.1, z, Math.cos(angle) * speed, 0.03, Math.sin(angle) * speed);
            }
        }
        level.playLocalSound(entity.getX(), entity.getY(), entity.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS,
                0.35F + 0.3F * strength, 0.6F, false);
        level.playLocalSound(entity.getX(), entity.getY(), entity.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS,
                0.45F * strength, 1.6F, false);
        ShockwaveRenderer.add(entity.position(), 1.5F + 3.5F * strength, Heroes.THOR.isWornBy(entity) ? 0xFFD060 : 0xBFD8FF);
    }

    // ------------------------------------------------------------ Letture per chi disegna

    public float hover(float partialTick) {
        return Mth.lerp(partialTick, hoverO, hover);
    }

    public float boost(float partialTick) {
        return Mth.lerp(partialTick, boostO, boost);
    }

    public float roll(float partialTick) {
        return Mth.lerp(partialTick, rollO, roll);
    }

    /** 0 = visiera chiusa, 1 = aperta. */
    public float visor(float partialTick) {
        return Mth.lerp(partialTick, visorO, visor);
    }

    public String power() {
        return power;
    }

    public float powerAge(float partialTick) {
        return powerAge + partialTick;
    }

    /** Peso della posa del potere in corso: entra di scatto ed esce con calma. */
    public float powerWeight(float partialTick) {
        int duration = POSE_TICKS.getOrDefault(power, 0);
        float age = powerAge(partialTick);
        return age >= duration ? 0.0F : smooth(Math.min(1.0F, age / 3.0F)) * smooth(Math.min(1.0F, (duration - age) / 5.0F));
    }

    /** 1 mentre il ginocchio e il pugno sono a terra. */
    public float landing(float partialTick) {
        float age = landingAge + partialTick;
        if (age >= LANDING_TICKS) {
            return 0.0F;
        }
        return smooth(Math.min(1.0F, 0.35F + age / 3.0F)) * smooth(Math.min(1.0F, (LANDING_TICKS - age) / (LANDING_TICKS - LANDING_HOLD)));
    }

    /** Secondi trascorsi dall'impatto: serve alla testa, che si rialza prima del corpo. */
    public float landingAge(float partialTick) {
        return landingAge + partialTick;
    }

    /** Quanto spingono i propulsori, da 0 a 1. */
    public float thrust(float partialTick) {
        return Mth.clamp(hover(partialTick) * 0.55F + boost(partialTick), 0.0F, 1.0F);
    }

    static float smooth(float value) {
        return value * value * (3.0F - 2.0F * value);
    }

    // ------------------------------------------------------------ Effetti su chi gioca

    /** Durante l'atterraggio, sulla piattaforma e nel raggio del Bifrost non ci si muove. */
    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        HeroMotion motion = of(event.getEntity());
        boolean landing = motion.landingAge < LANDING_LOCK;
        boolean travelling = motion.power.equals("bifrost") && motion.powerAge < TRIP_LOCK;
        if (landing || travelling || AssemblyAnimations.isHeldByPlatform(event.getEntity())) {
            Input input = event.getInput();
            input.forwardImpulse = 0.0F;
            input.leftImpulse = 0.0F;
            input.jumping = false;
            input.shiftKeyDown = false;
        }
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !(event.getCamera().getEntity() instanceof Player viewed)) {
            return;
        }
        HeroMotion motion = of(viewed);
        float partialTick = (float) event.getPartialTick();
        float age = motion.landingAge(partialTick);
        float shake = Math.max(0.0F, 1.0F - age / 10.0F) * motion.landingStrength * 2.2F + AssemblyAnimations.shake(viewed, partialTick);
        if (motion.power.equals("overcharge")) {
            shake += motion.powerWeight(partialTick) * 0.5F;
        } else if (motion.power.equals("overcharge_release")) {
            shake += motion.powerWeight(partialTick) * 3.0F;
        }
        float time = viewed.tickCount + partialTick;
        event.setPitch(event.getPitch() + shake * Mth.sin(time * 2.9F));
        event.setRoll(event.getRoll() + shake * 0.8F * Mth.cos(time * 2.3F));
        if (Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            // Dal casco: ci si abbassa con l'impatto e ci si inclina in virata
            event.setPitch(event.getPitch() + 9.0F * motion.landing(partialTick) * motion.landingStrength);
            event.setRoll(event.getRoll() + motion.roll(partialTick) * 0.35F);
        }
    }

    @SubscribeEvent
    public static void onFieldOfView(ViewportEvent.ComputeFov event) {
        if (event.usedConfiguredFov() && event.getCamera().getEntity() instanceof Player viewed) {
            event.setFOV(event.getFOV() * (1.0 + 0.10 * of(viewed).boost((float) event.getPartialTick())));
        }
    }
}
