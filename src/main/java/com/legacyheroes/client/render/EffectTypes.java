package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.ShaderPacks;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.LinkedHashMap;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.client.model.pipeline.VertexConsumerWrapper;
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

    /** Disegni posati sulle superfici: coprono il blocco senza sfarfallare. */
    private static final Function<ResourceLocation, RenderType> DECAL = Util.memoize(texture ->
            RenderType.create(LegacyHeroes.MOD_ID + ":effect_decal",
                    DefaultVertexFormat.POSITION_COLOR_TEX, VertexFormat.Mode.QUADS, 1024, false, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_TEX_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLayeringState(POLYGON_OFFSET_LAYERING)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)));

    /** Le stesse immagini per gli shader pack, che trattano bene solo i disegni delle entità: gli occhi luminosi e i corpi traslucidi. */
    private static final Function<ResourceLocation, RenderType> PACK_SHEET = Util.memoize(texture ->
            RenderType.create(LegacyHeroes.MOD_ID + ":pack_sheet", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 512, false, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_EYES_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> PACK_DECAL = Util.memoize(texture ->
            RenderType.create(LegacyHeroes.MOD_ID + ":pack_decal", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1024, false, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setLayeringState(POLYGON_OFFSET_LAYERING)
                            .createCompositeState(true)));

    /** Porta l'intensità dentro il colore: sommando la luce il risultato è identico, ma non dipende più dalla trasparenza. */
    private static class Shine extends VertexConsumerWrapper {
        private Shine(VertexConsumer parent) {
            super(parent);
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            parent.color(red * alpha / 255, green * alpha / 255, blue * alpha / 255, 255);
            return this;
        }
    }

    /** Completa i vertici con quello che serve al formato delle entità. */
    private static final class Entity extends VertexConsumerWrapper {
        private Entity(VertexConsumer parent) {
            super(parent);
        }

        @Override
        public void endVertex() {
            parent.overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0.0F, 1.0F, 0.0F).endVertex();
        }
    }

    /** Per chi disegna luci e veli insieme: ognuno ha il suo spazio, così si possono alternare senza che uno chiuda l'altro. */
    public static final MultiBufferSource.BufferSource BUFFERS = MultiBufferSource.immediateWithBuffers(
            Util.make(new LinkedHashMap<>(), fixed -> {
                fixed.put(VEIL, new BufferBuilder(VEIL.bufferSize()));
                fixed.put(GLOW, new BufferBuilder(GLOW.bufferSize()));
            }), new BufferBuilder(2_048));

    private EffectTypes() {
        super("", () -> { }, () -> { });
    }

    /** Luce pura, sommata a ciò che c'è dietro. */
    public static VertexConsumer glow(MultiBufferSource buffers) {
        return new Shine(buffers.getBuffer(GLOW));
    }

    private static ResourceLocation shining(ResourceLocation texture) {
        return texture.withPath(path -> path.replace(".png", "_glow.png"));
    }

    /** Un'immagine luminosa; il tipo cambia se è attivo uno shader pack, quindi va chiesto ogni volta. */
    public static RenderType sheetType(ResourceLocation texture) {
        return (ShaderPacks.active() ? PACK_SHEET : TEXTURED).apply(shining(texture));
    }

    public static VertexConsumer sheet(MultiBufferSource buffers, ResourceLocation texture) {
        VertexConsumer consumer = new Shine(buffers.getBuffer(sheetType(texture)));
        return ShaderPacks.active() ? new Entity(consumer) : consumer;
    }

    /** Un'immagine posata su una superficie, che copre invece di illuminare. */
    public static RenderType decalType(ResourceLocation texture) {
        return (ShaderPacks.active() ? PACK_DECAL : DECAL).apply(texture);
    }

    public static VertexConsumer decal(MultiBufferSource buffers, ResourceLocation texture) {
        VertexConsumer consumer = buffers.getBuffer(decalType(texture));
        return ShaderPacks.active() ? new Entity(consumer) : consumer;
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
