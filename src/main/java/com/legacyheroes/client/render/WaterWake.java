package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.hero.HeroFlight;
import com.legacyheroes.hero.Heroes;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Chi vola radente e veloce sull'acqua alza due ali di spruzzi dietro di sé, che si aprono e ricadono. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class WaterWake {
    private static final double MAX_HEIGHT = 4.0;
    private static final double MIN_SPEED = 0.55;
    private static final int LIFETIME = 34;
    private static final int FOAM = 0xEAF6FC;
    private static final int WATER = 0x9CCBE4;

    private record Splash(Vec3 position, Vec3 side, float strength, int born) {
    }

    private static final Map<Integer, Deque<Splash>> TRAILS = new HashMap<>();
    private static int clock;

    private WaterWake() {
    }

    /** Alla fine del tick: prima la posizione vecchia e la nuova coincidono. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player.level().isClientSide && HeroFlight.isFlying(event.player)
                && (Heroes.IRON_MAN.isWornBy(event.player) || Heroes.THOR.isWornBy(event.player))) {
            tick(event.player);
        }
    }

    private static void tick(Player player) {
        Vec3 velocity = new Vec3(player.getX() - player.xo, 0.0, player.getZ() - player.zo);
        double speed = velocity.length();
        if (speed < MIN_SPEED) {
            return;
        }
        Level level = player.level();
        Vec3 feet = player.position();
        BlockHitResult surface = level.clip(new ClipContext(feet.add(0.0, 0.5, 0.0), feet.add(0.0, -MAX_HEIGHT, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
        if (surface.getType() != HitResult.Type.BLOCK || !level.getFluidState(surface.getBlockPos()).is(FluidTags.WATER)) {
            return;
        }
        Vec3 water = surface.getLocation();
        float near = Mth.sqrt(1.0F - (float) Mth.clamp((feet.y - water.y) / MAX_HEIGHT, 0.0, 1.0));
        float strength = near * (float) Math.min(1.0, speed / 1.4);
        Vec3 side = new Vec3(-velocity.z, 0.0, velocity.x).normalize();
        Deque<Splash> trail = TRAILS.computeIfAbsent(player.getId(), id -> new ArrayDeque<>());
        trail.addLast(new Splash(water, side, strength, clock));
        RandomSource random = level.random;
        for (int i = 0; i < Math.round(10.0F * strength) + 2; i++) {
            int wing = random.nextBoolean() ? 1 : -1;
            Vec3 spot = water.add(side.scale(wing * (0.3 + 0.5 * random.nextDouble())));
            Vec3 throwing = side.scale(wing * (0.12 + 0.22 * random.nextDouble())).add(velocity.scale(0.15));
            level.addParticle(ParticleTypes.SPLASH, spot.x, spot.y + 0.1, spot.z, throwing.x, 0.3 + 0.4 * random.nextDouble(), throwing.z);
            if (i % 3 == 0) {
                level.addParticle(ParticleTypes.CLOUD, spot.x, spot.y + 0.15, spot.z, throwing.x * 0.8, 0.09 + 0.12 * strength * random.nextDouble(), throwing.z * 0.8);
            }
        }
        if (player.tickCount % 5 == 0) {
            level.playLocalSound(water.x, water.y, water.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.PLAYERS, 0.25F * strength, 1.2F, false);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            clock++;
            if (Minecraft.getInstance().level == null) {
                TRAILS.clear();
            }
            TRAILS.values().forEach(trail -> trail.removeIf(splash -> clock - splash.born() > LIFETIME));
            TRAILS.values().removeIf(Deque::isEmpty);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || TRAILS.isEmpty()) {
            return;
        }
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f view = event.getPoseStack().last().pose();
        float now = clock + event.getPartialTick();
        for (Deque<Splash> trail : TRAILS.values()) {
            Splash previous = null;
            for (Splash splash : trail) {
                if (previous != null && splash.born() - previous.born() < 3) {
                    for (int wing = -1; wing <= 1; wing += 2) {
                        curtain(veil, view, camera, previous, splash, wing, now);
                    }
                }
                previous = splash;
            }
        }
        buffers.endBatch(EffectTypes.VEIL);
    }

    /** Altezza e apertura dell'ala d'acqua in un punto della scia: sale di scatto, si allarga, ricade. */
    private static Vec3 crest(Splash splash, int wing, float age, float along) {
        float rise = 2.7F * splash.strength() * Mth.sin(Mth.PI * Math.min(1.0F, age / LIFETIME * 1.1F));
        float spread = 0.3F + 0.1F * age;
        return splash.position().add(splash.side().scale(wing * (spread * (0.55F + 0.45F * along)))).add(0.0, 0.03 + rise * along, 0.0);
    }

    private static void curtain(VertexConsumer consumer, Matrix4f view, Vec3 camera, Splash first, Splash second, int wing, float now) {
        float firstAge = now - first.born();
        float secondAge = now - second.born();
        for (int layer = 0; layer < 3; layer++) {
            float low = layer / 3.0F;
            float high = (layer + 1) / 3.0F;
            corner(consumer, view, camera, crest(first, wing, firstAge, low), firstAge, low, first.strength());
            corner(consumer, view, camera, crest(second, wing, secondAge, low), secondAge, low, second.strength());
            corner(consumer, view, camera, crest(second, wing, secondAge, high), secondAge, high, second.strength());
            corner(consumer, view, camera, crest(first, wing, firstAge, high), firstAge, high, first.strength());
        }
        // La schiuma che resta sull'acqua
        Vec3 inner = first.position().add(0.0, 0.03, 0.0);
        Vec3 next = second.position().add(0.0, 0.03, 0.0);
        corner(consumer, view, camera, inner, firstAge, 0.4F, first.strength());
        corner(consumer, view, camera, next, secondAge, 0.4F, second.strength());
        corner(consumer, view, camera, crest(second, wing, secondAge, 0.0F), secondAge, 0.0F, second.strength());
        corner(consumer, view, camera, crest(first, wing, firstAge, 0.0F), firstAge, 0.0F, first.strength());
    }

    private static void corner(VertexConsumer consumer, Matrix4f view, Vec3 camera, Vec3 point, float age, float height, float strength) {
        float fade = Math.max(0.0F, 1.0F - age / LIFETIME);
        float alpha = (0.85F - 0.6F * height) * fade * Math.min(1.0F, strength * 1.6F);
        EffectTypes.vertex(consumer, view, (float) (point.x - camera.x), (float) (point.y - camera.y), (float) (point.z - camera.z), height > 0.5F ? FOAM : WATER, alpha);
    }
}
