package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.network.BeamStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Raggi e fulmini luminosi: strisce sempre rivolte verso la telecamera, che svaniscono in pochi tick. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class BeamRenderer {
    private static final List<Beam> BEAMS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static final double SEGMENT_LENGTH = 1.2;
    private static final double JAGGED_OFFSET = 0.35;
    private static final double LAYER_OFFSET = 0.004;
    private static final int[] RAINBOW = {0xFF3030, 0xFF9020, 0xFFE030, 0x30E050, 0x30C0FF, 0x4050FF, 0xB040FF};

    private BeamRenderer() {
    }

    public static void add(BeamStyle style, Vec3 start, Vec3 end) {
        BEAMS.add(new Beam(style, points(style, start, end)));
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        for (int i = 0; i < 10; i++) {
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, end.x, end.y, end.z,
                    RANDOM.nextGaussian() * 0.6, RANDOM.nextGaussian() * 0.6, RANDOM.nextGaussian() * 0.6);
        }
        if (style == BeamStyle.UNIBEAM) {
            level.addParticle(ParticleTypes.EXPLOSION, end.x, end.y, end.z, 0.0, 0.0, 0.0);
        }
    }

    private static List<Vec3> points(BeamStyle style, Vec3 start, Vec3 end) {
        if (!style.jagged) {
            return List.of(start, end);
        }
        int segments = Math.max(2, (int) (start.distanceTo(end) / SEGMENT_LENGTH));
        List<Vec3> points = new ArrayList<>();
        points.add(start);
        for (int i = 1; i < segments; i++) {
            points.add(start.lerp(end, (double) i / segments).add(
                    RANDOM.nextGaussian() * JAGGED_OFFSET,
                    RANDOM.nextGaussian() * JAGGED_OFFSET,
                    RANDOM.nextGaussian() * JAGGED_OFFSET));
        }
        points.add(end);
        return points;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (Minecraft.getInstance().level == null) {
            BEAMS.clear();
        } else if (!Minecraft.getInstance().isPaused()) {
            BEAMS.removeIf(beam -> ++beam.age >= beam.style.lifetime);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || BEAMS.isEmpty()) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(RenderType.lightning());
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        for (Beam beam : BEAMS) {
            float fade = 1.0F - Math.min(1.0F, (beam.age + event.getPartialTick()) / beam.style.lifetime);
            if (beam.style == BeamStyle.BIFROST) {
                rainbow(consumer, poseStack.last().pose(), beam.points.get(0).subtract(camera),
                        beam.points.get(1).subtract(camera), fade);
                continue;
            }
            for (int i = 0; i < beam.points.size() - 1; i++) {
                Vec3 from = beam.points.get(i).subtract(camera);
                Vec3 to = beam.points.get(i + 1).subtract(camera);
                Matrix4f matrix = poseStack.last().pose();
                strip(consumer, matrix, from, to, 0, beam.style.width * 2.4F * fade, beam.style.color, 0.22F * fade);
                strip(consumer, matrix, from, to, 1, beam.style.width * 1.3F * fade, beam.style.color, 0.55F * fade);
                strip(consumer, matrix, from, to, 2, beam.style.width * 0.5F * fade, 0xFFFFFF, 0.95F * fade);
            }
        }
        poseStack.popPose();
        buffers.endBatch(RenderType.lightning());
    }

    /** Il ponte arcobaleno: sette fasce affiancate che si stringono svanendo. */
    private static void rainbow(VertexConsumer consumer, Matrix4f matrix, Vec3 from, Vec3 to, float fade) {
        Vec3 side = to.subtract(from).cross(from.add(to).scale(0.5)).normalize();
        float bandWidth = BeamStyle.BIFROST.width / RAINBOW.length;
        for (int i = 0; i < RAINBOW.length; i++) {
            Vec3 offset = side.scale((i - (RAINBOW.length - 1) / 2.0) * bandWidth * 2.0 * fade);
            strip(consumer, matrix, from.add(offset), to.add(offset), 0, bandWidth * 1.6F * fade, RAINBOW[i], 0.75F * fade);
        }
    }

    private static void strip(VertexConsumer consumer, Matrix4f matrix, Vec3 from, Vec3 to, int layer,
                              float width, int color, float alpha) {
        // La telecamera è nell'origine: il lato è perpendicolare sia al raggio sia allo sguardo
        Vec3 side = to.subtract(from).cross(from.add(to).scale(0.5)).normalize().scale(width);
        Vec3[] corners = {from.add(side), to.add(side), to.subtract(side), from.subtract(side)};
        // Ogni strato è un po' più vicino all'occhio: stessa immagine, ma senza sfarfallio tra piani coincidenti
        for (int i = 0; i < corners.length; i++) {
            corners[i] = corners[i].scale(1.0 - layer * LAYER_OFFSET);
        }
        for (int i = 0; i < 4; i++) {
            vertex(consumer, matrix, corners[i], color, alpha);
        }
        for (int i = 3; i >= 0; i--) {
            vertex(consumer, matrix, corners[i], color, alpha);
        }
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, Vec3 position, int color, float alpha) {
        consumer.vertex(matrix, (float) position.x, (float) position.y, (float) position.z)
                .color((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, (int) (alpha * 255.0F))
                .endVertex();
    }

    private static final class Beam {
        private final BeamStyle style;
        private final List<Vec3> points;
        private int age;

        private Beam(BeamStyle style, List<Vec3> points) {
            this.style = style;
            this.points = points;
        }
    }
}
