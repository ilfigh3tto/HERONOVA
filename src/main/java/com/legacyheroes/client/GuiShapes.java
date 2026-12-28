package com.legacyheroes.client;

import com.legacyheroes.LegacyHeroes;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Forme rotonde per le interfacce: archi, dischi e immagini che ruotano. */
public final class GuiShapes {
    private GuiShapes() {
    }

    private static void point(BufferBuilder buffer, Matrix4f matrix, float x, float y, int color) {
        buffer.vertex(matrix, x, y, 0.0F).color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, color >>> 24).endVertex();
    }

    /** Settore di corona circolare; angoli in radianti, 0 a destra e in senso orario. */
    public static void arc(GuiGraphics graphics, float centerX, float centerY, float inner, float outer, float from, float to, int innerColor, int outerColor) {
        int steps = Math.max(2, Mth.ceil(Math.abs(to - from) * outer / 5.0F));
        Matrix4f matrix = graphics.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= steps; i++) {
            float angle = Mth.lerp((float) i / steps, from, to);
            float x = Mth.cos(angle);
            float y = Mth.sin(angle);
            point(buffer, matrix, centerX + x * inner, centerY + y * inner, innerColor);
            point(buffer, matrix, centerX + x * outer, centerY + y * outer, outerColor);
        }
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.enableCull();
    }

    public static void ring(GuiGraphics graphics, float centerX, float centerY, float inner, float outer, int color) {
        arc(graphics, centerX, centerY, inner, outer, 0.0F, Mth.TWO_PI, color, color);
    }

    public static void disc(GuiGraphics graphics, float centerX, float centerY, float radius, int centerColor, int rimColor) {
        arc(graphics, centerX, centerY, 0.0F, radius, 0.0F, Mth.TWO_PI, centerColor, rimColor);
    }

    /** Una texture quadrata intera, centrata, girata e colorata; si somma alla luce sotto. */
    public static void turned(GuiGraphics graphics, ResourceLocation texture, float centerX, float centerY, float radius, float angle, int color, float alpha) {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.setShaderColor((color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, alpha);
        graphics.pose().pushPose();
        graphics.pose().translate(centerX, centerY, 0.0F);
        graphics.pose().mulPose(Axis.ZP.rotation(angle));
        graphics.pose().scale(radius / 64.0F, radius / 64.0F, 1.0F);
        graphics.blit(texture, -64, -64, 0.0F, 0.0F, 128, 128, 128, 128);
        graphics.pose().popPose();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
    }

    /** Un cerchio magico completo, con il sigillo che gira al contrario. */
    public static void mandala(GuiGraphics graphics, float centerX, float centerY, float radius, float time, int color, float alpha) {
        turned(graphics, LegacyHeroes.id("textures/effect/mandala_glow.png"), centerX, centerY, radius, time * 0.02F, color, alpha);
        turned(graphics, LegacyHeroes.id("textures/effect/mandala_seal_glow.png"), centerX, centerY, radius * 0.62F, -time * 0.03F, 0xFFE0A0, alpha * 0.8F);
    }
}
