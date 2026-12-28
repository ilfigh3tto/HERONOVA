package com.legacyheroes.client.anim;

import com.legacyheroes.mark.Mark;
import com.legacyheroes.suit.AssemblyTimeline;
import com.legacyheroes.suit.BodyPart;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Le traiettorie dei pezzi: dove si trova e com'è girata ogni sezione mentre viaggia verso il corpo. */
public final class AssemblyPaths {
    /** Posizione in pianta dei quattro bracci: {avanti, sinistra}. */
    private static final int[][] CORNERS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    public static final int ARMS = CORNERS.length;
    public static final float CORNER_DISTANCE = 1.0F;
    private static final float APPROACH = 0.78F;
    /** Tick in cui un braccio resta sul pezzo ad avvitarlo, e poi quelli per tornare nella botola. */
    private static final int SCREWING_TICKS = 12;
    private static final int RETURN_TICKS = 14;

    /** @param offset distanza dal posto finale; @param rotation rotazione attorno al proprio centro */
    public record Placement(Vector3f offset, Quaternionf rotation, float scale) {
    }

    private AssemblyPaths() {
    }

    public static boolean isSelfPropelled(Mark.Assembly method) {
        return method == Mark.Assembly.IMPLANTS || method == Mark.Assembly.DROP || method == Mark.Assembly.BRACELETS;
    }

    /** Centro della sezione nel sistema del modello: origine al collo, verticale verso il basso, blocchi. */
    static Vector3f modelCenter(BodyPart part, float armSpread) {
        float side = part.side();
        return switch (part) {
            case HELMET -> new Vector3f(0.0F, -0.25F, 0.0F);
            case TORSO -> new Vector3f(0.0F, 0.375F, 0.0F);
            case LEFT_ARM, RIGHT_ARM -> new Vector3f(side * (0.3125F + 0.26F * Mth.sin(armSpread) + 0.06F),
                    0.125F + 0.26F * Mth.cos(armSpread), 0.0F);
            case LEFT_LEG, RIGHT_LEG -> new Vector3f(side * 0.12F, 0.95F, 0.0F);
            default -> new Vector3f(side * 0.12F, 1.32F, 0.0F);
        };
    }

    /** @param progress 0..1 secondo la tabella dei tempi; @param center posto finale, nel mondo ma con origine qualsiasi */
    static Placement place(AssemblyAnimations.Animation animation, BodyPart part, float progress, Vector3f center) {
        float travel = animation.leaving() ? 1.0F - progress : progress;
        if (travel >= 1.0F) {
            return new Placement(new Vector3f(), new Quaternionf(), 1.0F);
        }
        float yaw = animation.yaw();
        return switch (animation.method()) {
            case GANTRY -> carried(part, travel, yaw);
            case DROP -> falling(part, travel);
            case SUITCASE, MANUAL -> unfolding(part, travel, yaw, animation.method() == Mark.Assembly.SUITCASE ? 0.32F : 1.1F);
            case BRACELETS -> part == BodyPart.TORSO ? flying(part, travel, 14.0F, yaw + 180.0F, 22.0F) : unfolding(part, travel, yaw, -0.3F);
            default -> flying(part, travel, 16.0F, yaw + 95.0F + part.ordinal() * 50.0F, 12.0F + part.ordinal() % 3 * 16.0F);
        };
    }

    // ------------------------------------------------------------ In volo

    /** Arriva da lontano roteando, frena a un palmo dal corpo, si allinea e scatta al suo posto. */
    private static Placement flying(BodyPart part, float travel, float distance, float yaw, float elevation) {
        Vec3 direction = Vec3.directionFromRotation(-elevation, yaw);
        float approach = Math.min(1.0F, travel / APPROACH);
        float eased = 1.0F - (1.0F - approach) * (1.0F - approach);
        float snap = Math.max(0.0F, (travel - APPROACH) / (1.0F - APPROACH));
        float remaining = Mth.lerp(eased, distance, 0.55F) * (1.0F - snap * snap * snap);
        // Una curva laterale che si annulla all'arrivo
        Vec3 side = direction.cross(new Vec3(0.0, 1.0, 0.0)).normalize()
                .scale(Mth.sin(approach * Mth.PI) * (part.ordinal() % 2 == 0 ? 2.2 : -2.2));
        Vector3f offset = direction.scale(remaining).add(side).toVector3f();
        float spin = (1.0F - eased) * 9.0F;
        Quaternionf rotation = new Quaternionf().rotateY(spin).rotateX(spin * 0.7F);
        return new Placement(offset, rotation, 1.0F);
    }

    /** I moduli di Veronica cadono dall'orbita a piena velocità. */
    private static Placement falling(BodyPart part, float travel) {
        float remaining = 1.0F - travel;
        float drift = remaining * (part.ordinal() % 2 == 0 ? 3.0F : -3.0F);
        Vector3f offset = new Vector3f(drift, remaining * 34.0F, drift * 0.5F);
        return new Placement(offset, new Quaternionf().rotateY(remaining * 2.5F), 1.0F);
    }

    /** Le piastre escono da un punto davanti (o dietro) al petto e si aprono sul corpo. */
    private static Placement unfolding(BodyPart part, float travel, float yaw, float reach) {
        float eased = HeroMotion.smooth(travel);
        float remaining = 1.0F - eased;
        Vec3 forward = Vec3.directionFromRotation(0.0F, yaw).scale(reach * remaining);
        float towardsChest = switch (part) {
            case HELMET -> -0.55F;
            case LEFT_LEG, RIGHT_LEG -> 0.55F;
            case LEFT_BOOT, RIGHT_BOOT -> 0.9F;
            default -> 0.0F;
        };
        Vector3f offset = forward.toVector3f().add(0.0F, towardsChest * remaining, 0.0F);
        Vector3f axis = Vec3.directionFromRotation(0.0F, yaw + 90.0F).toVector3f();
        Quaternionf rotation = new Quaternionf().rotateAxis(remaining * (part == BodyPart.HELMET ? -2.4F : 2.4F), axis);
        float scale = Math.abs(reach) > 1.0F ? Mth.lerp(eased, 0.85F, 1.0F) : Mth.lerp(eased, 0.12F, 1.0F);
        return new Placement(offset, rotation, scale);
    }

    // ------------------------------------------------------------ Piattaforma

    /** Il braccio principale che porta ogni sezione; il busto ne usa due. */
    static int armOf(BodyPart part) {
        return switch (part) {
            case LEFT_BOOT, TORSO, HELMET -> 0;
            case RIGHT_BOOT -> 1;
            case LEFT_LEG, LEFT_ARM -> 2;
            case RIGHT_LEG, RIGHT_ARM -> 3;
        };
    }

    /** Dove esce il braccio, rispetto al centro della pedana. */
    public static Vector3f corner(int arm, float yaw) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, yaw).scale(CORNERS[arm][0] * CORNER_DISTANCE);
        Vec3 left = Vec3.directionFromRotation(0.0F, yaw - 90.0F).scale(CORNERS[arm][1] * CORNER_DISTANCE);
        return forward.add(left).toVector3f();
    }

    /** Centro della sezione montata, rispetto ai piedi di chi sta sulla pedana. */
    private static Vector3f mountedCenter(BodyPart part, float yaw) {
        Vector3f model = modelCenter(part, 0.5F);
        Vec3 left = Vec3.directionFromRotation(0.0F, yaw - 90.0F).scale(model.x * 0.9375F);
        return new Vector3f((float) left.x, (1.501F - model.y) * 0.9375F, (float) left.z);
    }

    private static Placement carried(BodyPart part, float travel, float yaw) {
        float eased = HeroMotion.smooth(travel);
        Vector3f target = mountedCenter(part, yaw);
        Vector3f offset = curve(armOf(part), part, target, eased, yaw).sub(target);
        float remaining = 1.0F - Math.min(1.0F, eased * 1.25F);
        Quaternionf rotation = new Quaternionf().rotateY(remaining * 1.9F * (part.side() == 0 ? 1 : part.side())).rotateX(remaining * 0.8F);
        return new Placement(offset, rotation, 1.0F);
    }

    /** Curva di Bézier: su dalla botola, larga attorno al corpo, poi dritta in posizione dall'esterno. */
    private static Vector3f curve(int arm, BodyPart part, Vector3f target, float t, float yaw) {
        Vector3f corner = corner(arm, yaw);
        Vector3f start = new Vector3f(corner.x, -0.7F, corner.z);
        Vector3f above = new Vector3f(corner.x * 1.05F, target.y + (part == BodyPart.HELMET ? 0.9F : 0.45F), corner.z * 1.05F);
        Vector3f outside = new Vector3f(target);
        if (part == BodyPart.HELMET) {
            outside.add(0.0F, 0.65F, 0.0F);
        } else if (part == BodyPart.TORSO) {
            outside.add(Vec3.directionFromRotation(0.0F, yaw).scale(0.75).toVector3f());
        } else {
            outside.add(corner.x * 0.55F, 0.05F, corner.z * 0.55F);
        }
        float u = 1.0F - t;
        return start.mul(u * u * u).add(above.mul(3.0F * u * u * t)).add(outside.mul(3.0F * u * t * t)).add(target.mul(t * t * t, new Vector3f()));
    }

    /** Dove punta la mano di un braccio e se sta avvitando. {@code extended} vale 0 quando il braccio è chiuso nella botola. */
    public record ArmState(Vector3f tip, boolean working, boolean carrying) {
    }

    /** @param age tempo del montaggio in avanti (vedi Animation.forwardAge) */
    public static ArmState arm(int arm, float age, float yaw) {
        AssemblyTimeline timeline = AssemblyTimeline.of(Mark.Assembly.GANTRY, false);
        Vector3f corner = corner(arm, yaw);
        Vector3f rest = new Vector3f(corner.x, -0.9F, corner.z);
        for (BodyPart part : BodyPart.values()) {
            boolean helpsWithTorso = part == BodyPart.TORSO && arm == 1;
            if (armOf(part) != arm && !helpsWithTorso) {
                continue;
            }
            float start = timeline.start(part);
            float end = timeline.end(part);
            Vector3f target = mountedCenter(part, yaw);
            Vector3f grip = new Vector3f(corner).normalize().mul(part == BodyPart.TORSO ? 0.34F : 0.24F);
            if (part == BodyPart.HELMET) {
                grip.set(0.0F, 0.3F, 0.0F);
            }
            if (age >= start && age < end) {
                Vector3f position = curve(helpsWithTorso ? 1 : armOf(part), part, target, HeroMotion.smooth((age - start) / (end - start)), yaw);
                return new ArmState(position.add(grip), false, true);
            }
            if (age >= end && age < end + SCREWING_TICKS) {
                // Tre colpi di avvitatore attorno al punto di presa
                float turn = (age - end) * 1.6F;
                Vector3f tremor = new Vector3f(Mth.sin(turn * 5.0F), Mth.sin(turn) * 5.0F, Mth.cos(turn * 5.0F)).mul(0.012F);
                return new ArmState(target.add(grip).add(tremor), true, false);
            }
            float back = (age - end - SCREWING_TICKS) / RETURN_TICKS;
            if (back >= 0.0F && back < 1.0F) {
                Vector3f position = curve(helpsWithTorso ? 1 : armOf(part), part, target, 1.0F - HeroMotion.smooth(back), yaw);
                return new ArmState(position.add(grip.mul(1.0F - back)), false, false);
            }
        }
        return new ArmState(rest, false, false);
    }

    /** Tempo in cui le botole sono aperte, da 0 a 1. */
    public static float hatch(float age, float duration) {
        return HeroMotion.smooth(Mth.clamp(Math.min(age / 11.0F, (duration - age) / 9.0F), 0.0F, 1.0F));
    }
}
