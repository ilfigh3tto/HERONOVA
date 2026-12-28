package com.legacyheroes.client.anim;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.WebLines;
import com.legacyheroes.client.render.BeamRenderer;
import com.legacyheroes.client.render.BifrostRenderer;
import com.legacyheroes.client.render.CrackRenderer;
import com.legacyheroes.client.render.EffectRenderer;
import com.legacyheroes.client.render.ShockwaveRenderer;
import com.legacyheroes.hero.Attack;
import com.legacyheroes.hero.Combat;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.HeroFlight;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.ThorHero;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.network.ChestBeamPacket;
import com.legacyheroes.network.EffectKind;
import com.legacyheroes.network.EffectPacket;
import com.legacyheroes.registry.ModSounds;
import com.legacyheroes.suit.SuitParts;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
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
import net.minecraft.world.phys.Vec3;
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
            Map.entry("laser", 14), Map.entry("emp", 16),
            Map.entry("lightning_strike", 12), Map.entry("storm", 34), Map.entry("overcharge", 78), Map.entry("overcharge_release", 16),
            Map.entry("bifrost", 36), Map.entry("thor_dress", 24), Map.entry("nano_lightning", 16), Map.entry("sky_slam", 74),
            Map.entry("heavy_repulsor", 16), Map.entry("power_punch", 14), Map.entry("lightning_bolt", 10),
            Map.entry("web_shot", 9), Map.entry("web_yank", 14), Map.entry("web_zip", 16), Map.entry("web_bomb", 14), Map.entry("web_combo", 14),
            Map.entry("spider_sense", 16), Map.entry("eldritch_bolt", 9), Map.entry("eldritch_blast", 22), Map.entry("seraphim_shield", 18),
            Map.entry("cyttorak", 26), Map.entry("ikonn", 30), Map.entry("portal", 34), Map.entry("time_stone", 44),
            Map.entry("hulk_out", 64), Map.entry("hulk_calm", 34), Map.entry("hulk_punch", 10), Map.entry("hulk_clap", 16),
            Map.entry("boulder", 18), Map.entry("roar", 34), Map.entry("worldbreaker", 30), Map.entry("super_leap", 14), Map.entry("puny_god", 37));
    private static final int DRESS_TICKS = 26;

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
    private float visor;
    private float visorO;
    private Combat.Phase phase = Combat.Phase.NONE;
    private int phaseTicks;
    private float aim;
    private float aimO;
    private float chest;
    private float chestO;
    private int dressAge = DRESS_TICKS;
    private float swing;
    private float swingO;
    private float climb;
    private float climbO;
    private float climbStep;
    private Direction wall;
    private SoundInstance chargeSound;
    private int stompAge = 20;
    private int beamAge;
    private int beamDuration;
    private float beamPower;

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
        if (animation.equals("dress")) {
            motion.dressAge = 0;
        }
        if (Set.of("bifrost_arrive", "ground_slam", "hulk_smash", "sky_slam_impact").contains(animation)) {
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

    /** La guardia con R premuto: braccio teso, e poi la carica. */
    public static void aim(int entityId, Combat.Phase phase) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(entityId) instanceof LivingEntity entity) {
            HeroMotion motion = of(entity);
            if (motion.phase != phase) {
                motion.phase = phase;
                motion.phaseTicks = 0;
            }
        }
    }

    /** Un unibeam comincia: da qui in poi lo disegna il client, seguendo lo sguardo. */
    public static void beam(ChestBeamPacket packet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(packet.entityId()) instanceof LivingEntity entity) {
            HeroMotion motion = of(entity);
            motion.beamAge = 0;
            motion.beamDuration = packet.duration();
            motion.beamPower = packet.power();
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
        visor = Mth.clamp(visor + (SuitData.isVisorOpen(player.getItemBySlot(EquipmentSlot.HEAD)) ? 0.1F : -0.1F), 0.0F, 1.0F);
        aimO = aim;
        aim += ((phase != Combat.Phase.NONE && phase != Combat.Phase.CHEST ? 1.0F : 0.0F) - aim) * 0.35F;
        chestO = chest;
        chest += ((phase == Combat.Phase.CHEST || beamAge < beamDuration ? 1.0F : 0.0F) - chest) * 0.3F;
        phaseTicks++;
        updateChargeSound(player);
        dressAge++;
        swingO = swing;
        swing += ((WebLines.isSwinging(player) ? 1.0F : 0.0F) - swing) * 0.3F;
        climbO = climb;
        boolean climbing = Heroes.wornBy(player) == Heroes.SPIDER_MAN && WebLines.isClimbing(player);
        climb += ((climbing ? 1.0F : 0.0F) - climb) * 0.35F;
        climbStep += (float) Math.min(0.5, player.position().distanceTo(new Vec3(player.xo, player.yo, player.zo))) * 2.6F;
        if (climbing) {
            wall = WebLines.wallBeside(player);
        }
        powerAge++;
        beamAge++;
        stompAge++;
        landingAge = Math.min(LANDING_TICKS, landingAge + 1);
        detectLanding(player, flying);
    }

    /** Il sibilo della carica parte solo se si tiene premuto, e si spegne con il colpo. */
    private void updateChargeSound(Player player) {
        boolean charging = phase.isCharging() && phaseTicks >= 5 && Heroes.wornBy(player) == Heroes.IRON_MAN;
        if (charging && chargeSound == null) {
            Attack attack = Heroes.IRON_MAN.attack(player, phase);
            if (attack != null && !attack.isContinuous()) {
                chargeSound = new EntityBoundSoundInstance(ModSounds.CHARGE.get(), SoundSource.PLAYERS, 0.35F,
                        phase == Combat.Phase.CHEST ? 0.6F : phase == Combat.Phase.HEAVY ? 0.9F : 1.3F, player, player.getRandom().nextLong());
                Minecraft.getInstance().getSoundManager().play(chargeSound);
            }
        } else if (!charging && chargeSound != null) {
            Minecraft.getInstance().getSoundManager().stop(chargeSound);
            chargeSound = null;
        }
    }

    private void detectLanding(Player player, boolean flying) {
        if (player.onGround()) {
            boolean heroic = canLandHeroically(player) && !player.isInWater() && !player.isSpectator();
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

    /** Ginocchio a terra per chi vola e per Spider-Man; Hulk atterra in piedi, con il suo cratere. */
    private static boolean canLandHeroically(Player player) {
        Hero hero = Heroes.wornBy(player);
        return hero != null && hero != Heroes.HULK && (hero != Heroes.IRON_MAN || SuitParts.hasBoots(player));
    }

    /** Ognuno tocca terra a modo suo: metallo, tuono, magia, o quasi nessun rumore. */
    private void land(LivingEntity entity, float strength) {
        landingAge = 0;
        Hero hero = Heroes.wornBy(entity);
        // Spider-Man e Strange non fanno tremare lo schermo
        landingStrength = hero == Heroes.SPIDER_MAN ? 0.0F : hero == Heroes.DOCTOR_STRANGE ? 0.15F : strength;
        Level level = entity.level();
        Vec3 feet = entity.position();
        if (hero == Heroes.SPIDER_MAN) {
            dust(entity, Math.round(6.0F + 10.0F * strength), 0.6F);
            sound(entity, SoundEvents.WOOL_FALL, 0.7F, 1.1F);
            sound(entity, SoundEvents.PLAYER_SMALL_FALL, 0.5F, 1.3F);
            return;
        }
        if (hero == Heroes.DOCTOR_STRANGE) {
            EffectRenderer.add(new EffectPacket(EffectKind.MANDALA, 0, feet.add(0.0, 0.05, 0.0), new Vec3(0.0, 1.0, 0.0), 1.4F + 1.6F * strength, 26, 0xFF9A2E));
            for (int i = 0; i < 18 + 30 * strength; i++) {
                double angle = level.random.nextDouble() * Mth.TWO_PI;
                double speed = 0.05 + 0.12 * level.random.nextDouble();
                level.addParticle(ParticleTypes.FLAME, feet.x + Math.cos(angle) * 0.5, feet.y + 0.1, feet.z + Math.sin(angle) * 0.5, Math.cos(angle) * speed, 0.03, Math.sin(angle) * speed);
            }
            sound(entity, ModSounds.MAGIC.get(), 0.6F + 0.4F * strength, 1.3F);
            if (strength > 0.6F) {
                CrackRenderer.add(level, feet, 1.6F + 1.4F * strength, 0xFF9A2E);
            }
            return;
        }
        dust(entity, Math.round(26.0F + 60.0F * strength), 1.0F);
        sound(entity, SoundEvents.GENERIC_EXPLODE, 0.45F * strength, hero == Heroes.THOR ? 1.1F : 1.6F);
        if (hero == Heroes.THOR) {
            boolean golden = ThorHero.isOvercharged(entity);
            sound(entity, SoundEvents.TRIDENT_THUNDER, 0.6F + strength, 0.8F);
            for (int i = 0; i < 4 + Math.round(8.0F * strength); i++) {
                Vec3 direction = Vec3.directionFromRotation(0.0F, level.random.nextFloat() * 360.0F).scale(1.2 + 2.6 * strength * level.random.nextDouble());
                BeamRenderer.add(golden ? BeamStyle.GOLD_SPARK : BeamStyle.SPARK, feet.add(direction.scale(0.15)).add(0.0, 0.1, 0.0), feet.add(direction).add(0.0, 0.08, 0.0));
            }
        } else if (hero == Heroes.IRON_MAN) {
            sound(entity, SoundEvents.ANVIL_LAND, 0.3F + 0.3F * strength, 0.6F);
        }
        ShockwaveRenderer.add(feet, 1.5F + 3.5F * strength, hero == Heroes.THOR ? 0x9CB8FF : 0xBFD8FF);
        if (strength > 0.45F) {
            CrackRenderer.add(level, feet, 1.4F + 2.4F * strength, hero == Heroes.THOR ? 0x7FA0FF : 0);
        }
    }

    /** Un passo di Hulk: un piccolo tremito per chi gli è vicino e la polvere sotto il piede. */
    public void stomp(Player player) {
        dust(player, 7, 0.5F);
        stompAge = 0;
    }

    private static void sound(LivingEntity entity, SoundEvent sound, float volume, float pitch) {
        entity.level().playLocalSound(entity.getX(), entity.getY(), entity.getZ(), sound, SoundSource.PLAYERS, volume, pitch, false);
    }

    /** Polvere del terreno vero, a raggiera. */
    private static void dust(LivingEntity entity, int count, float force) {
        Level level = entity.level();
        BlockState ground = level.getBlockState(BlockPos.containing(entity.getX(), entity.getY() - 0.3, entity.getZ()));
        RandomSource random = entity.getRandom();
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double speed = (0.12 + random.nextDouble() * 0.3) * force;
            double x = entity.getX() + Math.cos(angle) * 0.4;
            double z = entity.getZ() + Math.sin(angle) * 0.4;
            if (!ground.isAir()) {
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), x, entity.getY() + 0.1, z,
                        Math.cos(angle) * speed * 12.0, (1.5 + random.nextDouble() * 3.0) * force, Math.sin(angle) * speed * 12.0);
            }
            if (i % 7 == 0) {
                level.addParticle(ParticleTypes.POOF, x, entity.getY() + 0.1, z, Math.cos(angle) * speed, 0.03, Math.sin(angle) * speed);
            }
        }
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

    public Combat.Phase phase() {
        return phase;
    }

    public float aim(float partialTick) {
        return Mth.lerp(partialTick, aimO, aim);
    }

    /** Tick di carica dell'attacco in corso; zero se non si sta caricando. */
    public float chargeTicks(float partialTick) {
        return phase.isCharging() ? phaseTicks + partialTick : 0.0F;
    }

    /** Petto in fuori: mentre l'unibeam si carica e finché esce. */
    public float chest(float partialTick) {
        return Mth.lerp(partialTick, chestO, chest);
    }

    /** Spessore del raggio in questo istante: si apre di colpo, resta pieno e si spegne; zero se non c'è. */
    public float beam(float partialTick) {
        float age = beamAge + partialTick;
        float left = beamDuration - age;
        return left <= 0.0F ? 0.0F : beamPower * Math.min(1.0F, age / 3.0F) * Math.min(1.0F, left / 6.0F);
    }

    public float beamAge(float partialTick) {
        return beamAge + partialTick;
    }

    /** Quanto è coperto il corpo dal costume appena indossato, da 0 a 1. */
    public float dress(float partialTick) {
        return Math.min(1.0F, (dressAge + partialTick) / DRESS_TICKS);
    }

    /** Quanto è attaccato a una parete, da 0 a 1. */
    public float climb(float partialTick) {
        return Mth.lerp(partialTick, climbO, climb);
    }

    /** Cresce con la strada fatta sul muro: decide quale mano si muove. */
    public float climbStep() {
        return climbStep;
    }

    public Direction wall() {
        return wall;
    }

    public float swing(float partialTick) {
        return Mth.lerp(partialTick, swingO, swing);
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

    public static float smooth(float value) {
        return value * value * (3.0F - 2.0F * value);
    }

    // ------------------------------------------------------------ Effetti su chi gioca

    /** Durante l'atterraggio, sulla piattaforma e nel raggio del Bifrost non ci si muove. */
    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        HeroMotion motion = of(event.getEntity());
        boolean landing = motion.landingAge < LANDING_LOCK;
        boolean travelling = motion.power.equals("bifrost") && motion.powerAge < TRIP_LOCK;
        if (landing || travelling || motion.power.equals("hulk_out") && motion.powerAge < 62) {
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
        } else if (motion.power.equals("hulk_out")) {
            shake += motion.powerAge(partialTick) > 42.0F ? motion.powerWeight(partialTick) * 3.0F : 0.4F;
        } else if (Set.of("roar", "worldbreaker", "hulk_clap").contains(motion.power)) {
            shake += motion.powerWeight(partialTick) * 1.6F;
        } else if (motion.power.equals("overcharge_release")) {
            shake += motion.powerWeight(partialTick) * 3.0F;
        }
        shake += motion.beam(partialTick) * 0.8F + Math.max(0.0F, 0.45F - 0.09F * (motion.stompAge + partialTick));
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
