package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Anelli di luce che si allargano rasoterra dopo un impatto. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class ShockwaveRenderer {
    private static final int LIFETIME = 12;
    private static final List<Wave> WAVES = new ArrayList<>();

    private static final class Wave {
        private final Vec3 position;
        private final float radius;
        private final int color;
        private int age;

        private Wave(Vec3 position, float radius, int color) {
            this.position = position;
            this.radius = radius;
            this.color = color;
        }
    }

    private ShockwaveRenderer() {
    }

    public static void add(Vec3 position, float radius, int color) {
        WAVES.add(new Wave(position, radius, color));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !Minecraft.getInstance().isPaused()) {
            WAVES.removeIf(wave -> Minecraft.getInstance().level == null || ++wave.age >= LIFETIME);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || WAVES.isEmpty()) {
            return;
        }
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(EffectTypes.VEIL);
        Vec3 camera = event.getCamera().getPosition();
        for (Wave wave : WAVES) {
            float progress = (wave.age + event.getPartialTick()) / LIFETIME;
            float spread = 1.0F - (1.0F - progress) * (1.0F - progress);
            Matrix4f matrix = new Matrix4f(event.getPoseStack().last().pose()).translate((float) (wave.position.x - camera.x),
                    (float) (wave.position.y - camera.y + 0.08), (float) (wave.position.z - camera.z));
            EffectTypes.ring(consumer, matrix, 0.0F, wave.radius * spread, 0.35F, wave.color, 0.7F * (1.0F - progress));
            EffectTypes.disc(consumer, matrix, 0.0F, wave.radius * spread * 0.8F, wave.color, 0.35F * (1.0F - progress));
        }
        buffers.endBatch(EffectTypes.VEIL);
    }
}
