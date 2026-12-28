package com.legacyheroes.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** La fiamma dei propulsori: tre coni di luce uno dentro l'altro, con i nodi d'urto dei veri getti supersonici. */
public final class JetRenderer {
    /** Profilo del getto: {distanza dall'ugello, raggio, luminosità}, da 0 a 1. */
    private static final float[][] PROFILE = {
            {0.0F, 0.55F, 1.0F}, {0.08F, 0.85F, 0.95F}, {0.2F, 1.0F, 0.8F}, {0.45F, 0.74F, 0.5F}, {0.75F, 0.38F, 0.2F}, {1.0F, 0.04F, 0.0F}};
    private static final int SIDES = 10;

    public enum Palette {
        REPULSOR(0x1E62FF, 0x58CCFF, 0xEFFFFF),
        FIRE(0xFF4A10, 0xFFA030, 0xFFF3C0);

        private final int outer;
        private final int middle;
        private final int core;

        Palette(int outer, int middle, int core) {
            this.outer = outer;
            this.middle = middle;
            this.core = core;
        }
    }

    private JetRenderer() {
    }

    /**
     * @param matrix origine nell'ugello, con il getto lungo -Y
     * @param power  da 0 (spento) a 1 (massima spinta)
     */
    public static void draw(VertexConsumer consumer, Matrix4f matrix, float power, float radius, float length, float time, Palette palette) {
        if (power <= 0.02F) {
            return;
        }
        float flicker = 1.0F + 0.07F * Mth.sin(time * 2.7F) + 0.05F * Mth.sin(time * 5.3F + radius * 90.0F)
                + 0.04F * Mth.sin(time * 11.0F);
        float reach = length * power * flicker;
        float width = radius * (0.7F + 0.3F * power);
        cone(consumer, matrix, reach, width * 1.25F, palette.outer, 0.30F, time);
        cone(consumer, matrix, reach * 0.74F, width * 0.8F, palette.middle, 0.42F, time);
        cone(consumer, matrix, reach * 0.48F, width * 0.45F, palette.core, 0.85F, time);
        // Nodi d'urto: compaiono solo a piena spinta e scorrono lungo il getto
        for (int i = 0; i < 4; i++) {
            float along = (i + (time * 0.12F) % 1.0F) / 4.0F;
            float strength = Math.max(0.0F, power - 0.45F) * (1.0F - along);
            EffectTypes.disc(consumer, matrix, -reach * 0.8F * along, width * (1.0F - 0.6F * along), palette.core, strength);
        }
        EffectTypes.disc(consumer, matrix, -0.01F, width * 2.4F, palette.middle, 0.55F * power + 0.15F);
        EffectTypes.disc(consumer, matrix, -0.02F, width * 1.1F, palette.core, 0.9F);
    }

    private static void cone(VertexConsumer consumer, Matrix4f matrix, float length, float radius, int color, float alpha, float time) {
        for (int ring = 0; ring < PROFILE.length - 1; ring++) {
            float[] near = PROFILE[ring];
            float[] far = PROFILE[ring + 1];
            // La parte lontana ondeggia: la fiamma sembra viva
            float swayNear = near[0] * near[0] * radius * 0.5F * Mth.sin(time * 1.9F + near[0] * 5.0F);
            float swayFar = far[0] * far[0] * radius * 0.5F * Mth.sin(time * 1.9F + far[0] * 5.0F);
            for (int side = 0; side < SIDES; side++) {
                float from = Mth.TWO_PI * side / SIDES;
                float to = Mth.TWO_PI * (side + 1) / SIDES;
                EffectTypes.vertex(consumer, matrix, Mth.cos(from) * radius * near[1] + swayNear, -length * near[0],
                        Mth.sin(from) * radius * near[1], color, alpha * near[2]);
                EffectTypes.vertex(consumer, matrix, Mth.cos(to) * radius * near[1] + swayNear, -length * near[0],
                        Mth.sin(to) * radius * near[1], color, alpha * near[2]);
                EffectTypes.vertex(consumer, matrix, Mth.cos(to) * radius * far[1] + swayFar, -length * far[0],
                        Mth.sin(to) * radius * far[1], color, alpha * far[2]);
                EffectTypes.vertex(consumer, matrix, Mth.cos(from) * radius * far[1] + swayFar, -length * far[0],
                        Mth.sin(from) * radius * far[1], color, alpha * far[2]);
            }
        }
    }
}
