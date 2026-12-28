package com.legacyheroes.client.render;

import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.suit.BodyPart;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;

/**
 * Apre un'armatura alle spalle: ogni sezione viene tagliata in un guscio frontale, che resta fermo, e in piastre posteriori
 * che si sganciano e ruotano sui cardini una fascia dopo l'altra. Il taglio avviene sui vertici, senza shader speciali.
 */
final class ShellOpening {
    private static final float MAX_ANGLE = 1.95F;
    private static final float UNLATCH = 0.045F;
    private static final float LINING = 0.94F;
    private static final float LINING_SHADE = 0.26F;
    private static final int SEAM_COLOR = 0x7FE4FF;

    /** Ingombro di una sezione nel modello a riposo: centro, mezza larghezza, altezza e numero di fasce. */
    private record Section(float center, float half, float bottom, float top, int bands) {
        private static Section of(BodyPart part) {
            // Nel modello caricato la destra di chi indossa l'armatura sta dal lato positivo
            float side = -part.side();
            return switch (part) {
                case HELMET -> new Section(0.0F, 0.28F, 1.5F, 2.0F, 1);
                case TORSO -> new Section(0.0F, 0.28F, 0.75F, 1.5F, 4);
                case LEFT_ARM, RIGHT_ARM -> new Section(side * 0.375F, 0.15F, 0.75F, 1.5F, 4);
                case LEFT_LEG, RIGHT_LEG -> new Section(side * 0.125F, 0.15F, 0.35F, 0.75F, 3);
                default -> new Section(side * 0.125F, 0.16F, 0.0F, 0.35F, 2);
            };
        }
    }

    private record Corner(float x, float y, float z, float u, float v) {
        private Corner mix(Corner other, float amount) {
            return new Corner(Mth.lerp(amount, x, other.x), Mth.lerp(amount, y, other.y), Mth.lerp(amount, z, other.z),
                    Mth.lerp(amount, u, other.u), Mth.lerp(amount, v, other.v));
        }
    }

    private interface Plane {
        float distance(Corner corner);
    }

    /** Come si muove una piastra: per il guscio frontale non cambia nulla. */
    private interface Hinge {
        Vector3f move(float x, float y, float z);
    }

    private final List<Vector3f> seams = new ArrayList<>();
    private Matrix4f pose;
    private VertexConsumer buffer;
    private int light;
    private int overlay;
    private float red;
    private float green;
    private float blue;
    private float alpha;

    /** @param open da 0 (chiusa) a 1; @param lining se disegnare anche l'interno scuro */
    void emit(GeoQuad quad, Matrix4f pose, VertexConsumer buffer, int light, int overlay, float red, float green, float blue, float alpha,
              BodyPart part, float open, boolean lining) {
        this.pose = pose;
        this.buffer = buffer;
        this.light = light;
        this.overlay = overlay;
        this.red = red;
        this.green = green;
        this.blue = blue;
        this.alpha = alpha;
        List<Corner> face = new ArrayList<>(4);
        for (GeoVertex vertex : quad.vertices()) {
            face.add(new Corner(vertex.position().x(), vertex.position().y(), vertex.position().z(), vertex.texU(), vertex.texV()));
        }
        Vector3f normal = new Vector3f(quad.normal());
        Section section = Section.of(part);
        List<Corner> front = clip(face, corner -> -corner.z(), lining ? point -> point : null);
        draw(front, normal, (x, y, z) -> new Vector3f(x, y, z), section, lining);
        List<Corner> back = clip(face, Corner::z, null);
        if (back.isEmpty()) {
            return;
        }
        if (part == BodyPart.HELMET) {
            // La calotta posteriore si solleva come un cofano
            float amount = HeroMotion.smooth(open);
            draw(back, normal, lift(section, amount), section, lining);
            return;
        }
        float height = (section.top() - section.bottom()) / section.bands();
        for (int side = -1; side <= 1; side += 2) {
            int sign = side;
            List<Corner> door = clip(back, corner -> (corner.x() - section.center()) * sign, null);
            for (int band = 0; band < section.bands() && !door.isEmpty(); band++) {
                float low = band == 0 ? -9.0F : section.bottom() + height * band;
                float high = band == section.bands() - 1 ? 9.0F : section.bottom() + height * (band + 1);
                List<Corner> plate = clip(clip(door, corner -> corner.y() - low, null), corner -> high - corner.y(), null);
                // Si aprono dall'alto verso il basso, una dopo l'altra
                float delay = (section.bands() - 1 - band) * 0.11F + (part == BodyPart.TORSO ? 0.0F : 0.1F);
                float amount = HeroMotion.smooth(Mth.clamp((open * (1.0F + 0.45F) - delay) / 0.75F, 0.0F, 1.0F));
                draw(plate, normal, swing(section, side, amount), section, lining);
            }
        }
    }

    private static Hinge swing(Section section, int side, float amount) {
        float hinge = section.center() + side * section.half();
        float angle = MAX_ANGLE * Math.max(0.0F, (amount - 0.15F) / 0.85F);
        float out = UNLATCH * Math.min(1.0F, amount / 0.15F);
        float sin = Mth.sin(angle);
        float cos = Mth.cos(angle);
        return (x, y, z) -> {
            float dx = x - hinge;
            return new Vector3f(hinge + dx * cos + side * z * sin, y, -side * dx * sin + z * cos + out);
        };
    }

    private static Hinge lift(Section section, float amount) {
        float sin = Mth.sin(amount * 1.75F);
        float cos = Mth.cos(amount * 1.75F);
        float top = section.top();
        return (x, y, z) -> {
            float dy = y - top;
            return new Vector3f(x, top + dy * cos + z * sin + 0.03F * amount, -dy * sin + z * cos + 0.03F * amount);
        };
    }

    /** Tiene la parte della faccia dal lato positivo del piano; se richiesto annota il bordo del taglio. */
    private List<Corner> clip(List<Corner> face, Plane plane, java.util.function.UnaryOperator<Corner> seam) {
        List<Corner> result = new ArrayList<>(face.size() + 2);
        List<Corner> cuts = new ArrayList<>(2);
        for (int i = 0; i < face.size(); i++) {
            Corner current = face.get(i);
            Corner next = face.get((i + 1) % face.size());
            float here = plane.distance(current);
            float there = plane.distance(next);
            if (here >= 0.0F) {
                result.add(current);
            }
            if (here >= 0.0F != there >= 0.0F) {
                Corner cut = current.mix(next, here / (here - there));
                result.add(cut);
                cuts.add(cut);
            }
        }
        if (seam != null && cuts.size() == 2) {
            for (Corner cut : cuts) {
                seams.add(pose.transformPosition(new Vector3f(cut.x(), cut.y(), cut.z())));
            }
        }
        return result.size() < 3 ? List.of() : result;
    }

    private void draw(List<Corner> face, Vector3f normal, Hinge hinge, Section section, boolean lining) {
        if (face.isEmpty()) {
            return;
        }
        Vector3f origin = hinge.move(0.0F, 0.0F, 0.0F);
        Vector3f turned = pose.transformDirection(hinge.move(normal.x, normal.y, normal.z).sub(origin)).normalize();
        fan(face, turned, hinge, section, 1.0F, 1.0F);
        if (lining) {
            fan(face, new Vector3f(turned).negate(), hinge, section, LINING, LINING_SHADE);
        }
    }

    private void fan(List<Corner> face, Vector3f normal, Hinge hinge, Section section, float shrink, float shade) {
        for (int i = 1; i < face.size() - 1; i += 2) {
            vertex(face.get(0), normal, hinge, section, shrink, shade);
            vertex(face.get(i), normal, hinge, section, shrink, shade);
            vertex(face.get(i + 1), normal, hinge, section, shrink, shade);
            vertex(face.get(Math.min(i + 2, face.size() - 1)), normal, hinge, section, shrink, shade);
        }
    }

    private void vertex(Corner corner, Vector3f normal, Hinge hinge, Section section, float shrink, float shade) {
        Vector3f moved = hinge.move(section.center() + (corner.x() - section.center()) * shrink, corner.y(), corner.z() * shrink);
        Vector4f point = pose.transform(new Vector4f(moved, 1.0F));
        buffer.vertex(point.x, point.y, point.z, red * shade, green * shade, blue * shade, alpha, corner.u(), corner.v(), overlay, light,
                normal.x, normal.y, normal.z);
    }

    /** Il filo di luce lungo i bordi del guscio aperto. */
    void drawSeams(VertexConsumer glow, float open) {
        float strength = Math.min(1.0F, open * 3.0F);
        Matrix4f identity = new Matrix4f();
        for (int i = 0; i + 1 < seams.size(); i += 2) {
            Vector3f from = seams.get(i);
            Vector3f to = seams.get(i + 1);
            Vector3f across = new Vector3f(to).sub(from);
            if (across.lengthSquared() < 1.0E-6F) {
                continue;
            }
            // Una striscia sempre rivolta verso l'occhio, che sta nell'origine
            across.cross(from).normalize().mul(0.012F);
            EffectTypes.vertex(glow, identity, from.x - across.x, from.y - across.y, from.z - across.z, SEAM_COLOR, 0.0F);
            EffectTypes.vertex(glow, identity, to.x - across.x, to.y - across.y, to.z - across.z, SEAM_COLOR, 0.0F);
            EffectTypes.vertex(glow, identity, to.x, to.y, to.z, SEAM_COLOR, strength);
            EffectTypes.vertex(glow, identity, from.x, from.y, from.z, SEAM_COLOR, strength);
            EffectTypes.vertex(glow, identity, from.x, from.y, from.z, SEAM_COLOR, strength);
            EffectTypes.vertex(glow, identity, to.x, to.y, to.z, SEAM_COLOR, strength);
            EffectTypes.vertex(glow, identity, to.x + across.x, to.y + across.y, to.z + across.z, SEAM_COLOR, 0.0F);
            EffectTypes.vertex(glow, identity, from.x + across.x, from.y + across.y, from.z + across.z, SEAM_COLOR, 0.0F);
        }
        seams.clear();
    }
}
