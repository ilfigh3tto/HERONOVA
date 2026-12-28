package com.legacyheroes.client.anim;

import com.legacyheroes.client.HulkJump;
import com.legacyheroes.hero.Combat;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.HeroFlight;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.HulkHero;
import com.legacyheroes.item.MjolnirItem;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.suit.BodyPart;
import com.legacyheroes.suit.SuitParts;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Le pose degli eroi, applicate al modello del giocatore subito dopo quelle di Minecraft.
 * Le armature copiano questa posa e in più piegano gomiti e ginocchia, che il corpo di Minecraft non ha.
 */
public final class HeroPose {
    private static final float HALF_PI = Mth.HALF_PI;
    private static final float HAND = 0.625F;
    private static final Map<Integer, Joints> JOINTS = new HashMap<>();
    /** Quanto l'arma va allineata al braccio destro nel disegno in corso. */
    private static float weaponTilt;
    /** Giri del martello che Thor fa roteare sopra la testa mentre resta sospeso. */
    private static float weaponSpin;

    /** Pieghe in radianti: positive per le ginocchia (polpaccio indietro), negative per i gomiti (avambraccio avanti). */
    public record Joints(float rightElbow, float leftElbow, float rightKnee, float leftKnee) {
        public static final Joints STRAIGHT = new Joints(0.0F, 0.0F, 0.0F, 0.0F);

        public float angle(String bone) {
            return switch (bone) {
                case "rightElbow" -> rightElbow;
                case "leftElbow" -> leftElbow;
                case "rightKnee", "rightBootShin" -> rightKnee;
                case "leftKnee", "leftBootShin" -> leftKnee;
                default -> 0.0F;
            };
        }
    }

    private HeroPose() {
    }

    public static Joints joints(Entity entity) {
        return entity == null ? Joints.STRAIGHT : JOINTS.getOrDefault(entity.getId(), Joints.STRAIGHT);
    }

    /** Minecraft non azzera tutto da un disegno all'altro: qui si tolgono le tracce delle nostre pose. */
    public static void reset(PlayerModel<?> model) {
        weaponTilt = 0.0F;
        weaponSpin = 0.0F;
        model.head.setPos(0.0F, 0.0F, 0.0F);
        model.head.zRot = 0.0F;
        model.body.setPos(0.0F, 0.0F, 0.0F);
        model.body.setRotation(0.0F, 0.0F, 0.0F);
        model.rightArm.setPos(-5.0F, 2.0F, 0.0F);
        model.leftArm.setPos(5.0F, 2.0F, 0.0F);
        model.rightLeg.setPos(-1.9F, 12.0F, 0.0F);
        model.leftLeg.setPos(1.9F, 12.0F, 0.0F);
    }

    public static void aimWeapon(HumanoidArm arm, PoseStack poseStack) {
        if (weaponSpin != 0.0F && arm == HumanoidArm.RIGHT) {
            poseStack.translate(0.0F, HAND, 0.0F);
            poseStack.mulPose(Axis.YP.rotation(weaponSpin));
            poseStack.translate(0.0F, -HAND, 0.0F);
        }
        if (weaponTilt > 0.0F && arm == HumanoidArm.RIGHT) {
            poseStack.translate(0.0F, HAND, 0.0F);
            poseStack.mulPose(Axis.XP.rotation(weaponTilt * HALF_PI));
            poseStack.translate(0.0F, -HAND, 0.0F);
        }
    }

    public static void apply(PlayerModel<?> model, LivingEntity entity, float limbSwing, float limbAmount, float age) {
        // Con età zero Minecraft sta disegnando solo il braccio in prima persona
        if (!(entity instanceof Player player) || age == 0.0F) {
            return;
        }
        Hero hero = Heroes.wornBy(player);
        AssemblyAnimations.Animation assembly = AssemblyAnimations.of(player);
        if (hero == null && assembly == null) {
            JOINTS.remove(player.getId());
            return;
        }
        float partialTick = Minecraft.getInstance().getFrameTime();
        // L'angolo della testa può contenere giri interi accumulati: invisibili di solito, ma mescolandolo con una posa
        // la testa li percorrerebbe tutti
        model.head.yRot = Mth.wrapDegrees(model.head.yRot * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        Builder pose = new Builder(model, HeroMotion.of(player), partialTick, age);
        pose.jumpCharge = player == Minecraft.getInstance().player ? HulkJump.charge(partialTick) : 0.0F;
        if (hero != null) {
            boolean canBend = !player.isPassenger() && !player.isVisuallySwimming() && !player.isSleeping();
            if (canBend) {
                pose.walk(hero, limbSwing, limbAmount);
                pose.fly(hero, HeroFlight.isUnstable(player), player.getMainHandItem().getItem() instanceof MjolnirItem);
                pose.swing(player);
                pose.climb();
                pose.stance(hero);
                pose.aim(hero);
                pose.chestBeam();
                pose.power();
                pose.land();
            }
        }
        if (assembly != null) {
            pose.assembly(assembly, limbAmount);
        }
        pose.straightenHands(player);
        JOINTS.put(player.getId(), pose.joints());
        if (hero != null) {
            hideSkin(model, player, hero);
        }
        model.hat.copyFrom(model.head);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightSleeve.copyFrom(model.rightArm);
        model.jacket.copyFrom(model.body);
    }

    /** Sotto il costume la pelle non si vede: nasconderla evita che spunti da gomiti e ginocchia piegati. */
    private static void hideSkin(PlayerModel<?> model, Player player, Hero hero) {
        AssemblyAnimations.Animation assembly = AssemblyAnimations.of(player);
        boolean forming = assembly != null && assembly.method() == Mark.Assembly.NANO || HeroMotion.of(player).dress(1.0F) < 1.0F
                || hero == Heroes.HULK && HulkHero.growth(player) < 100;
        if (forming) {
            return;
        }
        Set<BodyPart> covered = hero == Heroes.IRON_MAN ? SuitParts.of(player) : EnumSet.allOf(BodyPart.class);
        boolean torso = !covered.contains(BodyPart.TORSO);
        boolean rightArm = !covered.contains(BodyPart.RIGHT_ARM);
        boolean leftArm = !covered.contains(BodyPart.LEFT_ARM);
        boolean rightLeg = !covered.containsAll(Set.of(BodyPart.RIGHT_LEG, BodyPart.RIGHT_BOOT));
        boolean leftLeg = !covered.containsAll(Set.of(BodyPart.LEFT_LEG, BodyPart.LEFT_BOOT));
        model.body.visible &= torso;
        model.jacket.visible &= torso;
        model.rightArm.visible &= rightArm;
        model.rightSleeve.visible &= rightArm;
        model.leftArm.visible &= leftArm;
        model.leftSleeve.visible &= leftArm;
        model.rightLeg.visible &= rightLeg;
        model.rightPants.visible &= rightLeg;
        model.leftLeg.visible &= leftLeg;
        model.leftPants.visible &= leftLeg;
        if (hero != Heroes.IRON_MAN && hero != Heroes.THOR) {
            // Maschera o volto completo: sotto non deve spuntare nulla, nemmeno il cappello della skin
            model.head.visible = false;
            model.hat.visible = false;
        }
    }

    /** Applica le pose una sopra l'altra, ognuna con il proprio peso. */
    private static final class Builder {
        private final PlayerModel<?> model;
        private final HeroMotion motion;
        private final float partialTick;
        private final float age;
        private float rightElbow = -0.12F;
        private float leftElbow = -0.12F;
        private float rightKnee;
        private float leftKnee;
        private float jumpCharge;

        private Builder(PlayerModel<?> model, HeroMotion motion, float partialTick, float age) {
            this.model = model;
            this.motion = motion;
            this.partialTick = partialTick;
            this.age = age;
        }

        private Joints joints() {
            return new Joints(rightElbow, leftElbow, rightKnee, leftKnee);
        }

        private static void rotate(ModelPart part, float weight, float xRot, float yRot, float zRot) {
            part.xRot = Mth.lerp(weight, part.xRot, xRot);
            part.yRot = Mth.lerp(weight, part.yRot, yRot);
            part.zRot = Mth.lerp(weight, part.zRot, zRot);
        }

        private static void move(ModelPart part, float weight, float x, float y, float z) {
            part.x = Mth.lerp(weight, part.x, x);
            part.y = Mth.lerp(weight, part.y, y);
            part.z = Mth.lerp(weight, part.z, z);
        }

        private void bend(float weight, float rightElbowAngle, float leftElbowAngle, float rightKneeAngle, float leftKneeAngle) {
            rightElbow = Mth.lerp(weight, rightElbow, rightElbowAngle);
            leftElbow = Mth.lerp(weight, leftElbow, leftElbowAngle);
            rightKnee = Mth.lerp(weight, rightKnee, rightKneeAngle);
            leftKnee = Mth.lerp(weight, leftKnee, leftKneeAngle);
        }

        /** Il ginocchio si piega solo mentre la gamba torna avanti, come in una vera falcata. */
        private void walk(Hero hero, float limbSwing, float limbAmount) {
            if (hero == Heroes.HULK) {
                lumber(limbSwing, limbAmount);
                return;
            }
            float phase = limbSwing * 0.6662F;
            float amount = Math.min(1.0F, limbAmount);
            rightKnee += amount * (0.12F + 1.0F * Math.max(0.0F, Mth.sin(phase)));
            leftKnee += amount * (0.12F + 1.0F * Math.max(0.0F, -Mth.sin(phase)));
            rightElbow -= amount * 0.7F;
            leftElbow -= amount * 0.7F;
        }

        /**
         * La camminata di Hulk: passi lenti e lunghi, il busto piegato in avanti che si gira a ogni passo,
         * le braccia pesanti che pendono larghe e oscillano appena.
         */
        private void lumber(float limbSwing, float limbAmount) {
            float amount = Math.min(1.0F, limbAmount * 1.15F);
            // Le gambe sono molto più lunghe: a parità di strada fanno meno passi
            float phase = limbSwing * 0.6662F * 0.58F;
            float stride = Mth.cos(phase);
            float lift = Mth.sin(phase);
            float lean = 0.16F + 0.14F * amount;
            model.rightLeg.xRot = stride * 0.78F * amount - 0.06F;
            model.leftLeg.xRot = -stride * 0.78F * amount - 0.06F;
            model.rightLeg.zRot = 0.09F;
            model.leftLeg.zRot = -0.09F;
            rightKnee += 0.22F + amount * 0.95F * Math.max(0.0F, lift);
            leftKnee += 0.22F + amount * 0.95F * Math.max(0.0F, -lift);
            model.body.xRot = lean;
            model.body.yRot = 0.16F * stride * amount;
            model.body.zRot = 0.05F * lift * amount;
            // Spalle e testa seguono il busto inclinato attorno ai fianchi
            float forward = -12.0F * Mth.sin(lean);
            float drop = 12.0F * (1.0F - Mth.cos(lean));
            model.body.setPos(0.0F, drop, forward);
            model.head.setPos(0.0F, drop + 0.4F, forward - 1.2F);
            model.rightArm.setPos(-5.0F, 2.0F + drop, forward + 1.6F * stride * amount);
            model.leftArm.setPos(5.0F, 2.0F + drop, forward - 1.6F * stride * amount);
            model.rightArm.xRot = -stride * 0.42F * amount + 0.05F;
            model.leftArm.xRot = stride * 0.42F * amount + 0.05F;
            model.rightArm.yRot = -0.12F;
            model.leftArm.yRot = 0.12F;
            model.rightArm.zRot = 0.2F;
            model.leftArm.zRot = -0.2F;
            rightElbow -= 0.42F + 0.22F * amount;
            leftElbow -= 0.42F + 0.22F * amount;
        }

        private void fly(Hero hero, boolean unstable, boolean armed) {
            boolean thor = hero == Heroes.THOR;
            float hover = motion.hover(partialTick);
            if (hover > 0.01F) {
                float sway = Mth.sin(age * 0.09F) * 0.05F;
                rotate(model.rightArm, hover, 0.12F + sway, 0.0F, 0.42F + sway);
                rotate(model.leftArm, hover, 0.12F - sway, 0.0F, -0.42F + sway);
                rotate(model.rightLeg, hover, -0.32F + sway, 0.0F, 0.06F);
                rotate(model.leftLeg, hover, 0.08F - sway, 0.0F, -0.06F);
                bend(hover, -0.35F, -0.35F, 0.62F, 0.3F);
                if (hero == Heroes.DOCTOR_STRANGE) {
                    // Il mantello lo sorregge: composto, un ginocchio appena sollevato e le mani pronte
                    rotate(model.rightArm, hover, -0.35F + sway, -0.25F, 0.28F);
                    rotate(model.leftArm, hover, -0.35F - sway, 0.25F, -0.28F);
                    rotate(model.rightLeg, hover, -0.5F + sway, 0.0F, 0.02F);
                    rotate(model.leftLeg, hover, 0.05F, 0.0F, -0.02F);
                    bend(hover, -0.8F, -0.8F, 0.95F, 0.1F);
                }
                if (thor && armed) {
                    // Il martello gira sopra la testa e lo tiene sospeso, come nei film
                    rotate(model.rightArm, hover, -3.0F + 0.12F * Mth.cos(age * 1.25F), 0.0F, 0.1F * Mth.sin(age * 1.25F));
                    rotate(model.leftArm, hover, 0.18F, 0.0F, -0.3F - sway);
                    bend(hover, 0.0F, -0.3F, 0.5F, 0.25F);
                    weaponSpin = age * 1.25F;
                }
            }
            float boost = motion.boost(partialTick);
            if (boost > 0.01F) {
                // Il corpo è disteso da PlayerPoseRenderer: qui braccia lungo i fianchi, o martello teso in avanti
                float flutter = Mth.sin(age * 0.8F) * 0.02F;
                if (thor) {
                    rotate(model.rightArm, boost, -3.05F, 0.0F, 0.12F);
                    weaponTilt = Math.max(weaponTilt, boost);
                } else {
                    rotate(model.rightArm, boost, 0.16F + flutter, 0.0F, 0.16F);
                }
                rotate(model.leftArm, boost, 0.16F - flutter, 0.0F, -0.16F);
                rotate(model.rightLeg, boost, 0.05F + flutter, 0.0F, 0.03F);
                rotate(model.leftLeg, boost, 0.02F - flutter, 0.0F, -0.03F);
                model.head.xRot = Mth.lerp(boost, model.head.xRot, -0.95F);
                model.head.yRot = Mth.lerp(boost, model.head.yRot, 0.0F);
                bend(boost, 0.0F, -0.08F, 0.04F, 0.14F);
                if (hero == Heroes.DOCTOR_STRANGE) {
                    rotate(model.rightArm, boost, -0.5F, 0.0F, 0.5F);
                    rotate(model.leftArm, boost, -0.5F, 0.0F, -0.5F);
                }
            }
            float struggle = unstable ? Math.max(hover, boost) : 0.0F;
            if (struggle > 0.01F) {
                // Solo con gli stivali: le braccia mulinano in cerca di equilibrio e le gambe scalciano
                float fast = age * 0.55F;
                rotate(model.rightArm, struggle, -0.4F + 0.7F * Mth.sin(fast), 0.0F, 1.25F + 0.35F * Mth.sin(fast * 0.7F + 1.0F));
                rotate(model.leftArm, struggle, -0.4F + 0.7F * Mth.sin(fast + 2.4F), 0.0F, -1.25F + 0.35F * Mth.cos(fast * 0.8F));
                rotate(model.rightLeg, struggle * 0.7F, -0.2F + 0.35F * Mth.sin(fast * 0.6F), 0.0F, 0.18F);
                rotate(model.leftLeg, struggle * 0.7F, 0.1F + 0.35F * Mth.sin(fast * 0.6F + 1.8F), 0.0F, -0.18F);
                bend(struggle, -0.5F, -0.5F, 0.4F + 0.3F * Mth.sin(fast * 0.6F), 0.4F - 0.3F * Mth.sin(fast * 0.6F));
            }
        }

        /** Appeso al filo: un braccio in alto, una gamba raccolta e l'altra distesa. */
        private void swing(Player player) {
            float weight = motion.swing(partialTick);
            if (weight <= 0.01F) {
                return;
            }
            float pump = Mth.sin(age * 0.18F) * 0.2F;
            rotate(model.rightArm, weight, -2.95F, 0.0F, 0.12F);
            rotate(model.leftArm, weight, 0.5F + pump, 0.0F, -0.75F);
            rotate(model.rightLeg, weight, -1.05F + pump, 0.0F, 0.08F);
            rotate(model.leftLeg, weight, 0.45F - pump, 0.0F, -0.08F);
            bend(weight, 0.0F, -0.5F, 1.5F, 0.35F);
        }

        /** Aderisce al muro come un ragno: mani larghe sopra la testa, ginocchia in fuori, un arto alla volta. */
        private void climb() {
            float weight = motion.climb(partialTick);
            if (weight <= 0.01F) {
                return;
            }
            float step = motion.climbStep();
            float right = Mth.sin(step);
            float left = -right;
            rotate(model.rightArm, weight, -2.45F - 0.42F * right, 0.0F, 0.62F - 0.12F * right);
            rotate(model.leftArm, weight, -2.45F - 0.42F * left, 0.0F, -0.62F + 0.12F * left);
            rotate(model.rightLeg, weight, -1.0F - 0.5F * left, 0.75F, 0.55F);
            rotate(model.leftLeg, weight, -1.0F - 0.5F * right, -0.75F, -0.55F);
            model.head.xRot = Mth.lerp(weight, model.head.xRot, -0.55F);
            model.body.zRot = Mth.lerp(weight, model.body.zRot, 0.07F * right);
            bend(weight, -0.75F + 0.35F * right, -0.75F + 0.35F * left, 1.45F + 0.35F * left, 1.45F + 0.35F * right);
        }

        /** Hulk non sta mai composto: spalle larghe e pugni pronti. */
        private void stance(Hero hero) {
            if (hero == Heroes.HULK) {
                float breath = Mth.sin(age * 0.11F) * 0.03F;
                model.rightArm.zRot += 0.16F + breath;
                model.leftArm.zRot -= 0.16F + breath;
                model.rightLeg.zRot += 0.05F;
                model.leftLeg.zRot -= 0.05F;
                rightElbow -= 0.12F;
                leftElbow -= 0.12F;
                float crouch = jumpCharge;
                if (crouch > 0.0F) {
                    // Si acquatta e tende i muscoli prima del balzo
                    float tremble = Mth.sin(age * 2.7F) * 0.03F * crouch;
                    move(model.body, crouch, 0.0F, 5.0F, -5.6F);
                    rotate(model.body, crouch, 0.72F, 0.0F, 0.0F);
                    move(model.head, crouch, 0.0F, 5.6F, -7.4F);
                    move(model.rightArm, crouch, -5.0F, 7.0F, -4.6F);
                    move(model.leftArm, crouch, 5.0F, 7.0F, -4.6F);
                    rotate(model.rightArm, crouch, 1.05F + tremble, 0.0F, 0.42F);
                    rotate(model.leftArm, crouch, 1.05F - tremble, 0.0F, -0.42F);
                    move(model.rightLeg, crouch, -2.4F, 14.6F, 0.6F);
                    move(model.leftLeg, crouch, 2.4F, 14.6F, 0.6F);
                    rotate(model.rightLeg, crouch, -0.95F, 0.1F, 0.14F);
                    rotate(model.leftLeg, crouch, -0.95F, -0.1F, -0.14F);
                    bend(crouch, -0.7F, -0.7F, 1.55F, 1.55F);
                }
            }
        }

        /** Con R premuto: in guardia. Mentre si carica il braccio trema sempre di più. */
        private void aim(Hero hero) {
            float weight = motion.aim(partialTick);
            if (weight <= 0.01F) {
                return;
            }
            float charge = Math.min(1.0F, motion.chargeTicks(partialTick) / 40.0F);
            float tremble = Mth.sin(age * 2.8F) * 0.03F * charge;
            float pitch = -HALF_PI + model.head.xRot;
            float yaw = model.head.yRot;
            boolean heavy = motion.phase() == Combat.Phase.HEAVY;
            if (hero == Heroes.HULK) {
                float back = 0.9F * charge;
                rotate(model.rightArm, weight, -0.9F + back + tremble, -0.35F, 0.35F + (heavy ? 0.9F * charge : 0.0F));
                rotate(model.leftArm, weight, -1.1F + (heavy ? back : 0.0F), 0.35F, -0.35F - (heavy ? 0.9F * charge : 0.0F));
                bend(weight, -1.2F, -1.2F, rightKnee + 0.2F, leftKnee + 0.2F);
            } else if (hero == Heroes.DOCTOR_STRANGE) {
                float open = 0.35F + 0.35F * charge;
                rotate(model.rightArm, weight, pitch + 0.15F + tremble, yaw - open, 0.0F);
                rotate(model.leftArm, weight, pitch + 0.15F - tremble, yaw + open, 0.0F);
                bend(weight, -0.35F, -0.35F, rightKnee, leftKnee);
            } else if (hero == Heroes.THOR) {
                rotate(model.rightArm, weight, heavy ? -2.6F - 0.3F * charge + tremble : pitch - 0.3F + tremble, yaw, 0.1F);
                weaponTilt = Math.max(weaponTilt, heavy ? weight : 0.0F);
                rotate(model.leftArm, weight, 0.3F, 0.0F, -0.35F);
            } else {
                rotate(model.rightArm, weight, pitch + tremble, yaw, 0.0F);
                rightElbow = Mth.lerp(weight, rightElbow, -0.15F * charge);
                if (heavy) {
                    rotate(model.leftArm, weight, pitch - tremble, yaw, 0.0F);
                    leftElbow = Mth.lerp(weight, leftElbow, -0.15F * charge);
                }
            }
        }

        /** Petto in fuori e braccia indietro mentre l'unibeam si carica; con il raggio aperto tutto il corpo resiste alla spinta. */
        private void chestBeam() {
            float weight = motion.chest(partialTick);
            if (weight > 0.01F) {
                float strain = motion.beam(partialTick) + Math.min(1.0F, motion.chargeTicks(partialTick) / 60.0F) * 0.6F;
                braced(weight, strain);
            }
        }

        private void braced(float weight, float strain) {
            float tremble = Mth.sin(age * 2.9F) * 0.035F * strain;
            rotate(model.rightArm, weight, 0.55F + tremble, 0.0F, 0.75F + tremble);
            rotate(model.leftArm, weight, 0.55F - tremble, 0.0F, -0.75F - tremble);
            rotate(model.rightLeg, weight, -0.25F, 0.0F, 0.12F);
            rotate(model.leftLeg, weight, 0.3F, 0.0F, -0.12F);
            bend(weight, -0.6F, -0.6F, 0.25F, 0.15F);
        }

        private void power() {
            float weight = motion.powerWeight(partialTick);
            if (weight <= 0.0F) {
                return;
            }
            float time = motion.powerAge(partialTick);
            float pitch = -HALF_PI + model.head.xRot;
            float yaw = model.head.yRot;
            switch (motion.power()) {
                case "heavy_repulsor", "web_yank", "eldritch_blast" -> {
                    float recoil = Math.max(0.0F, 1.0F - time / 6.0F) * 0.35F;
                    rotate(model.rightArm, weight, pitch - recoil, yaw - 0.12F, 0.0F);
                    rotate(model.leftArm, weight, pitch - recoil, yaw + 0.12F, 0.0F);
                    bend(weight, -recoil * 1.5F, -recoil * 1.5F, rightKnee, leftKnee);
                }
                case "power_punch", "hulk_punch" -> {
                    // Carica, colpo, ritorno
                    float strike = Mth.clamp(time / 4.0F, 0.0F, 1.0F);
                    rotate(model.rightArm, weight, Mth.lerp(strike, 0.6F, pitch), yaw - 0.15F, 0.0F);
                    rotate(model.leftArm, weight, 0.35F, 0.0F, -0.3F);
                    model.body.yRot = Mth.lerp(weight, model.body.yRot, Mth.lerp(strike, 0.35F, -0.3F));
                    bend(weight, Mth.lerp(strike, -1.6F, 0.0F), -1.1F, rightKnee, leftKnee);
                }
                case "eldritch_bolt" -> {
                    boolean right = (int) (age / 9.0F) % 2 == 0;
                    rotate(right ? model.rightArm : model.leftArm, weight, pitch, yaw, 0.0F);
                    rotate(right ? model.leftArm : model.rightArm, weight, -0.9F, right ? 0.5F : -0.5F, 0.0F);
                }
                case "web_zip", "super_leap" -> {
                    rotate(model.rightArm, weight, -2.8F, 0.0F, 0.15F);
                    rotate(model.leftArm, weight, -2.8F, 0.0F, -0.15F);
                    rotate(model.rightLeg, weight, 0.4F, 0.0F, 0.06F);
                    rotate(model.leftLeg, weight, 0.2F, 0.0F, -0.06F);
                    bend(weight, 0.0F, 0.0F, 0.6F, 0.3F);
                }
                case "seraphim_shield", "cyttorak" -> {
                    float open = Mth.clamp(time / 9.0F, 0.0F, 1.0F);
                    rotate(model.rightArm, weight, pitch, yaw - 0.7F + open * 0.9F, 0.0F);
                    rotate(model.leftArm, weight, pitch, yaw + 0.7F - open * 0.9F, 0.0F);
                    bend(weight, -1.0F * (1.0F - open), -1.0F * (1.0F - open), rightKnee, leftKnee);
                }
                case "portal" -> {
                    // La mano destra disegna il cerchio di scintille, la sinistra tiene l'anello
                    float turn = time * 0.55F;
                    rotate(model.rightArm, weight, pitch + 0.42F * Mth.sin(turn), yaw + 0.42F * Mth.cos(turn), 0.0F);
                    rotate(model.leftArm, weight, pitch, yaw + 0.12F, 0.0F);
                }
                case "ikonn" -> {
                    float turn = Mth.clamp(time / 20.0F, 0.0F, 1.0F) * Mth.PI;
                    rotate(model.rightArm, weight, -HALF_PI - Mth.sin(turn) * 1.3F, 0.0F, 0.3F + turn * 0.35F);
                    rotate(model.leftArm, weight, -HALF_PI - Mth.sin(turn) * 1.3F, 0.0F, -0.3F - turn * 0.35F);
                    bend(weight, -0.4F, -0.4F, 0.2F, 0.2F);
                }
                case "time_stone" -> {
                    // Le mani si incrociano sull'Occhio, poi lo aprono
                    float open = HeroMotion.smooth(Mth.clamp((time - 10.0F) / 12.0F, 0.0F, 1.0F));
                    rotate(model.rightArm, weight, -1.05F, Mth.lerp(open, -0.75F, 0.15F), 0.0F);
                    rotate(model.leftArm, weight, -1.05F, Mth.lerp(open, 0.75F, -0.15F), 0.0F);
                    model.head.xRot = Mth.lerp(weight, model.head.xRot, 0.2F);
                    bend(weight, Mth.lerp(open, -1.2F, -0.5F), Mth.lerp(open, -1.2F, -0.5F), 0.1F, 0.1F);
                }
                case "hulk_out" -> transform(weight, time);
                case "hulk_calm" -> crouchInPain(weight * 0.8F, time);
                case "hulk_clap" -> {
                    float close = HeroMotion.smooth(Mth.clamp((time + 1.0F) / 5.0F, 0.0F, 1.0F));
                    rotate(model.rightArm, weight, pitch, Mth.lerp(close, 1.3F, -0.42F), 0.0F);
                    rotate(model.leftArm, weight, pitch, Mth.lerp(close, -1.3F, 0.42F), 0.0F);
                    bend(weight, 0.0F, 0.0F, 0.2F, 0.2F);
                }
                case "boulder" -> {
                    float throwing = HeroMotion.smooth(Mth.clamp(time / 6.0F, 0.0F, 1.0F));
                    rotate(model.rightArm, weight, Mth.lerp(throwing, -3.1F, -1.1F), 0.0F, 0.05F);
                    rotate(model.leftArm, weight, Mth.lerp(throwing, -3.1F, -1.1F), 0.0F, -0.05F);
                }
                case "roar", "worldbreaker" -> roar(weight, time);
                case "puny_god" -> {
                    // Le braccia seguono la vittima da un fianco all'altro
                    float swing = time / 7.0F;
                    float along = swing - Mth.floor(swing);
                    float side = (Mth.floor(swing) % 2 == 0 ? 1.0F : -1.0F) * Mth.cos(Mth.PI * along);
                    float raise = Mth.sin(Mth.PI * along);
                    rotate(model.rightArm, weight, -1.1F - 1.7F * raise, -0.75F * -side, 0.0F);
                    rotate(model.leftArm, weight, -1.1F - 1.7F * raise, 0.75F * side, 0.0F);
                    model.body.yRot = Mth.lerp(weight, model.body.yRot, 0.6F * side);
                    bend(weight, 0.0F, 0.0F, 0.35F, 0.35F);
                }
                case "spider_sense" -> {
                    model.head.zRot = Mth.lerp(weight, model.head.zRot, 0.18F * Mth.sin(time * 1.4F));
                    rotate(model.rightArm, weight, -0.3F, 0.0F, 0.6F);
                    rotate(model.leftArm, weight, -0.3F, 0.0F, -0.6F);
                    bend(weight, -0.9F, -0.9F, 0.3F, 0.3F);
                }
                case "repulsor", "flamethrower", "rocket", "claw", "nano_lightning", "lightning_bolt", "web_shot", "web_bomb", "web_combo" -> {
                    float recoil = Math.max(0.0F, 1.0F - time / 5.0F) * 0.22F;
                    rotate(model.rightArm, weight, -HALF_PI + model.head.xRot - recoil, model.head.yRot, 0.0F);
                    rightElbow = Mth.lerp(weight, rightElbow, -recoil);
                    if (motion.power().equals("flamethrower")) {
                        rotate(model.leftArm, weight, -HALF_PI + model.head.xRot, model.head.yRot, 0.0F);
                        leftElbow = Mth.lerp(weight, leftElbow, 0.0F);
                    }
                }
                case "emp" -> braced(weight, 0.0F);
                case "laser" -> {
                    rotate(model.rightArm, weight, -HALF_PI, -0.25F, 0.0F);
                    rotate(model.leftArm, weight, -HALF_PI, 0.25F, 0.0F);
                    bend(weight, 0.0F, 0.0F, rightKnee, leftKnee);
                }
                case "lightning_strike" -> {
                    float swing = Math.min(1.0F, time / 6.0F);
                    rotate(model.rightArm, weight, Mth.lerp(swing, -2.7F, -1.35F + model.head.xRot), model.head.yRot, 0.0F);
                }
                case "sky_slam" -> {
                    // Sale con l'arma tesa, la tiene al cielo sotto i fulmini, poi piomba giù a due mani
                    float dive = HeroMotion.smooth(Mth.clamp((time - 44.0F) / 5.0F, 0.0F, 1.0F));
                    raiseWeapon(weight, time);
                    rotate(model.leftArm, weight * dive, -2.6F, 0.35F, 0.0F);
                    rotate(model.rightArm, weight * dive, -2.6F, -0.35F, 0.0F);
                    rotate(model.rightLeg, weight * dive, 0.55F, 0.0F, 0.08F);
                    rotate(model.leftLeg, weight * dive, 0.35F, 0.0F, -0.08F);
                    bend(weight * dive, 0.0F, 0.0F, 0.9F, 0.6F);
                }
                case "overcharge", "storm", "bifrost", "thor_dress" -> raiseWeapon(weight, time);
                case "overcharge_release" -> {
                    rotate(model.rightArm, weight, -0.5F, 0.0F, 1.35F);
                    rotate(model.leftArm, weight, -0.5F, 0.0F, -1.35F);
                    model.head.xRot = Mth.lerp(weight, model.head.xRot, -0.5F);
                    rotate(model.rightLeg, weight, 0.0F, 0.0F, 0.2F);
                    rotate(model.leftLeg, weight, 0.0F, 0.0F, -0.2F);
                    bend(weight, -0.3F, -0.3F, 0.0F, 0.0F);
                }
                default -> { }
            }
        }

        /** Banner si piega in due e si stringe la testa, scosso da spasmi sempre più forti. */
        private void crouchInPain(float weight, float time) {
            float spasm = Mth.sin(time * 1.9F) * 0.07F * Math.min(1.0F, time / 20.0F);
            move(model.head, weight, 0.0F, 3.4F, -4.6F);
            rotate(model.head, weight, 0.75F + spasm, spasm * 2.0F, spasm);
            move(model.body, weight, 0.0F, 3.2F, -4.2F);
            rotate(model.body, weight, 0.5F + spasm * 0.5F, 0.0F, 0.0F);
            move(model.rightArm, weight, -5.0F, 5.0F, -3.4F);
            move(model.leftArm, weight, 5.0F, 5.0F, -3.4F);
            rotate(model.rightArm, weight, -1.5F + spasm, -0.5F, 0.0F);
            rotate(model.leftArm, weight, -1.5F - spasm, 0.5F, 0.0F);
            rotate(model.rightLeg, weight, -0.28F, 0.0F, 0.1F);
            rotate(model.leftLeg, weight, 0.12F, 0.0F, -0.1F);
            bend(weight, -1.5F, -1.5F, 0.55F, 0.35F);
        }

        /** Le braccia spalancate, la testa all'indietro, e l'urlo. */
        private void roar(float weight, float time) {
            float rage = Mth.sin(time * 2.7F) * 0.05F;
            model.head.xRot = Mth.lerp(weight, model.head.xRot, -0.6F + rage);
            model.head.yRot = Mth.lerp(weight, model.head.yRot, 0.0F);
            rotate(model.rightArm, weight, 0.25F + rage, 0.0F, 1.05F + rage);
            rotate(model.leftArm, weight, 0.25F - rage, 0.0F, -1.05F - rage);
            rotate(model.rightLeg, weight, 0.0F, 0.0F, 0.22F);
            rotate(model.leftLeg, weight, 0.0F, 0.0F, -0.22F);
            bend(weight, -1.25F, -1.25F, 0.1F, 0.1F);
        }

        private void transform(float weight, float time) {
            float burst = HeroMotion.smooth(Mth.clamp((time - 38.0F) / 6.0F, 0.0F, 1.0F));
            crouchInPain(weight * (1.0F - burst), time);
            roar(weight * burst, time);
        }

        /** Il braccio destro dritto verso il cielo, che trema mentre i fulmini lo colpiscono. */
        private void raiseWeapon(float weight, float time) {
            float tremble = Mth.sin(time * 2.6F) * 0.035F;
            weaponTilt = Math.max(weaponTilt, weight);
            rotate(model.rightArm, weight, -3.0F + tremble, 0.0F, -0.08F + tremble);
            rotate(model.leftArm, weight, 0.25F, 0.0F, -0.55F - tremble);
            rotate(model.rightLeg, weight, 0.12F, 0.0F, 0.14F);
            rotate(model.leftLeg, weight, -0.16F, 0.0F, -0.14F);
            model.head.xRot = Mth.lerp(weight, model.head.xRot, -0.65F);
            model.head.yRot = Mth.lerp(weight, model.head.yRot, -0.15F);
            bend(weight, 0.0F, -0.55F, 0.1F, 0.22F);
        }

        /**
         * L'atterraggio dei film: ginocchio sinistro e pugno destro a terra, piede destro piantato avanti,
         * braccio sinistro teso indietro. La testa resta bassa un istante, poi si rialza.
         */
        private void land() {
            float weight = motion.landing(partialTick);
            if (weight <= 0.0F) {
                return;
            }
            float lift = HeroMotion.smooth(Mth.clamp((motion.landingAge(partialTick) - 9.0F) / 7.0F, 0.0F, 1.0F));
            move(model.head, weight, -0.6F, 12.6F, -6.2F);
            rotate(model.head, weight, Mth.lerp(lift, 0.75F, -0.15F), 0.0F, 0.0F);
            move(model.body, weight, 0.0F, 12.6F, -5.8F);
            rotate(model.body, weight, 1.08F, 0.0F, 0.0F);
            move(model.rightArm, weight, -5.0F, 14.2F, -4.2F);
            rotate(model.rightArm, weight, -0.18F, 0.0F, 0.06F);
            move(model.leftArm, weight, 5.0F, 13.6F, -4.2F);
            rotate(model.leftArm, weight, 1.75F, 0.0F, -0.62F);
            move(model.rightLeg, weight, -2.2F, 18.0F, 4.0F);
            rotate(model.rightLeg, weight, -1.42F, 0.14F, 0.0F);
            move(model.leftLeg, weight, 2.2F, 17.6F, 4.0F);
            rotate(model.leftLeg, weight, 0.28F, 0.0F, -0.08F);
            bend(weight, 0.0F, -0.12F, 1.42F, 1.28F);
        }

        /** Durante la vestizione le braccia si aprono e lasciano spazio ai pezzi. */
        private void assembly(AssemblyAnimations.Animation animation, float limbAmount) {
            float weight = animation.poseWeight(partialTick);
            float spread = animation.armSpread();
            // Sulla passerella si cammina: le gambe si muovono come sempre
            float standing = weight * Math.max(0.0F, 1.0F - limbAmount * 2.5F);
            rotate(model.rightArm, weight, 0.0F, 0.0F, spread);
            rotate(model.leftArm, weight, 0.0F, 0.0F, -spread);
            rotate(model.rightLeg, standing, 0.0F, 0.0F, 0.0F);
            rotate(model.leftLeg, standing, 0.0F, 0.0F, 0.0F);
            rightElbow = Mth.lerp(weight, rightElbow, 0.0F);
            leftElbow = Mth.lerp(weight, leftElbow, 0.0F);
            rightKnee = Mth.lerp(standing, rightKnee, 0.0F);
            leftKnee = Mth.lerp(standing, leftKnee, 0.0F);
        }

        /** Gli oggetti in mano seguono il braccio intero: con il gomito piegato resterebbero staccati dal guanto. */
        private void straightenHands(Player player) {
            boolean rightHanded = player.getMainArm() == HumanoidArm.RIGHT;
            if (!(rightHanded ? player.getMainHandItem() : player.getOffhandItem()).isEmpty()) {
                rightElbow = 0.0F;
            }
            if (!(rightHanded ? player.getOffhandItem() : player.getMainHandItem()).isEmpty()) {
                leftElbow = 0.0F;
            }
        }
    }
}
