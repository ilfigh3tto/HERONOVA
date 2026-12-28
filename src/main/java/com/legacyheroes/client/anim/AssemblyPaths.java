package com.legacyheroes.client.anim;

import com.legacyheroes.mark.Mark;
import com.legacyheroes.suit.AssemblyTimeline;
import com.legacyheroes.suit.BodyPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Le traiettorie dei pezzi: dove si trova e com'è girata ogni sezione mentre viaggia verso il corpo. */
public final class AssemblyPaths {
    /** Gli angoli della pedana da cui escono i bracci porta-pezzi. */
    private static final int[][] CORNERS = {{1, 1}, {-1, 1}, {1, -1}, {-1, -1}};
    /** I due bracci più piccoli, con l'avvitatore, escono a metà di due lati. */
    private static final int[][] TOOLS = {{1, 0}, {-1, 0}};
    public static final int CARRIERS = CORNERS.length;
    public static final int ARMS = CARRIERS + TOOLS.length;
    public static final float REST_HEIGHT = -0.95F;
    private static final float APPROACH = 0.78F;
    private static final int SCREWING_TICKS = 13;
    private static final int RETURN_TICKS = 12;
    private static final float REACH = 2.3F;

    /** @param offset distanza dal posto finale; @param rotation rotazione attorno al proprio centro */
    public record Placement(Vector3f offset, Quaternionf rotation, float scale) {
    }

    private static final float CASE_SCALE = 0.79F / 0.9375F;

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
    static Placement place(AssemblyAnimations.Animation animation, BodyPart part, float progress, Vector3f center,
                           LivingEntity entity, float partialTick) {
        float travel = animation.isFlyingAway() ? 1.0F - progress : progress;
        if (travel >= 1.0F) {
            return new Placement(new Vector3f(), new Quaternionf(), 1.0F);
        }
        float yaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        Vec3 origin = animation.origin().map(point -> point.subtract(entity.getPosition(partialTick))).orElse(null);
        return switch (animation.method()) {
            case GANTRY -> carried(animation, part, travel, yaw, entity, partialTick);
            case DROP -> falling(part, travel);
            case AUTOPILOT -> new Placement(new Vector3f(), new Quaternionf(), 1.0F);
            case SUITCASE, MANUAL -> unfolding(part, travel, yaw, animation.method() == Mark.Assembly.SUITCASE ? 0.32F : 1.1F);
            case BRACELETS -> part == BodyPart.TORSO ? flying(part, travel, 14.0F, yaw + 180.0F, 22.0F) : unfolding(part, travel, yaw, -0.3F);
            default -> origin != null ? fromCase(part, travel, center, yaw, origin, animation.originYaw())
                    : flying(part, travel, 16.0F, yaw + 95.0F + part.ordinal() * 50.0F, 12.0F + part.ordinal() % 3 * 16.0F);
        };
    }

    // ------------------------------------------------------------ In volo

    /** Arriva da lontano roteando, frena a un palmo dal corpo, si allinea e scatta al suo posto. */
    private static Placement flying(BodyPart part, float travel, float distance, float yaw, float elevation) {
        float approach = Math.min(1.0F, travel / APPROACH);
        float eased = 1.0F - (1.0F - approach) * (1.0F - approach);
        float snap = Math.max(0.0F, (travel - APPROACH) / (1.0F - APPROACH));
        float closing = 1.0F - snap * snap * snap;
        float spin = (1.0F - eased) * 9.0F;
        Quaternionf rotation = new Quaternionf().rotateY(spin).rotateX(spin * 0.7F);
        Vec3 direction = Vec3.directionFromRotation(-elevation, yaw);
        float remaining = Mth.lerp(eased, distance, 0.55F) * closing;
        // Una curva laterale che si annulla all'arrivo
        Vec3 side = direction.cross(new Vec3(0.0, 1.0, 0.0)).normalize()
                .scale(Mth.sin(approach * Mth.PI) * (part.ordinal() % 2 == 0 ? 2.2 : -2.2));
        return new Placement(direction.scale(remaining).add(side).toVector3f(), rotation, 1.0F);
    }

    /**
     * Dalla teca al pilota: il pezzo si stacca dal suo posto, esce davanti, sale sopra gli ostacoli, scende in picchiata e si aggancia.
     *
     * @param origin dove posavano i piedi dell'armatura nella teca, rispetto ai piedi del pilota
     */
    private static Placement fromCase(BodyPart part, float travel, Vector3f center, float yaw, Vec3 origin, float caseYaw) {
        float turn = (yaw - caseYaw) * Mth.DEG_TO_RAD;
        Vector3f feet = new Vector3f(center).sub(mountedCenter(part, yaw));
        Vector3f local = new Vector3f(center).sub(feet);
        // Nella teca l'armatura è un po' più piccola e guarda fuori
        Vector3f docked = new Vector3f(local).rotateY(turn).mul(CASE_SCALE).add(origin.toVector3f());
        Vec3 out = Vec3.directionFromRotation(0.0F, caseYaw);
        Vec3 side = Vec3.directionFromRotation(0.0F, yaw + 95.0F + part.ordinal() * 50.0F).scale(0.6);
        float leave = HeroMotion.smooth(Math.min(1.0F, travel / 0.18F));
        float flight = Math.max(0.0F, (travel - 0.12F) / 0.72F);
        float eased = Math.min(1.0F, flight * flight * (3.0F - 2.0F * Math.min(1.0F, flight)));
        float snap = Math.max(0.0F, (travel - 0.84F) / 0.16F);
        Vec3 start = new Vec3(docked).add(out.scale(1.3 * leave));
        Vec3 end = new Vec3(local).add(side.scale(1.0 - snap * snap * snap));
        double arch = Math.sin(eased * Math.PI) * Math.min(7.0, 1.2 + origin.length() * 0.16 + part.ordinal() % 3 * 0.5);
        Vec3 position = start.lerp(end, eased).add(0.0, arch, 0.0);
        float spin = Mth.sin(eased * Mth.PI) * (part.ordinal() % 2 == 0 ? 2.4F : -2.4F);
        Quaternionf rotation = new Quaternionf().rotateY(turn * (1.0F - eased) + spin).rotateX(spin * 0.5F);
        return new Placement(position.toVector3f().sub(local), rotation, Mth.lerp(Math.min(1.0F, travel * 5.0F), CASE_SCALE, 1.0F));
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

    /** L'angolo più comodo per quella sezione, secondo come è girato chi viene vestito. */
    static int chooseCorner(BodyPart part, float yaw) {
        boolean fromFront = part == BodyPart.LEFT_BOOT || part == BodyPart.RIGHT_BOOT || part == BodyPart.TORSO;
        Vec3 wanted = Vec3.directionFromRotation(0.0F, yaw).scale(fromFront ? 0.8 : -0.8)
                .add(Vec3.directionFromRotation(0.0F, yaw - 90.0F).scale(part.side() == 0 ? 0.3 : part.side()));
        int best = 0;
        for (int i = 1; i < CORNERS.length; i++) {
            if (wanted.x * CORNERS[i][0] + wanted.z * CORNERS[i][1] > wanted.x * CORNERS[best][0] + wanted.z * CORNERS[best][1]) {
                best = i;
            }
        }
        return best;
    }

    /** Dove esce il braccio, rispetto al centro della sua pedana. */
    public static Vector3f outlet(int arm) {
        return arm < CARRIERS ? new Vector3f(CORNERS[arm][0], 0.0F, CORNERS[arm][1])
                : new Vector3f(TOOLS[arm - CARRIERS][0] * 1.12F, 0.0F, TOOLS[arm - CARRIERS][1]);
    }

    /** Centro della sezione montata, rispetto ai piedi. */
    private static Vector3f mountedCenter(BodyPart part, float yaw) {
        Vector3f model = modelCenter(part, 0.46F);
        Vec3 left = Vec3.directionFromRotation(0.0F, yaw - 90.0F).scale(model.x * 0.9375F);
        return new Vector3f((float) left.x, (1.501F - model.y) * 0.9375F, (float) left.z);
    }

    private static Placement carried(AssemblyAnimations.Animation animation, BodyPart part, float travel, float yaw,
                                     LivingEntity entity, float partialTick) {
        float eased = HeroMotion.smooth(travel);
        Vector3f target = mountedCenter(part, yaw);
        Vector3f unit = animation.anchor(partialTick).subtract(entity.getPosition(partialTick)).toVector3f();
        Vector3f offset = curve(unit, animation.corner(part, yaw), part, target, eased, yaw).sub(target);
        float remaining = 1.0F - Math.min(1.0F, eased * 1.25F);
        Quaternionf rotation = new Quaternionf().rotateY(remaining * 1.9F * (part.side() == 0 ? 1 : part.side())).rotateX(remaining * 0.8F);
        return new Placement(offset, rotation, 1.0F);
    }

    /** Curva di Bézier: su dalla botola, larga attorno al corpo, poi dritta in posizione dall'esterno. */
    private static Vector3f curve(Vector3f unit, int corner, BodyPart part, Vector3f target, float t, float yaw) {
        Vector3f outlet = outlet(corner).add(unit);
        Vector3f start = new Vector3f(outlet.x, unit.y - 0.7F, outlet.z);
        Vector3f above = new Vector3f(outlet.x * 1.05F, target.y + (part == BodyPart.HELMET ? 0.9F : 0.45F), outlet.z * 1.05F);
        Vector3f outside = new Vector3f(target);
        if (part == BodyPart.HELMET) {
            outside.add(0.0F, 0.65F, 0.0F);
        } else if (part == BodyPart.TORSO) {
            outside.add(Vec3.directionFromRotation(0.0F, yaw).scale(0.75).toVector3f());
        } else {
            Vector3f outward = outlet(corner);
            outside.add(outward.x * 0.55F, 0.05F, outward.z * 0.55F);
        }
        float u = 1.0F - t;
        return start.mul(u * u * u).add(above.mul(3.0F * u * u * t)).add(outside.mul(3.0F * u * t * t)).add(target.mul(t * t * t, new Vector3f()));
    }

    /** Dove punta la mano di un braccio (rispetto al centro della sua pedana) e cosa sta facendo. */
    public record ArmState(Vector3f tip, boolean working, boolean carrying) {
        private static ArmState resting(int arm) {
            Vector3f outlet = outlet(arm);
            return new ArmState(new Vector3f(outlet.x, REST_HEIGHT, outlet.z), false, false);
        }
    }

    /** @param feet posizione di chi viene vestito rispetto al centro di questa pedana */
    public static ArmState arm(AssemblyAnimations.Animation animation, int arm, Vector3f feet, float yaw, float partialTick) {
        if (Math.abs(feet.x) > REACH || Math.abs(feet.z) > REACH) {
            return ArmState.resting(arm);
        }
        ArmState state = arm < CARRIERS ? carrier(animation, arm, feet, yaw, partialTick) : tool(animation, arm, feet, yaw, partialTick);
        return state == null ? ArmState.resting(arm) : state;
    }

    private static ArmState carrier(AssemblyAnimations.Animation animation, int arm, Vector3f feet, float yaw, float partialTick) {
        AssemblyTimeline timeline = animation.timeline();
        float age = animation.age(partialTick);
        Vector3f unit = new Vector3f(feet).negate();
        ArmState result = null;
        for (BodyPart part : BodyPart.values()) {
            // Al busto servono due mani: aiuta anche il braccio sull'altro lato del petto
            boolean helper = part == BodyPart.TORSO && arm == otherFront(animation.corner(part, yaw), yaw);
            if (animation.corner(part, yaw) != arm && !helper) {
                continue;
            }
            float start = timeline.start(part);
            float end = timeline.end(part);
            Vector3f target = mountedCenter(part, yaw);
            Vector3f grip = part == BodyPart.HELMET ? new Vector3f(0.0F, 0.3F, 0.0F)
                    : outlet(arm).normalize().mul(part == BodyPart.TORSO ? 0.34F : 0.24F);
            if (age >= start && age < end) {
                Vector3f position = curve(unit, arm, part, target, HeroMotion.smooth((age - start) / (end - start)), yaw);
                result = new ArmState(position.add(grip).add(feet), false, true);
            } else if (age >= end && age < end + SCREWING_TICKS) {
                float turn = (age - end) * 1.6F;
                Vector3f tremor = new Vector3f(Mth.sin(turn * 5.0F), Mth.sin(turn) * 5.0F, Mth.cos(turn * 5.0F)).mul(0.01F);
                result = new ArmState(target.add(grip).add(tremor).add(feet), true, false);
            } else if (age >= end + SCREWING_TICKS && age < end + SCREWING_TICKS + RETURN_TICKS && result == null) {
                float back = (age - end - SCREWING_TICKS) / RETURN_TICKS;
                Vector3f position = curve(unit, arm, part, target, 1.0F - HeroMotion.smooth(back), yaw);
                result = new ArmState(position.add(grip.mul(1.0F - back)).add(feet), false, false);
            }
        }
        return result;
    }

    private static int otherFront(int corner, float yaw) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, yaw);
        // Specchia l'angolo rispetto alla direzione dello sguardo
        return Math.abs(forward.z) > Math.abs(forward.x) ? corner ^ 1 : corner ^ 2;
    }

    /** Gli avvitatori inseguono l'ultima sezione montata e la fissano, uno per lato. */
    private static ArmState tool(AssemblyAnimations.Animation animation, int arm, Vector3f feet, float yaw, float partialTick) {
        AssemblyTimeline timeline = animation.timeline();
        float age = animation.age(partialTick);
        ArmState result = null;
        for (BodyPart part : BodyPart.values()) {
            float since = age - timeline.end(part);
            if (since < -6.0F || since > 16.0F) {
                continue;
            }
            Vector3f outward = outlet(arm).normalize();
            float wander = Mth.sin(since * 0.55F) * 0.12F;
            Vector3f tip = mountedCenter(part, yaw).add(outward.x * 0.27F, wander, outward.z * 0.27F + wander * 0.6F).add(feet);
            result = new ArmState(tip, since >= 0.0F, false);
        }
        return result;
    }
}
