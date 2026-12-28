package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.network.BeamStyle;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Raggi e fulmini di breve durata, disegnati come fasce luminose sempre rivolte verso chi guarda. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class BeamRenderer {
    private static final List<Beam> BEAMS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static final double LAYER_OFFSET = 0.004;
    /** Ogni quanti tick un fulmine cambia forma: è questo che lo fa crepitare. */
    private static final int REFORK_TICKS = 3;

    private record Path(List<Vec3> points, float width) {
    }

    private static final class Beam {
        private final BeamStyle style;
        private final Vec3 start;
        private final Vec3 end;
        private List<Path> paths;
        private int age;

        private Beam(BeamStyle style, Vec3 start, Vec3 end) {
            this.style = style;
            this.start = start;
            this.end = end;
            this.paths = createPaths(style, start, end);
        }
    }

    private BeamRenderer() {
    }

    public static void add(BeamStyle style, Vec3 start, Vec3 end) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        BEAMS.add(new Beam(style, start, end));
        if (style.shape == BeamStyle.Shape.SPARK) {
            return;
        }
        for (int i = 0; i < 10; i++) {
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, end.x, end.y, end.z,
                    RANDOM.nextGaussian() * 0.6, RANDOM.nextGaussian() * 0.6, RANDOM.nextGaussian() * 0.6);
        }
        if (style.shape == BeamStyle.Shape.BOLT) {
            // Il lampo rischiara il cielo, l'onda il terreno
            level.setSkyFlashTime(2);
            ShockwaveRenderer.add(end, 2.6F, style.color);
        } else if (style == BeamStyle.UNIBEAM || style == BeamStyle.MEGA_BEAM) {
            level.addParticle(ParticleTypes.EXPLOSION, end.x, end.y, end.z, 0.0, 0.0, 0.0);
            ShockwaveRenderer.add(end, 2.0F, style.color);
        }
    }

    // ------------------------------------------------------------ Forma

    private static List<Path> createPaths(BeamStyle style, Vec3 start, Vec3 end) {
        return switch (style.shape) {
            case STRAIGHT -> List.of(new Path(List.of(start, end), style.width));
            case SPARK -> List.of(new Path(jagged(start, end, 0.12, 0.07), style.width));
            case ARC -> forked(style, start, end, 0.9, 0.30, 2);
            case BOLT -> forked(style, start, end, 2.2, 0.85, 7);
        };
    }

    private static List<Path> forked(BeamStyle style, Vec3 start, Vec3 end, double segment, double offset, int branches) {
        List<Path> paths = new ArrayList<>();
        List<Vec3> trunk = jagged(start, end, segment, offset);
        paths.add(new Path(trunk, style.width));
        double length = start.distanceTo(end);
        Vec3 direction = end.subtract(start).normalize();
        for (int i = 0; i < branches && trunk.size() > 3; i++) {
            Vec3 root = trunk.get(1 + RANDOM.nextInt(trunk.size() - 2));
            double reach = Math.min(length * 0.35, 1.5 + RANDOM.nextDouble() * length * 0.25);
            Vec3 tip = root.add(direction.add(RANDOM.nextGaussian() * 0.55, RANDOM.nextGaussian() * 0.3, RANDOM.nextGaussian() * 0.55)
                    .normalize().scale(reach));
            paths.add(new Path(jagged(root, tip, segment * 0.6, offset * 0.6), style.width * 0.45F));
        }
        return paths;
    }

    private static List<Vec3> jagged(Vec3 start, Vec3 end, double segment, double offset) {
        int segments = Mth.clamp((int) (start.distanceTo(end) / segment), 2, 40);
        List<Vec3> points = new ArrayList<>();
        points.add(start);
        for (int i = 1; i < segments; i++) {
            points.add(start.lerp(end, (double) i / segments).add(
                    RANDOM.nextGaussian() * offset, RANDOM.nextGaussian() * offset * 0.6, RANDOM.nextGaussian() * offset));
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
            for (Beam beam : BEAMS) {
                if (beam.style.shape != BeamStyle.Shape.STRAIGHT && beam.age % REFORK_TICKS == 0) {
                    beam.paths = createPaths(beam.style, beam.start, beam.end);
                }
            }
        }
    }

    // ------------------------------------------------------------ Disegno

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || BEAMS.isEmpty()) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        // Prima gli aloni colorati, poi i nuclei bianchi: così il colore si vede anche contro il cielo di giorno
        for (int pass = 0; pass < 2; pass++) {
            RenderType type = pass == 0 ? EffectTypes.VEIL : EffectTypes.GLOW;
            drawPass(event, camera, pass == 0 ? buffers.getBuffer(type) : EffectTypes.glow(buffers), pass == 0);
            buffers.endBatch(type);
        }
    }

    private static void drawPass(RenderLevelStageEvent event, Vec3 camera, VertexConsumer consumer, boolean halo) {
        Matrix4f matrix = event.getPoseStack().last().pose();
        for (Beam beam : BEAMS) {
            float age = beam.age + event.getPartialTick();
            float fade = 1.0F - Math.min(1.0F, age / beam.style.lifetime);
            boolean lightning = beam.style.shape != BeamStyle.Shape.STRAIGHT;
            // I fulmini tremolano; i raggi pulsano e si assottigliano
            float brightness = lightning ? 0.55F + 0.45F * Mth.sin(age * 7.0F + beam.end.hashCode()) : 1.0F;
            float alpha = Math.min(1.0F, fade * 1.6F) * (lightning ? Math.max(0.35F, brightness) : 1.0F);
            for (Path path : beam.paths) {
                float width = path.width * (lightning ? 0.6F + 0.4F * fade : fade);
                for (int i = 0; i < path.points.size() - 1; i++) {
                    Vec3 from = path.points.get(i).subtract(camera);
                    Vec3 to = path.points.get(i + 1).subtract(camera);
                    if (halo) {
                        glowStrip(consumer, matrix, from, to, width * 5.5F, beam.style.color, 0.38F * alpha);
                        glowStrip(consumer, matrix, from, to, width * 2.2F, beam.style.color, 0.95F * alpha);
                    } else {
                        glowStrip(consumer, matrix, from, to, width * 3.0F, beam.style.color, 0.30F * alpha);
                        strip(consumer, matrix, from, to, width * 0.5F, 0xFFFFFF, 0.85F * alpha);
                    }
                }
            }
        }
    }

    /** Fascia luminosa al centro e trasparente ai bordi. */
    public static void glowStrip(VertexConsumer consumer, Matrix4f matrix, Vec3 from, Vec3 to, float width, int color, float alpha) {
        Vec3 side = side(from, to).scale(width);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 edge = side.scale(sign);
            vertex(consumer, matrix, from, color, alpha);
            vertex(consumer, matrix, to, color, alpha);
            vertex(consumer, matrix, to.add(edge), color, 0.0F);
            vertex(consumer, matrix, from.add(edge), color, 0.0F);
        }
    }

    /** Come glowStrip, ma con larghezze diverse ai due capi: i pezzi di un fascio continuo combaciano senza scalini. */
    public static void taper(VertexConsumer consumer, Matrix4f matrix, Vec3 from, Vec3 to, float widthFrom, float widthTo, int color, float alpha) {
        Vec3 axis = to.subtract(from);
        Vec3 sideFrom = axis.cross(from).normalize().scale(widthFrom);
        Vec3 sideTo = axis.cross(to).normalize().scale(widthTo);
        for (int sign = -1; sign <= 1; sign += 2) {
            vertex(consumer, matrix, from, color, alpha);
            vertex(consumer, matrix, to, color, alpha);
            vertex(consumer, matrix, to.add(sideTo.scale(sign)), color, 0.0F);
            vertex(consumer, matrix, from.add(sideFrom.scale(sign)), color, 0.0F);
        }
    }

    private static void strip(VertexConsumer consumer, Matrix4f matrix, Vec3 from, Vec3 to, float width, int color, float alpha) {
        Vec3 side = side(from, to).scale(width);
        Vec3 nearFrom = from.scale(1.0 - LAYER_OFFSET);
        Vec3 nearTo = to.scale(1.0 - LAYER_OFFSET);
        vertex(consumer, matrix, nearFrom.add(side), color, alpha);
        vertex(consumer, matrix, nearTo.add(side), color, alpha);
        vertex(consumer, matrix, nearTo.subtract(side), color, alpha);
        vertex(consumer, matrix, nearFrom.subtract(side), color, alpha);
    }

    /** La telecamera è nell'origine: il lato è perpendicolare sia al raggio sia allo sguardo. */
    private static Vec3 side(Vec3 from, Vec3 to) {
        return to.subtract(from).cross(from.add(to).scale(0.5)).normalize();
    }

    private static void vertex(VertexConsumer consumer, Matrix4f matrix, Vec3 position, int color, float alpha) {
        EffectTypes.vertex(consumer, matrix, (float) position.x, (float) position.y, (float) position.z, color, alpha);
    }
}
