package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Il Bifrost: colonna arcobaleno che turbina, cerchio di rune bruciato a terra e tunnel di luce per chi viaggia. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class BifrostRenderer implements IGuiOverlay {
    private static final ResourceLocation RUNES = LegacyHeroes.id("textures/effect/bifrost_runes.png");
    private static final int RUNES_TICKS = 110;
    private static final int STRIPS = 30;
    private static final float RADIUS = 1.35F;
    private static final float HEIGHT = 200.0F;
    private static final int TUNNEL_IN = 24;
    private static final int TUNNEL_OUT = 18;
    private static final int RAYS = 56;
    private static final List<Beam> BEAMS = new ArrayList<>();
    private static int tunnelAge = TUNNEL_IN + TUNNEL_OUT;

    private static final class Beam {
        private final Level level;
        private final Vec3 position;
        private final int duration;
        private int age;

        private Beam(Level level, Vec3 position, int duration) {
            this.level = level;
            this.position = position;
            this.duration = duration;
        }
    }

    public static void add(Vec3 position, int duration) {
        Level level = Minecraft.getInstance().level;
        if (level != null) {
            BEAMS.add(new Beam(level, position, duration));
            ShockwaveRenderer.add(position, 6.0F, 0xC9A0FF);
        }
    }

    public static void startTunnel() {
        tunnelAge = 0;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || Minecraft.getInstance().isPaused()) {
            return;
        }
        Level current = Minecraft.getInstance().level;
        tunnelAge = Math.min(tunnelAge + 1, TUNNEL_IN + TUNNEL_OUT);
        BEAMS.removeIf(beam -> beam.level != current || ++beam.age >= beam.duration + RUNES_TICKS);
        for (Beam beam : BEAMS) {
            if (beam.age < beam.duration) {
                spawnSparks(beam);
            }
        }
    }

    private static void spawnSparks(Beam beam) {
        RandomSource random = beam.level.random;
        for (int i = 0; i < 6; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            beam.level.addParticle(ParticleTypes.END_ROD, beam.position.x + Math.cos(angle) * RADIUS, beam.position.y + 0.1,
                    beam.position.z + Math.sin(angle) * RADIUS, Math.cos(angle) * 0.12, 0.05 + random.nextDouble() * 0.25, Math.sin(angle) * 0.12);
        }
    }

    private static int rainbow(float hue) {
        return Mth.hsvToRgb(hue - Mth.floor(hue), 0.75F, 1.0F);
    }

    // ------------------------------------------------------------ Nel mondo

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || BEAMS.isEmpty()) {
            return;
        }
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        Vec3 camera = event.getCamera().getPosition();
        for (Beam beam : BEAMS) {
            float age = beam.age + event.getPartialTick();
            Matrix4f matrix = new Matrix4f(event.getPoseStack().last().pose()).translate((float) (beam.position.x - camera.x),
                    (float) (beam.position.y - camera.y), (float) (beam.position.z - camera.z));
            drawRunes(buffers.getBuffer(EffectTypes.textured(RUNES)), matrix, age, beam.duration);
            if (age < beam.duration) {
                float strength = Math.min(1.0F, Math.min(age / 4.0F, (beam.duration - age) / 7.0F));
                // Prima il velo colorato, poi la luce del nucleo
                drawColumn(buffers.getBuffer(EffectTypes.VEIL), matrix, age, strength);
                drawCore(buffers.getBuffer(EffectTypes.GLOW), matrix, age, strength);
            }
        }
        buffers.endBatch(EffectTypes.textured(RUNES));
        buffers.endBatch(EffectTypes.VEIL);
        buffers.endBatch(EffectTypes.GLOW);
    }

    private static void drawColumn(VertexConsumer consumer, Matrix4f matrix, float age, float strength) {
        for (int layer = 0; layer < 2; layer++) {
            float radius = RADIUS * (1.0F - layer * 0.4F) * (0.25F + 0.75F * strength);
            float spin = age * (layer % 2 == 0 ? 0.05F : -0.08F);
            float alpha = (0.62F + layer * 0.1F) * strength;
            for (int i = 0; i < STRIPS; i++) {
                float from = Mth.TWO_PI * i / STRIPS + spin;
                float to = Mth.TWO_PI * (i + 1) / STRIPS + spin;
                int color = rainbow((float) i / STRIPS * 2.0F + age * 0.03F + layer * 0.2F);
                // Fasce di luce che salgono: vicino al suolo più fitte, in alto una sola lunga striscia
                float bottom = 0.0F;
                for (float top : new float[]{1.5F, 3.0F, 5.0F, 8.0F, 13.0F, 22.0F, 40.0F, HEIGHT}) {
                    float low = alpha * (0.6F + 0.4F * Mth.sin(bottom * 1.1F - age * 0.9F + i * 1.7F));
                    float high = top == HEIGHT ? 0.0F : alpha * (0.6F + 0.4F * Mth.sin(top * 1.1F - age * 0.9F + i * 1.7F));
                    EffectTypes.vertex(consumer, matrix, Mth.cos(from) * radius, bottom, Mth.sin(from) * radius, color, low);
                    EffectTypes.vertex(consumer, matrix, Mth.cos(to) * radius, bottom, Mth.sin(to) * radius, color, low);
                    EffectTypes.vertex(consumer, matrix, Mth.cos(to) * radius, top, Mth.sin(to) * radius, color, high);
                    EffectTypes.vertex(consumer, matrix, Mth.cos(from) * radius, top, Mth.sin(from) * radius, color, high);
                    bottom = top;
                }
            }
        }
    }

    private static void drawCore(VertexConsumer consumer, Matrix4f matrix, float age, float strength) {
        EffectTypes.disc(consumer, matrix, 0.05F, RADIUS * 2.6F, 0xFFFFFF, 0.8F * strength);
        for (int i = 0; i < 12; i++) {
            float from = Mth.TWO_PI * i / 12.0F;
            float to = Mth.TWO_PI * (i + 1) / 12.0F;
            float pulse = 0.14F + 0.05F * Mth.sin(age * 1.1F);
            EffectTypes.vertex(consumer, matrix, Mth.cos(from) * pulse, 0.0F, Mth.sin(from) * pulse, 0xFFFFFF, 0.32F * strength);
            EffectTypes.vertex(consumer, matrix, Mth.cos(to) * pulse, 0.0F, Mth.sin(to) * pulse, 0xFFFFFF, 0.32F * strength);
            EffectTypes.vertex(consumer, matrix, Mth.cos(to) * pulse, HEIGHT, Mth.sin(to) * pulse, 0xFFFFFF, 0.0F);
            EffectTypes.vertex(consumer, matrix, Mth.cos(from) * pulse, HEIGHT, Mth.sin(from) * pulse, 0xFFFFFF, 0.0F);
        }
        for (int i = 0; i < 3; i++) {
            float climb = (age * 0.07F + i / 3.0F) % 1.0F;
            EffectTypes.ring(consumer, matrix, climb * 7.0F, RADIUS * 1.25F, 0.12F, rainbow(climb + age * 0.02F), strength * (1.0F - climb));
        }
    }

    /** Appena incise sono bianche e roventi, poi si raffreddano fino a sparire. */
    private static void drawRunes(VertexConsumer consumer, Matrix4f matrix, float age, int duration) {
        float appear = Math.min(1.0F, age / 6.0F);
        float cooling = Mth.clamp((age - duration) / RUNES_TICKS, 0.0F, 1.0F);
        float size = 3.1F * (0.6F + 0.4F * appear);
        int color = Mth.hsvToRgb(Mth.lerp(cooling, 0.11F, 0.02F), Mth.lerp(cooling, 0.25F, 0.95F), 1.0F);
        float alpha = appear * (1.0F - cooling) * (0.85F + 0.15F * Mth.sin(age * 0.6F));
        Matrix4f turned = new Matrix4f(matrix).translate(0.0F, 0.03F, 0.0F).rotateY(age < duration ? age * 0.03F : duration * 0.03F);
        EffectTypes.vertex(consumer, turned, -size, 0.0F, -size, color, alpha, 0.0F, 0.0F);
        EffectTypes.vertex(consumer, turned, -size, 0.0F, size, color, alpha, 0.0F, 1.0F);
        EffectTypes.vertex(consumer, turned, size, 0.0F, size, color, alpha, 1.0F, 1.0F);
        EffectTypes.vertex(consumer, turned, size, 0.0F, -size, color, alpha, 1.0F, 0.0F);
    }

    // ------------------------------------------------------------ Sullo schermo di chi viaggia

    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int width, int height) {
        float age = tunnelAge + partialTick;
        if (tunnelAge >= TUNNEL_IN + TUNNEL_OUT) {
            return;
        }
        float strength = age < TUNNEL_IN ? age / TUNNEL_IN : 1.0F - (age - TUNNEL_IN) / TUNNEL_OUT;
        strength *= strength;
        if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            strength *= 0.4F;
        }
        Matrix4f matrix = graphics.pose().last().pose();
        VertexConsumer consumer = graphics.bufferSource().getBuffer(EffectTypes.GLOW);
        float centerX = width / 2.0F;
        float centerY = height / 2.0F;
        float reach = Mth.sqrt(centerX * centerX + centerY * centerY) * 1.1F;
        for (int i = 0; i < RAYS; i++) {
            float angle = Mth.TWO_PI * i / RAYS + age * 0.01F;
            float next = angle + Mth.TWO_PI / RAYS * (0.35F + 0.6F * Mth.abs(Mth.sin(i * 12.9898F)));
            // Ogni raggio scorre dal centro verso i bordi a velocità diversa
            float run = (age * (0.05F + 0.04F * Mth.abs(Mth.cos(i * 4.7F))) + Mth.abs(Mth.sin(i * 78.2F))) % 1.0F;
            float near = reach * (0.06F + 0.5F * run);
            float far = Math.min(reach, near + reach * (0.35F + 0.4F * run));
            int color = rainbow((float) i / RAYS * 3.0F + age * 0.02F);
            EffectTypes.vertex(consumer, matrix, centerX + Mth.cos(angle) * near, centerY + Mth.sin(angle) * near, 0.0F, color, 0.0F);
            EffectTypes.vertex(consumer, matrix, centerX + Mth.cos(next) * near, centerY + Mth.sin(next) * near, 0.0F, color, 0.0F);
            EffectTypes.vertex(consumer, matrix, centerX + Mth.cos(next) * far, centerY + Mth.sin(next) * far, 0.0F, color, 0.75F * strength);
            EffectTypes.vertex(consumer, matrix, centerX + Mth.cos(angle) * far, centerY + Mth.sin(angle) * far, 0.0F, color, 0.75F * strength);
        }
        graphics.flush();
        // Bagliore bianco nell'istante del passaggio
        int white = Mth.clamp((int) (255.0F * Math.max(0.0F, strength * 1.6F - 0.7F)), 0, 255);
        graphics.fill(0, 0, width, height, white << 24 | 0xFFFFFF);
    }
}
