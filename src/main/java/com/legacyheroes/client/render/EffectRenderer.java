package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.hero.Illusions;
import com.legacyheroes.hero.SkySlam;
import com.legacyheroes.hero.Spells;
import com.legacyheroes.hero.TimeField;
import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.network.EffectKind;
import com.legacyheroes.network.EffectPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Magie, ragnatele e onde d'urto: tutto ciò che dura qualche istante e non è un raggio. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class EffectRenderer {
    static final ResourceLocation MANDALA = LegacyHeroes.id("textures/effect/mandala.png");
    private static final ResourceLocation SEAL = LegacyHeroes.id("textures/effect/mandala_seal.png");
    private static final ResourceLocation CLOCK = LegacyHeroes.id("textures/effect/time_ring.png");
    static final int ORANGE = 0xFF9A2E;
    private static final int PALE = 0xFFE6B0;
    private static final List<Effect> EFFECTS = new ArrayList<>();
    /** Impedisce che le copie di Strange disegnino a loro volta altre copie. */
    private static boolean drawingClones;

    private record Rubble(BlockState state, Vec3 start, Vec3 velocity, float size, float spin) {
    }

    private static final class Effect {
        private final EffectPacket packet;
        private final ClientLevel level;
        private final List<Rubble> rubble = new ArrayList<>();
        private int age;

        private Effect(EffectPacket packet, ClientLevel level) {
            this.packet = packet;
            this.level = level;
        }
    }

    private EffectRenderer() {
    }

    public static void add(EffectPacket packet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Effect effect = new Effect(packet, level);
        EFFECTS.add(effect);
        switch (packet.kind()) {
            case DEBRIS -> breakGround(effect);
            case SPARK_WAVE -> CrackRenderer.add(level, packet.position(), 5.5F, packet.color());
            case TIME_FIELD -> TimeField.add(level, packet.position(), packet.size(), packet.duration());
            case CLONES -> puff(level, packet);
            default -> { }
        }
    }

    /** Scintille in tutti i nove posti, anche dove finisce quello vero: così non si capisce qual è. */
    private static void puff(ClientLevel level, EffectPacket packet) {
        for (int index = 0; index <= Illusions.CENTER; index++) {
            Vec3 spot = Illusions.place(level, packet.position(), Illusions.CENTER, index, true);
            for (int j = 0; j < 16; j++) {
                level.addParticle(ParticleTypes.FLAME, spot.x + level.random.nextGaussian() * 0.25, spot.y + level.random.nextDouble() * 1.9,
                        spot.z + level.random.nextGaussian() * 0.25, level.random.nextGaussian() * 0.04, 0.02, level.random.nextGaussian() * 0.04);
            }
        }
    }

    /** Solleva pezzi del terreno vero, scelti sotto il punto dell'impatto. */
    private static void breakGround(Effect effect) {
        RandomSource random = effect.level.random;
        float radius = effect.packet.size();
        int count = Math.round(8 + radius * 7);
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double distance = radius * Math.sqrt(random.nextDouble());
            Vec3 spot = effect.packet.position().add(Math.cos(angle) * distance, 0.0, Math.sin(angle) * distance);
            BlockPos pos = BlockPos.containing(spot.x, spot.y - 0.4, spot.z);
            for (int depth = 0; depth < 3 && effect.level.getBlockState(pos).getRenderShape() != RenderShape.MODEL; depth++) {
                pos = pos.below();
            }
            BlockState state = effect.level.getBlockState(pos);
            if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) {
                continue;
            }
            double outward = 0.05 + 0.14 * random.nextDouble();
            Vec3 velocity = new Vec3(Math.cos(angle) * outward, 0.22 + 0.34 * random.nextDouble() * (1.3 - distance / radius), Math.sin(angle) * outward);
            effect.rubble.add(new Rubble(state, new Vec3(spot.x, pos.getY() + 0.8, spot.z), velocity, 0.22F + 0.42F * random.nextFloat(), random.nextFloat() * 14.0F - 7.0F));
            for (int j = 0; j < 2; j++) {
                effect.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), spot.x, pos.getY() + 1.1, spot.z,
                        velocity.x * 10.0, 3.0 + random.nextDouble() * 4.0, velocity.z * 10.0);
            }
            if (i % 3 == 0) {
                effect.level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, spot.x, pos.getY() + 1.1, spot.z, velocity.x * 0.3, 0.02, velocity.z * 0.3);
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.END && !minecraft.isPaused()) {
            EFFECTS.removeIf(effect -> effect.level != minecraft.level || ++effect.age >= effect.packet.duration());
            for (Effect effect : List.copyOf(EFFECTS)) {
                switch (effect.packet.kind()) {
                    case TIME_FIELD -> motes(effect);
                    case SPARK_WAVE -> sparkWave(effect);
                    case FLAME_WHIPS -> embers(effect);
                    case WHIRLWIND -> leaves(effect);
                    case CLONES -> vanish(effect);
                    default -> { }
                }
            }
        }
    }

    /** Il fronte dell'onda: fulmini che saltano dal terreno, zolle sollevate e scintille, sempre più lontano. */
    private static void sparkWave(Effect effect) {
        RandomSource random = effect.level.random;
        float front = SkySlam.front(effect.age);
        Vec3 direction = effect.packet.direction();
        float yaw = (float) (Mth.atan2(-direction.x, direction.z) * Mth.RAD_TO_DEG);
        int count = 10 + Math.round(front * 1.6F);
        Vec3 previous = null;
        for (int i = 0; i <= count; i++) {
            float angle = yaw - SkySlam.HALF_ANGLE + 2.0F * SkySlam.HALF_ANGLE * i / count;
            Vec3 spot = effect.packet.position().add(Vec3.directionFromRotation(0.0F, angle).scale(front + random.nextGaussian() * 0.4));
            BlockHitResult ground = effect.level.clip(new ClipContext(spot.add(0.0, 3.0, 0.0), spot.add(0.0, -6.0, 0.0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, null));
            Vec3 base = ground.getLocation();
            if (previous != null && previous.distanceTo(base) < 5.0) {
                BeamRenderer.add(BeamStyle.GOLD_SPARK, previous.add(0.0, 0.15, 0.0), base.add(0.0, 0.15, 0.0));
            }
            previous = base;
            BeamRenderer.add(i % 3 == 0 ? BeamStyle.SPARK : BeamStyle.GOLD_SPARK, base, base.add(random.nextGaussian() * 0.5, 0.8 + random.nextDouble() * 1.6, random.nextGaussian() * 0.5));
            BlockState state = effect.level.getBlockState(ground.getBlockPos());
            if (!state.isAir() && i % 2 == 0) {
                effect.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), base.x, base.y + 0.2, base.z, 0.0, 6.0 + random.nextDouble() * 5.0, 0.0);
            }
            effect.level.addParticle(ParticleTypes.ELECTRIC_SPARK, base.x, base.y + 0.3, base.z, random.nextGaussian() * 0.4, 0.5 + random.nextDouble() * 0.6, random.nextGaussian() * 0.4);
        }
    }

    private static void motes(Effect effect) {
        RandomSource random = effect.level.random;
        for (int i = 0; i < 5; i++) {
            Vec3 spot = effect.packet.position().add((random.nextDouble() - 0.5) * 24.0, random.nextDouble() * 6.0 - 1.0, (random.nextDouble() - 0.5) * 24.0);
            effect.level.addParticle(new DustParticleOptions(new Vector3f(0.3F, 1.0F, 0.5F), 0.7F), spot.x, spot.y, spot.z, 0.0, 0.0, 0.0);
        }
    }

    // ------------------------------------------------------------ Disegno

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        Vec3 camera = event.getCamera().getPosition();
        float partialTick = event.getPartialTick();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            for (Effect effect : EFFECTS) {
                switch (effect.packet.kind()) {
                    case CLONES -> clones(event, effect, buffers, camera, partialTick);
                    case DEBRIS -> rubble(event, effect, buffers, camera, partialTick);
                    default -> { }
                }
            }
            buffers.endBatch();
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            MultiBufferSource.BufferSource effects = EffectTypes.BUFFERS;
            for (Effect effect : EFFECTS) {
                Matrix4f view = new Matrix4f(event.getPoseStack().last().pose());
                draw(effect, view, camera, effects, partialTick);
                boolean worn = effect.packet.kind() == EffectKind.MIRROR || effect.packet.kind() == EffectKind.FLAME_WHIPS;
                if (worn && effect.level.getEntity(effect.packet.entityId()) instanceof Player player) {
                    // Anche le proiezioni hanno lo stesso incantesimo addosso, altrimenti si capirebbe chi è quello vero
                    for (Vec3 offset : projections(player, partialTick)) {
                        draw(effect, view, camera.subtract(offset), effects, partialTick);
                    }
                }
            }
            for (Player player : minecraft.level.players()) {
                ChargeEffects.draw(player, new Matrix4f(event.getPoseStack().last().pose()), camera, effects, partialTick, event.getCamera());
                for (Vec3 offset : projections(player, partialTick)) {
                    // Le proiezioni caricano i colpi insieme all'originale
                    ChargeEffects.draw(player, new Matrix4f(event.getPoseStack().last().pose()), camera.subtract(offset), effects, partialTick, event.getCamera());
                }
            }
            effects.endBatch();
        }
    }

    static Matrix4f at(Matrix4f view, Vec3 camera, Vec3 position) {
        return new Matrix4f(view).translate((float) (position.x - camera.x), (float) (position.y - camera.y), (float) (position.z - camera.z));
    }

    /** Ruota il sistema in modo che +Y guardi lungo la direzione: dischi e anelli stanno sul piano XZ. */
    static Matrix4f facing(Matrix4f matrix, Vec3 direction) {
        return new Matrix4f(matrix).rotate(new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), direction.normalize().toVector3f()));
    }

    static void quad(VertexConsumer consumer, Matrix4f matrix, float size, float turn, int color, float alpha) {
        Matrix4f turned = new Matrix4f(matrix).rotateY(turn);
        EffectTypes.vertex(consumer, turned, -size, 0.0F, -size, color, alpha, 0.0F, 0.0F);
        EffectTypes.vertex(consumer, turned, -size, 0.0F, size, color, alpha, 0.0F, 1.0F);
        EffectTypes.vertex(consumer, turned, size, 0.0F, size, color, alpha, 1.0F, 1.0F);
        EffectTypes.vertex(consumer, turned, size, 0.0F, -size, color, alpha, 1.0F, 0.0F);
    }

    private static void draw(Effect effect, Matrix4f view, Vec3 camera, MultiBufferSource buffers, float partialTick) {
        EffectPacket packet = effect.packet;
        float age = effect.age + partialTick;
        float left = packet.duration() - age;
        Entity entity = packet.entityId() == 0 ? null : effect.level.getEntity(packet.entityId());
        Vec3 position = entity == null ? packet.position() : entity.getPosition(partialTick);
        Matrix4f matrix = at(view, camera, position);
        switch (packet.kind()) {
            case MANDALA -> {
                float grow = overshoot(Math.min(1.0F, age / 5.0F));
                float alpha = Math.min(1.0F, left / 5.0F);
                mandala(buffers, facing(matrix, packet.direction()), packet.size() * grow, age, packet.color(), alpha);
            }
            case TIME_FIELD -> timeField(buffers, at(view, camera, packet.position()), packet, age, left);
            case WEB_COCOON -> cocoon(buffers, matrix, entity, left);
            case CYTTORAK_BANDS -> bands(buffers, matrix, entity, age, left);
            case WEB_NET -> net(buffers, matrix, packet.size(), age, left);
            case SHOCK_RINGS -> shockRings(buffers, facing(matrix, packet.direction()), packet, age);
            case SPIDER_SENSE -> spiderSense(buffers, matrix, entity, age, left);
            case FLAME_WHIPS -> whips(buffers, matrix, packet, age, left);
            case BUTTERFLIES -> butterflies(buffers, at(view, camera, packet.position()), packet, age, left);
            case WHIRLWIND -> whirlwind(effect, buffers, view, camera, age, left);
            case MIRROR -> mirror(buffers, matrix, entity, packet, age, left);
            case REACTOR_IMPLANT -> implant(buffers, matrix, entity, packet, age, partialTick);
            default -> { }
        }
    }

    /** Il reattore si accende: anelli che si stringono sul petto e poi un'onda che attraversa il corpo. */
    private static void implant(MultiBufferSource buffers, Matrix4f matrix, Entity entity, EffectPacket packet, float age, float partialTick) {
        if (!(entity instanceof LivingEntity body)) {
            return;
        }
        float yaw = Mth.rotLerp(partialTick, body.yBodyRotO, body.yBodyRot);
        Vec3 forward = Vec3.directionFromRotation(0.0F, yaw);
        Matrix4f chest = facing(new Matrix4f(matrix).translate((float) forward.x * 0.24F, body.getBbHeight() * 0.72F, (float) forward.z * 0.24F), forward);
        VertexConsumer glow = EffectTypes.glow(buffers);
        float gather = Math.min(1.0F, age / 22.0F);
        for (int i = 0; i < 4; i++) {
            float phase = (gather * 2.0F + i * 0.25F) % 1.0F;
            EffectTypes.ring(glow, chest, 0.02F, 0.9F * (1.0F - phase) + 0.08F, 0.02F, packet.color(), gather < 1.0F ? phase : 0.0F);
        }
        float burst = Mth.clamp((age - 22.0F) / 24.0F, 0.0F, 1.0F);
        if (burst > 0.0F) {
            EffectTypes.disc(glow, chest, 0.03F, 0.5F * (1.0F - burst) + 0.12F, 0xFFFFFF, 1.0F - burst);
            for (int i = 0; i < 3; i++) {
                EffectTypes.ring(glow, new Matrix4f(matrix).translate(0.0F, body.getBbHeight() * (0.1F + 0.42F * i), 0.0F), 0.0F, 0.3F + 1.6F * burst, 0.05F, packet.color(), 1.0F - burst);
            }
        }
    }

    private static float overshoot(float value) {
        float shifted = value - 1.0F;
        return 1.0F + 2.4F * shifted * shifted * shifted + 1.4F * shifted * shifted;
    }

    /** Il bersaglio del portale: un cerchio rivolto verso chi guarda e uno ai piedi. */
    public static void reticle(RenderLevelStageEvent event, MultiBufferSource.BufferSource buffers, Entity entity, float strength) {
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f view = new Matrix4f(event.getPoseStack().last().pose());
        Vec3 position = entity.getPosition(event.getPartialTick());
        float time = entity.tickCount + event.getPartialTick();
        float size = Math.max(entity.getBbWidth(), entity.getBbHeight()) * (0.62F + 0.5F * (1.0F - strength)) + 0.25F;
        Vec3 center = position.add(0.0, entity.getBbHeight() * 0.5, 0.0);
        Vec3 toward = camera.subtract(center).normalize();
        Matrix4f plane = facing(at(view, camera, center.add(toward.scale(entity.getBbWidth() * 0.7))), toward);
        VertexConsumer glow = EffectTypes.glow(buffers);
        for (int i = 0; i < 4; i++) {
            Matrix4f corner = new Matrix4f(plane).rotateY(time * 0.05F + i * Mth.HALF_PI);
            for (int j = 0; j < 6; j++) {
                float from = -0.5F + j / 6.0F;
                Vec3 start = new Vec3(Math.cos(from) * size, 0.0, Math.sin(from) * size);
                Vec3 end = new Vec3(Math.cos(from + 1.0F / 6.0F) * size, 0.0, Math.sin(from + 1.0F / 6.0F) * size);
                thread(glow, corner, start, end, 0.035F, 0xFFB040, strength);
            }
        }
        EffectTypes.ring(glow, plane, 0.0F, size * 0.86F, 0.02F, 0xFFE0A0, 0.7F * strength);
        mandala(buffers, new Matrix4f(at(view, camera, position)).translate(0.0F, 0.06F, 0.0F), entity.getBbWidth() * 1.1F + 0.35F, time, ORANGE, 0.75F * strength);
        buffers.endBatch();
    }

    /** Un cerchio magico: due disegni che ruotano in versi opposti, un bordo vivo e le scintille che ne escono. */
    static void mandala(MultiBufferSource buffers, Matrix4f plane, float size, float time, int color, float alpha) {
        quad(EffectTypes.sheet(buffers, MANDALA), plane, size, time * 0.06F, color, alpha);
        quad(EffectTypes.sheet(buffers, SEAL), new Matrix4f(plane).translate(0.0F, 0.04F * size, 0.0F), size * 0.62F, -time * 0.09F, PALE, alpha * 0.9F);
        VertexConsumer glow = EffectTypes.glow(buffers);
        EffectTypes.ring(glow, plane, 0.0F, size * 0.97F, size * 0.05F, color, 0.8F * alpha);
        EffectTypes.disc(glow, plane, 0.0F, size * 0.9F, color, 0.16F * alpha);
        for (int i = 0; i < 10; i++) {
            // Scintille tangenti al bordo, come trucioli di una mola
            float angle = time * 0.11F + i * 2.39996F;
            float run = (time * 0.09F + i * 0.37F) % 1.0F;
            float x = Mth.cos(angle) * size;
            float z = Mth.sin(angle) * size;
            float tangentX = -Mth.sin(angle) * size * (0.12F + 0.3F * run);
            float tangentZ = Mth.cos(angle) * size * (0.12F + 0.3F * run);
            streak(glow, plane, x * (1.0F + 0.12F * run), 0.0F, z * (1.0F + 0.12F * run), tangentX, 0.0F, tangentZ, 0.018F * size, PALE, alpha * (1.0F - run));
        }
    }

    static void streak(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float dx, float dy, float dz,
                               float width, int color, float alpha) {
        EffectTypes.vertex(consumer, matrix, x, y - width, z, color, alpha);
        EffectTypes.vertex(consumer, matrix, x, y + width, z, color, alpha);
        EffectTypes.vertex(consumer, matrix, x + dx, y + dy + width, z + dz, color, 0.0F);
        EffectTypes.vertex(consumer, matrix, x + dx, y + dy - width, z + dz, color, 0.0F);
        EffectTypes.vertex(consumer, matrix, x - width, y, z - width, color, alpha);
        EffectTypes.vertex(consumer, matrix, x + width, y, z + width, color, alpha);
        EffectTypes.vertex(consumer, matrix, x + dx + width, y + dy, z + dz + width, color, 0.0F);
        EffectTypes.vertex(consumer, matrix, x + dx - width, y + dy, z + dz - width, color, 0.0F);
    }

    // ------------------------------------------------------------ Doctor Strange

    static void timeRings(MultiBufferSource buffers, Matrix4f body, float strength, float time) {
        if (strength <= 0.0F) {
            return;
        }
        // I bracciali verdi attorno agli avambracci e l'Occhio aperto sul petto
        for (int i = 0; i < 4; i++) {
            Matrix4f ring = new Matrix4f(body).translate(0.0F, 1.12F + 0.05F * i, 0.0F).rotateY(time * 0.04F * (i % 2 == 0 ? 1 : -1)).rotateX(0.35F * Mth.sin(time * 0.05F + i));
            quad(EffectTypes.sheet(buffers, CLOCK), ring, (0.75F + 0.22F * i) * strength, time * 0.05F * (i % 2 == 0 ? 1 : -1), 0x45FF7A, 0.85F * strength);
        }
        EffectTypes.disc(EffectTypes.glow(buffers), new Matrix4f(body).translate(0.0F, 1.2F, 0.0F).rotateX(1.57F), 0.0F, 0.5F * strength, 0x9CFFB8, 0.7F * strength);
    }

    /** Una bolla verde percorsa da quadranti di orologio che girano a scatti. */
    private static void timeField(MultiBufferSource buffers, Matrix4f matrix, EffectPacket packet, float age, float left) {
        float grow = 1.0F - (float) Math.pow(1.0F - Math.min(1.0F, age / 18.0F), 3.0);
        float alpha = Math.min(1.0F, left / 16.0F);
        float radius = packet.size() * grow;
        float tick = Mth.floor(age / 10.0F) + HeroMotion.smooth(Math.min(1.0F, (age % 10.0F) / 3.0F));
        Matrix4f floor = new Matrix4f(matrix).translate(0.0F, -0.93F, 0.0F);
        quad(EffectTypes.sheet(buffers, CLOCK), floor, radius, -tick * 0.26F, packet.color(), 0.65F * alpha);
        quad(EffectTypes.sheet(buffers, CLOCK), new Matrix4f(floor).translate(0.0F, 0.02F, 0.0F), radius * 0.55F, tick * 0.52F, 0xB8FFC8, 0.8F * alpha);
        quad(EffectTypes.sheet(buffers, SEAL), new Matrix4f(floor).translate(0.0F, 0.04F, 0.0F), radius * 0.25F, -tick * 0.8F, packet.color(), 0.9F * alpha);
        VertexConsumer glow = EffectTypes.glow(buffers);
        for (int i = 0; i < 5; i++) {
            Matrix4f great = new Matrix4f(matrix).rotateY(age * 0.008F + i * 0.63F).rotateX(Mth.HALF_PI);
            EffectTypes.ring(glow, great, 0.0F, radius, 0.14F, packet.color(), 0.4F * alpha);
        }
        for (int i = 1; i < 4; i++) {
            float height = radius * i / 4.0F;
            EffectTypes.ring(glow, matrix, height, Mth.sqrt(radius * radius - height * height), 0.1F, packet.color(), 0.3F * alpha);
        }
        for (int i = 0; i < 3; i++) {
            Matrix4f dial = new Matrix4f(matrix).translate(0.0F, 2.6F + i * 1.5F, 0.0F).rotateZ(0.25F * Mth.sin(age * 0.03F + i));
            quad(EffectTypes.sheet(buffers, CLOCK), dial, (4.2F - i) * grow, tick * 0.35F * (i % 2 == 0 ? 1 : -1), packet.color(), 0.6F * alpha);
        }
    }

    /** Le copie: lo stesso Strange, disegnato di nuovo tutt'attorno con le stesse mosse. */
    private static void clones(RenderLevelStageEvent event, Effect effect, MultiBufferSource buffers, Vec3 camera, float partialTick) {
        if (drawingClones || !(effect.level.getEntity(effect.packet.entityId()) instanceof AbstractClientPlayer player)) {
            return;
        }
        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        float age = effect.age + partialTick;
        float left = effect.packet.duration() - age;
        // Appena evocate si allargano dal centro; alla fine si dissolvono in un lampo
        if (left < 4.0F) {
            return;
        }
        float spread = HeroMotion.smooth(Math.min(1.0F, age / 7.0F));
        int seat = (int) effect.packet.direction().x;
        Vec3 real = player.getPosition(partialTick);
        PoseStack poseStack = event.getPoseStack();
        drawingClones = true;
        try {
            for (int index = 0; index <= Illusions.CENTER; index++) {
                Vec3 spot = index == seat ? real : real.lerp(Illusions.place(effect.level, real, seat, index, player.onGround()), spread);
                poseStack.pushPose();
                poseStack.translate(spot.x - camera.x, spot.y - camera.y, spot.z - camera.z);
                if (index != seat) {
                    int light = LevelRenderer.getLightColor(effect.level, BlockPos.containing(spot.add(0.0, 1.0, 0.0)));
                    dispatcher.getRenderer(player).render(player, player.getViewYRot(partialTick), partialTick, poseStack, buffers, light);
                }
                Matrix4f feet = new Matrix4f(poseStack.last().pose()).translate(0.0F, 0.04F, 0.0F);
                quad(EffectTypes.sheet(buffers, SEAL), feet, 0.7F * spread, age * 0.08F, ORANGE, 0.8F * Math.min(1.0F, left / 12.0F));
                poseStack.popPose();
            }
        } finally {
            drawingClones = false;
        }
    }

    /** Quanto dista ogni proiezione visibile dal vero giocatore. */
    private static List<Vec3> projections(Player player, float partialTick) {
        for (Effect effect : EFFECTS) {
            if (effect.packet.kind() == EffectKind.CLONES && effect.packet.entityId() == player.getId() && effect.age > 6) {
                int seat = (int) effect.packet.direction().x;
                Vec3 real = player.getPosition(partialTick);
                return IntStream.rangeClosed(0, Illusions.CENTER).filter(index -> index != seat)
                        .mapToObj(index -> Illusions.place(effect.level, real, seat, index, player.onGround()).subtract(real)).toList();
            }
        }
        return List.of();
    }

    /** Le proiezioni si spengono tutte insieme, in uno sbuffo di scintille. */
    private static void vanish(Effect effect) {
        if (effect.age != effect.packet.duration() - 4 || !(effect.level.getEntity(effect.packet.entityId()) instanceof Player player)) {
            return;
        }
        for (int index = 0; index <= Illusions.CENTER; index++) {
            Vec3 spot = Illusions.place(effect.level, player.position(), (int) effect.packet.direction().x, index, player.onGround());
            for (int j = 0; j < 14; j++) {
                effect.level.addParticle(ParticleTypes.FLAME, spot.x, spot.y + effect.level.random.nextDouble() * 1.8, spot.z,
                        effect.level.random.nextGaussian() * 0.06, 0.03, effect.level.random.nextGaussian() * 0.06);
            }
        }
    }

    private static void embers(Effect effect) {
        Entity entity = effect.level.getEntity(effect.packet.entityId());
        if (entity == null) {
            return;
        }
        for (int whip = 0; whip < 2; whip++) {
            Vec3 tip = whipPoint(effect.packet.size(), effect.age, whip, 0.6F + 0.4F * effect.level.random.nextFloat());
            effect.level.addParticle(ParticleTypes.FLAME, entity.getX() + tip.x, entity.getY() + tip.y, entity.getZ() + tip.z, tip.z * 0.02, 0.03, -tip.x * 0.02);
            effect.level.addParticle(ParticleTypes.SMOKE, entity.getX() + tip.x, entity.getY() + tip.y, entity.getZ() + tip.z, 0.0, 0.05, 0.0);
        }
    }

    /** Un punto della frusta: {@code along} va da 0, la mano, a 1, la punta che resta indietro. */
    private static Vec3 whipPoint(float reach, float age, int whip, float along) {
        float open = Math.min(1.0F, age / 8.0F);
        float angle = age * 0.42F * (whip == 0 ? 1.0F : -1.0F) + whip * Mth.PI - along * 1.5F * (whip == 0 ? 1.0F : -1.0F);
        float radius = 0.4F + reach * open * along;
        float height = 1.15F + 0.75F * along * Mth.sin(age * 0.31F + whip * 2.0F + along * 5.0F);
        return new Vec3(Mth.cos(angle) * radius, height, Mth.sin(angle) * radius);
    }

    /** Due fruste incandescenti: un'anima chiara e un alone arancione. */
    private static void whips(MultiBufferSource buffers, Matrix4f matrix, EffectPacket packet, float age, float left) {
        VertexConsumer glow = EffectTypes.glow(buffers);
        float alpha = Math.min(1.0F, left / 8.0F);
        for (int whip = 0; whip < 2; whip++) {
            Vec3 previous = whipPoint(packet.size(), age, whip, 0.0F);
            for (int i = 1; i <= 26; i++) {
                float along = i / 26.0F;
                Vec3 next = whipPoint(packet.size(), age, whip, along);
                float width = 0.11F * (1.0F - 0.75F * along);
                thread(glow, matrix, previous, next, width * 2.2F, packet.color(), 0.55F * alpha);
                thread(glow, matrix, previous, next, width, 0xFFE2A0, alpha);
                previous = next;
            }
        }
        EffectTypes.disc(glow, new Matrix4f(matrix).translate(0.0F, 0.06F, 0.0F), 0.0F, packet.size() * 0.75F, packet.color(), 0.22F * alpha);
        mandala(buffers, new Matrix4f(matrix).translate(0.0F, 0.08F, 0.0F), 2.2F, age * 1.6F, packet.color(), 0.8F * alpha);
    }

    /** Farfalle che si sparpagliano: due ali di quattro triangoli ciascuna, che sbattono ognuna a modo suo. */
    private static void butterflies(MultiBufferSource buffers, Matrix4f matrix, EffectPacket packet, float age, float left) {
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        VertexConsumer glow = EffectTypes.glow(buffers);
        int count = Math.round(10 + packet.size() * 14);
        float alpha = Math.min(1.0F, left / 24.0F);
        Vec3 drift = packet.direction().lengthSqr() < 1.0E-4 ? Vec3.ZERO : packet.direction().normalize().scale(packet.size() * 1.4 * (1.0 - Math.exp(-age * 0.03)));
        for (int i = 0; i < count; i++) {
            float seed = i * 2.39996F;
            float spread = packet.size() * (0.25F + 0.75F * ((i * 13) % 17) / 17.0F) * (1.0F - (float) Math.exp(-age * 0.05F));
            float path = seed + age * 0.035F * (i % 2 == 0 ? 1 : -1);
            float x = (float) drift.x + Mth.cos(path) * spread + 0.25F * Mth.sin(age * 0.13F + i);
            float y = (float) drift.y + 0.35F * Mth.sin(age * 0.11F + seed * 3.0F) + (((i * 7) % 11) / 11.0F - 0.3F) * spread + age * 0.008F;
            float z = (float) drift.z + Mth.sin(path) * spread + 0.25F * Mth.cos(age * 0.17F + i * 2.0F);
            float flap = 0.95F * Mth.sin(age * (0.75F + 0.03F * (i % 9)) + seed);
            float size = 0.075F + 0.03F * (i % 4);
            Matrix4f body = new Matrix4f(matrix).translate(x, y, z).rotateY(-path + (i % 2 == 0 ? 0.0F : Mth.PI)).rotateX(0.35F);
            int color = i % 5 == 0 ? 0x7CC8FF : i % 3 == 0 ? 0x6A5CF0 : 0x2E86E8;
            for (int side = -1; side <= 1; side += 2) {
                Matrix4f wing = new Matrix4f(body).rotateZ(side * (0.35F + flap * 0.8F));
                wing(veil, wing, size * side, size, color, 0.9F * alpha);
                wing(glow, wing, size * side * 1.12F, size * 1.12F, packet.color(), 0.16F * alpha);
            }
        }
    }

    private static void wing(VertexConsumer consumer, Matrix4f matrix, float side, float size, int color, float alpha) {
        EffectTypes.vertex(consumer, matrix, 0.0F, 0.0F, -size * 0.15F, 0x10152A, alpha);
        EffectTypes.vertex(consumer, matrix, side * 0.55F, 0.0F, -size * 0.95F, color, alpha);
        EffectTypes.vertex(consumer, matrix, side * 1.15F, 0.0F, -size * 0.7F, color, alpha);
        EffectTypes.vertex(consumer, matrix, side * 0.85F, 0.0F, size * 0.05F, 0xBFE6FF, alpha);
        EffectTypes.vertex(consumer, matrix, 0.0F, 0.0F, -size * 0.1F, 0x10152A, alpha);
        EffectTypes.vertex(consumer, matrix, side * 0.85F, 0.0F, size * 0.05F, color, alpha);
        EffectTypes.vertex(consumer, matrix, side * 0.6F, 0.0F, size * 0.85F, color, alpha);
        EffectTypes.vertex(consumer, matrix, 0.0F, 0.0F, size * 0.45F, 0x10152A, alpha);
    }

    private static void leaves(Effect effect) {
        Vec3 center = Spells.windAt(effect.level, effect.packet.position(), effect.packet.direction(), effect.age);
        BlockState ground = effect.level.getBlockState(BlockPos.containing(center.add(0.0, -0.3, 0.0)));
        RandomSource random = effect.level.random;
        for (int i = 0; i < 6; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double height = random.nextDouble() * 6.0;
            double radius = 0.8 + height * 0.45;
            Vec3 spot = center.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
            Vec3 spin = new Vec3(-Math.sin(angle), 0.35, Math.cos(angle)).scale(0.35);
            effect.level.addParticle(ParticleTypes.CLOUD, spot.x, spot.y, spot.z, spin.x, spin.y, spin.z);
            if (!ground.isAir()) {
                effect.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), spot.x, spot.y, spot.z, spin.x * 9.0, 3.0, spin.z * 9.0);
            }
        }
    }

    /** L'imbuto d'aria: nastri a spirale che si allargano verso l'alto. */
    private static void whirlwind(Effect effect, MultiBufferSource buffers, Matrix4f view, Vec3 camera, float age, float left) {
        EffectPacket packet = effect.packet;
        Matrix4f matrix = at(view, camera, Spells.windAt(effect.level, packet.position(), packet.direction(), age));
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        VertexConsumer glow = EffectTypes.glow(buffers);
        float alpha = Math.min(1.0F, Math.min(age / 8.0F, left / 12.0F));
        for (int ribbon = 0; ribbon < 7; ribbon++) {
            Vec3 previous = null;
            for (int i = 0; i <= 30; i++) {
                float along = i / 30.0F;
                float height = along * 7.0F;
                float radius = (0.5F + packet.size() * 0.85F * along) * (1.0F + 0.08F * Mth.sin(age * 0.4F + ribbon));
                float angle = -age * 0.55F + ribbon * Mth.TWO_PI / 7.0F + along * 5.5F;
                float sway = 0.6F * along * Mth.sin(age * 0.09F + along * 2.0F);
                Vec3 next = new Vec3(Mth.cos(angle) * radius + sway, height, Mth.sin(angle) * radius);
                if (previous != null) {
                    float strength = alpha * Mth.sin(along * Mth.PI * 0.92F + 0.12F);
                    thread(veil, matrix, previous, next, 0.09F + 0.2F * along, packet.color(), 0.3F * strength);
                    thread(glow, matrix, previous, next, 0.03F, 0xFFFFFF, 0.5F * strength);
                }
                previous = next;
            }
        }
        mandala(buffers, new Matrix4f(matrix).translate(0.0F, 0.08F, 0.0F), 1.8F, age * 2.0F, 0xFFB050, 0.7F * alpha);
    }

    /** Lastre di vetro sfaccettate che orbitano attorno al corpo, con i riflessi che le attraversano. */
    private static void mirror(MultiBufferSource buffers, Matrix4f matrix, Entity entity, EffectPacket packet, float age, float left) {
        if (entity == null) {
            return;
        }
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        VertexConsumer glow = EffectTypes.glow(buffers);
        float open = overshoot(Math.min(1.0F, age / 9.0F));
        float alpha = Math.min(1.0F, left / 10.0F);
        boolean ownEyes = entity == Minecraft.getInstance().getCameraEntity() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        for (int row = 0; row < 3; row++) {
            int count = row == 1 ? 9 : 7;
            for (int i = 0; i < count; i++) {
                float angle = Mth.TWO_PI * i / count + row * 0.4F + age * 0.02F * (row % 2 == 0 ? 1 : -1);
                Matrix4f shard = new Matrix4f(matrix).translate(0.0F, 0.35F + row * 0.75F, 0.0F).rotateY(angle).translate(0.0F, 0.0F, packet.size() * open)
                        .rotateX(0.28F * (1 - row) + 0.08F * Mth.sin(age * 0.07F + i)).rotateZ(0.5F * Mth.sin(i * 2.3F + row));
                float width = (0.24F + 0.1F * (i % 3)) * open;
                float height = (0.34F + 0.09F * ((i + row) % 3)) * open;
                float shine = Math.max(0.0F, Mth.sin(age * 0.12F + angle * 2.0F + row));
                float body = (ownEyes ? 0.1F : 0.26F) * alpha;
                EffectTypes.vertex(veil, shard, -width, -height * 0.3F, 0.0F, packet.color(), body);
                EffectTypes.vertex(veil, shard, -width * 0.2F, -height, 0.0F, 0x7FA8D8, body);
                EffectTypes.vertex(veil, shard, width, -height * 0.2F, 0.0F, packet.color(), body + 0.3F * shine * alpha);
                EffectTypes.vertex(veil, shard, width * 0.1F, height, 0.0F, 0xFFFFFF, body + 0.45F * shine * alpha);
                Vec3[] rim = {new Vec3(-width, -height * 0.3F, 0.0), new Vec3(-width * 0.2F, -height, 0.0), new Vec3(width, -height * 0.2F, 0.0), new Vec3(width * 0.1F, height, 0.0)};
                for (int edge = 0; edge < rim.length; edge++) {
                    thread(glow, shard, rim[edge], rim[(edge + 1) % rim.length], 0.008F, 0xE8F8FF, (ownEyes ? 0.35F : 0.8F) * alpha);
                }
            }
        }
    }

    /** Fasce rosse che girano attorno alla vittima e si stringono, legate da tentacoli. */
    private static void bands(MultiBufferSource buffers, Matrix4f matrix, Entity entity, float age, float left) {
        if (entity == null) {
            return;
        }
        float squeeze = 1.0F - HeroMotion.smooth(Math.min(1.0F, age / 12.0F)) * 0.42F;
        float alpha = Math.min(1.0F, left / 10.0F);
        float radius = (entity.getBbWidth() * 0.75F + 0.3F) * (0.55F + squeeze);
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        VertexConsumer glow = EffectTypes.glow(buffers);
        for (int i = 0; i < 5; i++) {
            Matrix4f band = new Matrix4f(matrix).translate(0.0F, entity.getBbHeight() * (0.15F + 0.18F * i), 0.0F)
                    .rotateY(age * 0.05F * (i % 2 == 0 ? 1 : -1)).rotateX(0.42F * Mth.sin(i * 1.9F + age * 0.04F)).rotateZ(0.35F * Mth.cos(i * 2.3F));
            hoop(veil, band, radius, 0.09F, 0xA80F1C, 0.95F * alpha);
            EffectTypes.ring(glow, band, 0.0F, radius * 1.01F, 0.07F, 0xFF4040, 0.75F * alpha);
        }
        EffectTypes.disc(glow, new Matrix4f(matrix).translate(0.0F, 0.05F, 0.0F), 0.0F, radius * 1.9F, 0xE01828, 0.5F * alpha);
    }

    /** Fascia verticale chiusa ad anello, larga {@code height}. */
    private static void hoop(VertexConsumer consumer, Matrix4f matrix, float radius, float height, int color, float alpha) {
        int sides = 20;
        for (int i = 0; i < sides; i++) {
            float from = Mth.TWO_PI * i / sides;
            float to = Mth.TWO_PI * (i + 1) / sides;
            EffectTypes.vertex(consumer, matrix, Mth.cos(from) * radius, -height, Mth.sin(from) * radius, color, alpha);
            EffectTypes.vertex(consumer, matrix, Mth.cos(to) * radius, -height, Mth.sin(to) * radius, color, alpha);
            EffectTypes.vertex(consumer, matrix, Mth.cos(to) * radius, height, Mth.sin(to) * radius, color, alpha);
            EffectTypes.vertex(consumer, matrix, Mth.cos(from) * radius, height, Mth.sin(from) * radius, color, alpha);
        }
    }

    // ------------------------------------------------------------ Spider-Man

    private static void cocoon(MultiBufferSource buffers, Matrix4f matrix, Entity entity, float left) {
        if (entity == null) {
            return;
        }
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        float alpha = Math.min(1.0F, left / 8.0F);
        float radius = entity.getBbWidth() * 0.66F + 0.06F;
        for (int i = 0; i < 11; i++) {
            float height = entity.getBbHeight() * (0.06F + 0.085F * i);
            Matrix4f loop = new Matrix4f(matrix).translate(0.0F, height, 0.0F).rotateY(i * 1.7F)
                    .rotateX(0.38F * Mth.sin(i * 2.1F)).rotateZ(0.38F * Mth.cos(i * 1.3F));
            hoop(veil, loop, radius * (1.0F - 0.03F * (i % 3)), 0.016F + 0.012F * (i % 3), 0xF2F6FA, 0.92F * alpha);
        }
    }

    /** La granata di ragnatela: raggi e anelli che si aprono di scatto. */
    private static void net(MultiBufferSource buffers, Matrix4f matrix, float size, float age, float left) {
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        float open = overshoot(Math.min(1.0F, age / 6.0F)) * size;
        float alpha = Math.min(1.0F, left / 12.0F);
        for (int spoke = 0; spoke < 14; spoke++) {
            float angle = Mth.TWO_PI * spoke / 14.0F;
            float next = Mth.TWO_PI * (spoke + 1) / 14.0F;
            Vec3 tip = new Vec3(Math.cos(angle) * open, 0.35 * Math.sin(spoke * 2.4), Math.sin(angle) * open);
            Vec3 nextTip = new Vec3(Math.cos(next) * open, 0.35 * Math.sin((spoke + 1) % 14 * 2.4), Math.sin(next) * open);
            thread(veil, matrix, Vec3.ZERO, tip, alpha);
            for (int ring = 1; ring <= 5; ring++) {
                thread(veil, matrix, tip.scale(ring / 5.0), nextTip.scale(ring / 5.0), alpha * 0.9F);
            }
        }
    }

    private static void thread(VertexConsumer consumer, Matrix4f matrix, Vec3 from, Vec3 to, float alpha) {
        thread(consumer, matrix, from, to, 0.022F, 0xF2F6FA, alpha);
    }

    /** Un filo: due strisce incrociate, visibili da ogni lato. */
    private static void thread(VertexConsumer consumer, Matrix4f matrix, Vec3 from, Vec3 to, float width, int color, float alpha) {
        for (int turn = 0; turn < 2; turn++) {
            float dy = turn == 0 ? width : 0.0F;
            float dx = turn == 0 ? 0.0F : width;
            EffectTypes.vertex(consumer, matrix, (float) from.x - dx, (float) from.y - dy, (float) from.z - dx, color, alpha);
            EffectTypes.vertex(consumer, matrix, (float) from.x + dx, (float) from.y + dy, (float) from.z + dx, color, alpha);
            EffectTypes.vertex(consumer, matrix, (float) to.x + dx, (float) to.y + dy, (float) to.z + dx, color, alpha);
            EffectTypes.vertex(consumer, matrix, (float) to.x - dx, (float) to.y - dy, (float) to.z - dx, color, alpha);
        }
    }

    /** Le onde a zig-zag attorno alla testa, come nei fumetti. */
    private static void spiderSense(MultiBufferSource buffers, Matrix4f matrix, Entity entity, float age, float left) {
        if (entity == null) {
            return;
        }
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        Matrix4f head = new Matrix4f(matrix).translate(0.0F, entity.getBbHeight() * 0.92F, 0.0F);
        float alpha = Math.min(1.0F, left / 10.0F);
        for (int ray = 0; ray < 12; ray++) {
            float angle = Mth.TWO_PI * ray / 12.0F;
            float lift = 0.35F + 0.3F * (ray % 3);
            float previousRadius = 0.42F;
            float previousTwist = 0.0F;
            for (int step = 1; step <= 5; step++) {
                float radius = 0.42F + step * 0.11F * (0.8F + 0.2F * Mth.sin(age * 0.9F));
                float twist = (step % 2 == 0 ? 0.12F : -0.12F) * Mth.cos(age * 1.3F + ray);
                Vec3 from = new Vec3(Math.cos(angle + previousTwist) * previousRadius, lift * (previousRadius - 0.3F), Math.sin(angle + previousTwist) * previousRadius);
                Vec3 to = new Vec3(Math.cos(angle + twist) * radius, lift * (radius - 0.3F), Math.sin(angle + twist) * radius);
                thread(veil, head, from, to, 0.014F, ray % 2 == 0 ? 0xFFFFFF : 0xFF4A55, alpha);
                previousRadius = radius;
                previousTwist = twist;
            }
        }
    }

    // ------------------------------------------------------------ Hulk

    /** L'aria compressa: anelli che avanzano e si allargano uno dietro l'altro. */
    private static void shockRings(MultiBufferSource buffers, Matrix4f plane, EffectPacket packet, float age) {
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        VertexConsumer glow = EffectTypes.glow(buffers);
        boolean vertical = Math.abs(packet.direction().y) > 0.9;
        for (int i = 0; i < 4; i++) {
            float progress = (age - i * 2.0F) / (packet.duration() - 6.0F);
            if (progress <= 0.0F || progress >= 1.0F) {
                continue;
            }
            float spread = 1.0F - (1.0F - progress) * (1.0F - progress);
            float along = vertical ? 0.1F * i : packet.size() * 1.9F * spread;
            float radius = packet.size() * (vertical ? spread : 0.25F + 0.75F * spread);
            float alpha = (1.0F - progress) * 0.7F;
            EffectTypes.ring(veil, plane, along, radius, radius * 0.16F, packet.color(), alpha);
            EffectTypes.ring(glow, plane, along, radius * 0.98F, radius * 0.05F, 0xFFFFFF, alpha * 0.6F);
        }
    }

    private static void rubble(RenderLevelStageEvent event, Effect effect, MultiBufferSource buffers, Vec3 camera, float partialTick) {
        float age = effect.age + partialTick;
        float shrink = Math.min(1.0F, (effect.packet.duration() - age) / 8.0F);
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        PoseStack poseStack = event.getPoseStack();
        for (Rubble piece : effect.rubble) {
            double height = piece.velocity.y * age - 0.022 * age * age;
            if (height < -1.0) {
                continue;
            }
            Vec3 spot = piece.start.add(piece.velocity.x * age, Math.max(-0.35, height), piece.velocity.z * age);
            poseStack.pushPose();
            poseStack.translate(spot.x - camera.x, spot.y - camera.y, spot.z - camera.z);
            poseStack.mulPose(new Quaternionf().rotateXYZ(piece.spin * age * 0.03F, piece.spin * age * 0.02F, piece.spin * age * 0.025F));
            float size = piece.size * shrink;
            poseStack.scale(size, size, size);
            poseStack.translate(-0.5F, -0.5F, -0.5F);
            blocks.renderSingleBlock(piece.state, poseStack, buffers, LevelRenderer.getLightColor(effect.level, BlockPos.containing(spot.add(0.0, 0.6, 0.0))),
                    OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            poseStack.popPose();
        }
    }
}