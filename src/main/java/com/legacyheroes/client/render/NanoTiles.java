package com.legacyheroes.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;

/**
 * I naniti senza shader propri, per chi gioca con uno shader pack: ogni faccia dell'armatura è divisa in scaglie che arrivano
 * una alla volta, un poco sollevate e accese, e si posano quando il fronte è passato.
 */
final class NanoTiles {
    private static final float TILE = 1.0F / 16.0F;
    private static final float SETTLING = 0.32F;
    private static final float LIFT = 0.05F;

    private NanoTiles() {
    }

    private static float hash(float a, float b, float c) {
        float value = Mth.sin(a * 127.1F + b * 311.7F + c * 74.7F) * 43_758.547F;
        return value - Mth.floor(value);
    }

    static void emit(GeoQuad quad, Matrix4f pose, VertexConsumer buffer, int light, int overlay, float red, float green, float blue, float alpha) {
        GeoVertex[] corners = quad.vertices();
        Vector3f across = new Vector3f(corners[1].position()).sub(corners[0].position());
        Vector3f down = new Vector3f(corners[3].position()).sub(corners[0].position());
        int columns = Mth.clamp(Math.round(across.length() / TILE), 1, 16);
        int rows = Mth.clamp(Math.round(down.length() / TILE), 1, 16);
        Vector3f normal = pose.transformDirection(new Vector3f(quad.normal())).normalize();
        float scale = pose.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F)).length();
        VertexConsumer glow = EffectTypes.glow(EffectTypes.BUFFERS);
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                float left = (float) column / columns;
                float right = (column + 1.0F) / columns;
                float top = (float) row / rows;
                float bottom = (row + 1.0F) / rows;
                Vector3f center = pose.transformPosition(point(corners[0], across, down, (left + right) / 2.0F, (top + bottom) / 2.0F));
                float noise = hash(corners[0].texU() * 64.0F + column, corners[0].texV() * 64.0F + row, columns);
                float age = age(center, scale, noise);
                float settled = Mth.clamp(age / SETTLING, 0.0F, 1.0F);
                if (age > 0.0F) {
                    float shade = 0.35F + 0.65F * settled;
                    float lift = LIFT * (1.0F - settled) * scale;
                    tile(corners, across, down, pose, buffer, normal, lift, left, right, top, bottom, light, overlay, red * shade, green * shade, blue * shade, alpha);
                }
                boolean hologram = NanoShader.isHologram() && age <= 0.0F;
                boolean scout = !NanoShader.isHologram() && age <= 0.0F && age > -0.16F && noise > 0.75F;
                float shine = hologram ? 0.12F + 0.14F * (row % 2) + 0.1F * noise : scout ? 0.8F : age > 0.0F ? (1.0F - settled) * 0.8F : 0.0F;
                if (shine > 0.02F) {
                    float lift = (LIFT * (1.0F - settled) + 0.004F) * scale;
                    for (float[] spot : new float[][]{{left, top}, {right, top}, {right, bottom}, {left, bottom}}) {
                        Vector3f place = pose.transformPosition(point(corners[0], across, down, spot[0], spot[1])).add(new Vector3f(normal).mul(lift));
                        glow.vertex(place.x, place.y, place.z).color(NanoShader.edgeColor() >> 16 & 0xFF, NanoShader.edgeColor() >> 8 & 0xFF, NanoShader.edgeColor() & 0xFF, (int) (shine * 255.0F)).endVertex();
                    }
                }
            }
        }
    }

    /** Da quanto il fronte è passato di qui, in blocchi; negativo se deve ancora arrivare. */
    private static float age(Vector3f center, float scale, float noise) {
        Vector3f offset = new Vector3f(center).sub(NanoShader.origin());
        if (NanoShader.isHologram()) {
            return (NanoShader.front() * 2.1F - offset.dot(NanoShader.up()) / NanoShader.up().lengthSquared()) * 2.0F;
        }
        return NanoShader.front() - offset.length() / scale - noise * 0.3F;
    }

    private static Vector3f point(GeoVertex corner, Vector3f across, Vector3f down, float x, float y) {
        return new Vector3f(corner.position()).add(new Vector3f(across).mul(x)).add(new Vector3f(down).mul(y));
    }

    private static void tile(GeoVertex[] corners, Vector3f across, Vector3f down, Matrix4f pose, VertexConsumer buffer, Vector3f normal, float lift,
                             float left, float right, float top, float bottom, int light, int overlay, float red, float green, float blue, float alpha) {
        for (float[] spot : new float[][]{{left, top}, {right, top}, {right, bottom}, {left, bottom}}) {
            Vector3f place = pose.transformPosition(point(corners[0], across, down, spot[0], spot[1])).add(new Vector3f(normal).mul(lift));
            float u = corners[0].texU() + (corners[1].texU() - corners[0].texU()) * spot[0] + (corners[3].texU() - corners[0].texU()) * spot[1];
            float v = corners[0].texV() + (corners[1].texV() - corners[0].texV()) * spot[0] + (corners[3].texV() - corners[0].texV()) * spot[1];
            buffer.vertex(place.x, place.y, place.z, red, green, blue, alpha, u, v, overlay, light, normal.x, normal.y, normal.z);
        }
    }
}
