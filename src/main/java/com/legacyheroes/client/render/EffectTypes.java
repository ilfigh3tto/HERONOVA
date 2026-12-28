package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Tipi di disegno per luce ed energia: si sommano a ciò che c'è dietro e non scrivono la profondità. */
public final class EffectTypes extends RenderStateShard {
    public static final RenderType GLOW = RenderType.create(LegacyHeroes.MOD_ID + ":effect_glow",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 2048, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    /** Come GLOW ma copre lo sfondo: i colori restano saturi anche contro un cielo chiaro. */
    public static final RenderType VEIL = RenderType.create(LegacyHeroes.MOD_ID + ":effect_veil",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 2048, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    private static final Function<ResourceLocation, RenderType> TEXTURED = Util.memoize(texture ->
            RenderType.create(LegacyHeroes.MOD_ID + ":effect_textured",
                    DefaultVertexFormat.POSITION_COLOR_TEX, VertexFormat.Mode.QUADS, 512, false, false,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_TEX_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)));

    private EffectTypes() {
        super("", () -> { }, () -> { });
    }

    public static RenderType textured(ResourceLocation texture) {
        return TEXTURED.apply(texture);
    }

    public static void vertex(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int color, float alpha) {
        consumer.vertex(matrix, x, y, z).color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF,
                Mth.clamp((int) (alpha * 255.0F), 0, 255)).endVertex();
    }

    public static void vertex(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int color, float alpha,
                              float u, float v) {
        consumer.vertex(matrix, x, y, z).color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF,
                Mth.clamp((int) (alpha * 255.0F), 0, 255)).uv(u, v).endVertex();
    }

    /** Disco sul piano XZ che sfuma verso il bordo. */
    public static void disc(VertexConsumer consumer, Matrix4f matrix, float y, float radius, int color, float alpha) {
        int sides = 12;
        for (int i = 0; i < sides; i++) {
            float from = Mth.TWO_PI * i / sides;
            float to = Mth.TWO_PI * (i + 1) / sides;
            vertex(consumer, matrix, 0.0F, y, 0.0F, color, alpha);
            vertex(consumer, matrix, 0.0F, y, 0.0F, color, alpha);
            vertex(consumer, matrix, Mth.cos(from) * radius, y, Mth.sin(from) * radius, color, 0.0F);
            vertex(consumer, matrix, Mth.cos(to) * radius, y, Mth.sin(to) * radius, color, 0.0F);
        }
    }

    /** Anello sul piano XZ, luminoso al centro della fascia. */
    public static void ring(VertexConsumer consumer, Matrix4f matrix, float y, float radius, float thickness, int color, float alpha) {
        int sides = 32;
        for (int i = 0; i < sides; i++) {
            float from = Mth.TWO_PI * i / sides;
            float to = Mth.TWO_PI * (i + 1) / sides;
            for (int side = -1; side <= 1; side += 2) {
                float edge = radius + thickness * side;
                vertex(consumer, matrix, Mth.cos(from) * radius, y, Mth.sin(from) * radius, color, alpha);
                vertex(consumer, matrix, Mth.cos(to) * radius, y, Mth.sin(to) * radius, color, alpha);
                vertex(consumer, matrix, Mth.cos(to) * edge, y, Mth.sin(to) * edge, color, 0.0F);
                vertex(consumer, matrix, Mth.cos(from) * edge, y, Mth.sin(from) * edge, color, 0.0F);
            }
        }
    }
}
