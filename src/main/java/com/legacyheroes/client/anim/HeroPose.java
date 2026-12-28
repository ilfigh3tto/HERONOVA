package com.legacyheroes.client.anim;

import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.Heroes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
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
        Builder pose = new Builder(model, HeroMotion.of(player), partialTick, age);
        if (hero != null) {
            boolean canBend = !player.isPassenger() && !player.isVisuallySwimming() && !player.isSleeping();
            if (canBend) {
                pose.walk(limbSwing, limbAmount);
                pose.fly(hero == Heroes.THOR);
                pose.power(hero == Heroes.THOR);
                pose.land();
            }
        }
        if (assembly != null) {
            pose.assembly(assembly);
        }
        pose.straightenHands(player);
        JOINTS.put(player.getId(), pose.joints());
        if (hero != null && assembly == null) {
            hideSkin(model);
        }
        model.hat.copyFrom(model.head);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightSleeve.copyFrom(model.rightArm);
        model.jacket.copyFrom(model.body);
    }

    /** Sotto il costume completo la pelle non si vede: nasconderla evita che spunti da gomiti e ginocchia piegati. */
    private static void hideSkin(PlayerModel<?> model) {
        model.body.visible = false;
        model.jacket.visible = false;
        model.rightArm.visible = false;
        model.rightSleeve.visible = false;
        model.leftArm.visible = false;
        model.leftSleeve.visible = false;
        model.rightLeg.visible = false;
        model.rightPants.visible = false;
        model.leftLeg.visible = false;
        model.leftPants.visible = false;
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
        private void walk(float limbSwing, float limbAmount) {
            float phase = limbSwing * 0.6662F;
            float amount = Math.min(1.0F, limbAmount);
            rightKnee += amount * (0.12F + 1.0F * Math.max(0.0F, Mth.sin(phase)));
            leftKnee += amount * (0.12F + 1.0F * Math.max(0.0F, -Mth.sin(phase)));
            rightElbow -= amount * 0.7F;
            leftElbow -= amount * 0.7F;
        }

        private void fly(boolean thor) {
            float hover = motion.hover(partialTick);
            if (hover > 0.01F) {
                float sway = Mth.sin(age * 0.09F) * 0.05F;
                rotate(model.rightArm, hover, 0.12F + sway, 0.0F, 0.42F + sway);
                rotate(model.leftArm, hover, 0.12F - sway, 0.0F, -0.42F + sway);
                rotate(model.rightLeg, hover, -0.32F + sway, 0.0F, 0.06F);
                rotate(model.leftLeg, hover, 0.08F - sway, 0.0F, -0.06F);
                bend(hover, -0.35F, -0.35F, 0.62F, 0.3F);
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
            }
        }

        private void power(boolean thor) {
            float weight = motion.powerWeight(partialTick);
            if (weight <= 0.0F) {
                return;
            }
            float time = motion.powerAge(partialTick);
            switch (motion.power()) {
                case "repulsor", "flamethrower", "rocket", "claw", "nano_lightning" -> {
                    float recoil = Math.max(0.0F, 1.0F - time / 5.0F) * 0.22F;
                    rotate(model.rightArm, weight, -HALF_PI + model.head.xRot - recoil, model.head.yRot, 0.0F);
                    rightElbow = Mth.lerp(weight, rightElbow, -recoil);
                    if (motion.power().equals("flamethrower")) {
                        rotate(model.leftArm, weight, -HALF_PI + model.head.xRot, model.head.yRot, 0.0F);
                        leftElbow = Mth.lerp(weight, leftElbow, 0.0F);
                    }
                }
                case "unibeam", "mega_beam", "emp" -> {
                    // Petto in fuori, braccia indietro
                    rotate(model.rightArm, weight, 0.55F, 0.0F, 0.75F);
                    rotate(model.leftArm, weight, 0.55F, 0.0F, -0.75F);
                    rotate(model.rightLeg, weight, -0.25F, 0.0F, 0.12F);
                    rotate(model.leftLeg, weight, 0.3F, 0.0F, -0.12F);
                    bend(weight, -0.6F, -0.6F, 0.25F, 0.15F);
                }
                case "laser" -> {
                    rotate(model.rightArm, weight, -HALF_PI, -0.25F, 0.0F);
                    rotate(model.leftArm, weight, -HALF_PI, 0.25F, 0.0F);
                    bend(weight, 0.0F, 0.0F, rightKnee, leftKnee);
                }
                case "lightning_strike" -> {
                    float swing = Math.min(1.0F, time / 6.0F);
                    rotate(model.rightArm, weight, Mth.lerp(swing, -2.7F, -1.35F + model.head.xRot), model.head.yRot, 0.0F);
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
        private void assembly(AssemblyAnimations.Animation animation) {
            float weight = animation.poseWeight(partialTick);
            float spread = animation.armSpread();
            boolean platform = animation.platform() != null;
            rotate(model.rightArm, weight, 0.0F, 0.0F, spread);
            rotate(model.leftArm, weight, 0.0F, 0.0F, -spread);
            rotate(model.rightLeg, weight, 0.0F, 0.0F, 0.0F);
            rotate(model.leftLeg, weight, 0.0F, 0.0F, 0.0F);
            if (platform) {
                rotate(model.head, weight, 0.0F, 0.0F, 0.0F);
            }
            bend(weight, 0.0F, 0.0F, 0.0F, 0.0F);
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
