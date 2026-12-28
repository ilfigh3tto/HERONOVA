package com.legacyheroes.client.render;

import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.hero.Attack;
import com.legacyheroes.hero.Combat;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.ThorHero;
import com.legacyheroes.item.MjolnirItem;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.network.BeamStyle;
import com.legacyheroes.registry.ModItems;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** L'energia che si raccoglie nelle mani, nelle armi o nel petto mentre si carica un colpo: ogni eroe la mostra a modo suo. */
public final class ChargeEffects {
    private static final int REPULSOR = 0x58CCFF;
    private static final int WEB = 0xF2F6FA;
    private static final int GAMMA = 0x5BFF3A;

    /** Dove sono le mani e da che parte guarda chi carica. */
    private record Stance(Vec3 shoulders, Vec3 look, Vec3 right, float scale, boolean ownEyes) {
        private static Stance of(Player player, Hero hero, float partialTick, boolean ownEyes) {
            Vec3 right = Vec3.directionFromRotation(0.0F, player.getViewYRot(partialTick) + 90.0F);
            return new Stance(player.getEyePosition(partialTick).add(0.0, ownEyes ? -0.42 : -0.32, 0.0), player.getViewVector(partialTick),
                    right, hero.scale(player), ownEyes);
        }

        private Vec3 palm(int side) {
            return shoulders.add(look.scale((ownEyes ? 0.82 : 0.78) * scale)).add(right.scale(0.34 * side * scale));
        }

        /** I pugni tirati indietro di Hulk. */
        private Vec3 fist(int side) {
            return shoulders.add(look.scale(ownEyes ? 0.9 : 0.1)).add(right.scale(side * (ownEyes ? 0.7 : 0.62) * scale)).add(0.0, (ownEyes ? -0.2 : -0.45) * scale, 0.0);
        }
    }

    private ChargeEffects() {
    }

    private static float charge(Player player, Hero hero, HeroMotion motion, float partialTick) {
        Attack attack = motion.phase().isCharging() ? hero.attack(player, motion.phase()) : null;
        return attack == null || attack.isContinuous() ? 0.0F : attack.charge(motion.chargeTicks(partialTick));
    }

    // ------------------------------------------------------------ Scintille e particelle, a ogni tick

    public static void tick(Player player, Hero hero) {
        HeroMotion motion = HeroMotion.of(player);
        float charge = charge(player, hero, motion, 0.0F);
        if (charge <= 0.02F || player.isInvisible()) {
            return;
        }
        boolean ownEyes = player == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        Stance stance = Stance.of(player, hero, 1.0F, ownEyes);
        Level level = player.level();
        RandomSource random = level.random;
        boolean heavy = motion.phase() == Combat.Phase.HEAVY;
        if (hero == Heroes.THOR) {
            boolean golden = ThorHero.isOvercharged(player) || player.getMainHandItem().is(ModItems.STORMBREAKER.get()) && charge > 0.7F;
            for (int hand = 0; hand < 2; hand++) {
                boolean armed = player.getItemInHand(hand == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND).getItem() instanceof MjolnirItem;
                if (!armed && hand == 1) {
                    continue;
                }
                Vec3 weapon = heavy && !ownEyes && hand == 0 ? ThorHero.weaponTip(player) : stance.palm(hand == 0 ? 1 : -1).add(0.0, ownEyes ? 0.2 : 0.1, 0.0);
                int arcs = 1 + Math.round(3.0F * charge);
                for (int i = 0; i < arcs; i++) {
                    // Fulmini che corrono attorno alla testa dell'arma
                    BeamRenderer.add(golden ? BeamStyle.GOLD_SPARK : BeamStyle.SPARK, scatter(weapon, 0.42, random), scatter(weapon, 0.42, random));
                }
                if (charge > 0.5F && random.nextInt(3) == 0) {
                    BeamRenderer.add(golden ? BeamStyle.GOLD_SPARK : BeamStyle.SPARK, scatter(weapon, 0.2, random), scatter(weapon, 1.3, random));
                }
            }
        } else if (hero == Heroes.IRON_MAN) {
            Vec3 target = motion.phase() == Combat.Phase.CHEST ? stance.shoulders().add(0.0, -0.1, 0.0).add(stance.look().scale(0.3)) : stance.palm(1);
            for (int i = 0; i < 1 + Math.round(2.0F * charge); i++) {
                Vec3 from = scatter(target, 0.9 + 0.7 * charge, random);
                Vec3 pull = target.subtract(from).scale(0.13);
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, from.x, from.y, from.z, pull.x * 6.0, pull.y * 6.0, pull.z * 6.0);
            }
        } else if (hero == Heroes.HULK) {
            // Il terreno trema: schegge e polvere si staccano attorno ai piedi
            BlockState ground = level.getBlockState(player.blockPosition().below());
            for (int i = 0; i < Math.round(4.0F * charge) && !ground.isAir(); i++) {
                double angle = random.nextDouble() * Mth.TWO_PI;
                double distance = 0.8 + random.nextDouble() * 1.6;
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), player.getX() + Math.cos(angle) * distance, player.getY() + 0.1,
                        player.getZ() + Math.sin(angle) * distance, 0.0, 2.0 + 5.0 * charge, 0.0);
            }
        } else if (hero == Heroes.DOCTOR_STRANGE && random.nextFloat() < charge) {
            Vec3 palm = stance.palm(random.nextBoolean() ? 1 : -1);
            level.addParticle(ParticleTypes.SMALL_FLAME, palm.x + random.nextGaussian() * 0.3, palm.y + random.nextGaussian() * 0.3, palm.z + random.nextGaussian() * 0.3,
                    0.0, 0.02, 0.0);
        }
    }

    private static Vec3 scatter(Vec3 center, double radius, RandomSource random) {
        return center.add(random.nextGaussian() * radius * 0.6, random.nextGaussian() * radius * 0.6, random.nextGaussian() * radius * 0.6);
    }

    // ------------------------------------------------------------ Disegno

    static void draw(Player player, Matrix4f view, Vec3 camera, MultiBufferSource buffers, float partialTick, Camera eye) {
        Hero hero = Heroes.wornBy(player);
        if (hero == null || player.isInvisible()) {
            return;
        }
        HeroMotion motion = HeroMotion.of(player);
        float time = player.tickCount + partialTick;
        Stance stance = Stance.of(player, hero, partialTick, eye.getEntity() == player && !eye.isDetached());
        float charge = charge(player, hero, motion, partialTick);
        if (hero == Heroes.DOCTOR_STRANGE) {
            mystic(player, motion, stance, view, camera, buffers, partialTick, charge, time);
            return;
        }
        if (hero == Heroes.IRON_MAN) {
            float beam = motion.beam(partialTick);
            if (beam > 0.0F) {
                chestBeam(player, stance, view, camera, buffers, partialTick, beam, motion.beamAge(partialTick), time);
            }
        }
        if (charge <= 0.02F) {
            return;
        }
        boolean heavy = motion.phase() == Combat.Phase.HEAVY;
        if (motion.phase() == Combat.Phase.CHEST) {
            Vec3 chest = stance.shoulders().add(0.0, stance.ownEyes() ? -0.35 : -0.12, 0.0).add(stance.look().scale(0.28 * stance.scale()));
            core(buffers, at(view, camera, chest), stance.look(), REPULSOR, charge * 1.25F, stance.scale() * (stance.ownEyes() ? 0.7F : 1.5F), time);
        } else if (hero == Heroes.IRON_MAN) {
            for (int side = heavy ? -1 : 1; side <= 1; side += 2) {
                core(buffers, at(view, camera, stance.palm(side)), stance.look(), REPULSOR, charge, stance.scale(), time + side * 9.0F);
            }
        } else if (hero == Heroes.THOR) {
            int color = ThorHero.isOvercharged(player) ? 0xFFC030 : 0x86A8FF;
            Vec3 weapon = heavy && !stance.ownEyes() ? ThorHero.weaponTip(player) : stance.palm(1).add(0.0, 0.12, 0.0);
            core(buffers, at(view, camera, weapon), stance.look(), color, charge, 1.25F, time);
        } else if (hero == Heroes.SPIDER_MAN) {
            for (int side = heavy ? -1 : 1; side <= 1; side += 2) {
                webBall(buffers, at(view, camera, stance.palm(side)), charge, time + side * 20.0F);
            }
        } else if (hero == Heroes.HULK) {
            for (int side = heavy ? -1 : 1; side <= 1; side += 2) {
                rage(buffers, at(view, camera, stance.fist(side)), charge, stance.scale(), time + side * 5.0F);
            }
            Matrix4f feet = at(view, camera, player.getPosition(partialTick).add(0.0, 0.05, 0.0));
            float pull = 1.0F - (time * 0.05F) % 1.0F;
            EffectTypes.ring(EffectTypes.glow(buffers), feet, 0.0F, 0.6F + 2.4F * pull, 0.12F, GAMMA, 0.7F * charge * (1.0F - pull));
        }
    }

    /** Un nucleo bianco, un alone, anelli che si stringono e raggi di luce che lo attraversano. */
    private static void core(MultiBufferSource buffers, Matrix4f spot, Vec3 look, int color, float charge, float scale, float time) {
        VertexConsumer glow = EffectTypes.glow(buffers);
        float pulse = 1.0F + 0.12F * Mth.sin(time * 1.9F);
        float size = (0.07F + 0.2F * charge) * scale * pulse;
        Matrix4f plane = facing(spot, look);
        for (int i = 0; i < 3; i++) {
            Matrix4f turned = new Matrix4f(spot).rotateX(i * 1.05F).rotateZ(i * 1.57F);
            EffectTypes.disc(glow, turned, 0.0F, size * 1.9F, color, 0.3F + 0.35F * charge);
            EffectTypes.disc(glow, turned, 0.0F, size * 0.8F, 0xFFFFFF, 0.5F + 0.5F * charge);
        }
        for (int i = 0; i < 3; i++) {
            float gather = 1.0F - (time * 0.07F + i / 3.0F) % 1.0F;
            EffectTypes.ring(glow, plane, 0.0F, size + 0.42F * gather * scale, 0.018F * scale, color, charge * (1.0F - gather));
        }
        // Raggi obliqui che ruotano, come una lente colpita dalla luce
        for (int i = 0; i < 6; i++) {
            float angle = time * 0.05F + i * 1.047F;
            float reach = size * (2.0F + 2.6F * charge * (0.6F + 0.4F * Mth.sin(time * 0.7F + i * 2.0F)));
            streak(glow, plane, 0.0F, 0.0F, 0.0F, Mth.cos(angle) * reach, 0.0F, Mth.sin(angle) * reach, 0.012F * scale, color, 0.7F * charge);
        }
    }

    /** Il filo si avvolge su sé stesso davanti al polso finché diventa un proiettile. */
    private static void webBall(MultiBufferSource buffers, Matrix4f spot, float charge, float time) {
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        float radius = 0.05F + 0.13F * charge;
        for (int i = 0; i < 4 + Math.round(8.0F * charge); i++) {
            Matrix4f loop = new Matrix4f(spot).rotateY(time * 0.35F + i * 1.3F).rotateX(i * 0.9F + time * 0.12F);
            EffectTypes.ring(veil, loop, 0.0F, radius * (0.7F + 0.3F * ((i * 7) % 5) / 4.0F), 0.008F, WEB, 0.95F);
        }
        for (int i = 0; i < 5; i++) {
            float angle = time * 0.3F + i * 1.2566F;
            float reach = 0.3F * (1.0F - (time * 0.1F + i * 0.2F) % 1.0F);
            streak(veil, spot, 0.0F, 0.0F, 0.0F, Mth.cos(angle) * reach, Mth.sin(angle * 1.7F) * reach, Mth.sin(angle) * reach, 0.006F, WEB, charge);
        }
    }

    /** Il pugno di Hulk: luce gamma che ribolle e onde d'aria compressa. */
    private static void rage(MultiBufferSource buffers, Matrix4f spot, float charge, float scale, float time) {
        VertexConsumer glow = EffectTypes.glow(buffers);
        for (int i = 0; i < 4; i++) {
            Matrix4f turned = new Matrix4f(spot).rotateX(i * 0.8F + time * 0.05F).rotateZ(i * 1.3F);
            EffectTypes.disc(glow, turned, 0.0F, (0.25F + 0.3F * charge) * scale, GAMMA, 0.22F + 0.3F * charge);
            float beat = (time * 0.09F + i * 0.25F) % 1.0F;
            EffectTypes.ring(glow, turned, 0.0F, (0.2F + 0.5F * beat) * scale, 0.02F * scale, 0xC8FFB0, charge * (1.0F - beat));
        }
    }

    private static void mystic(Player player, HeroMotion motion, Stance stance, Matrix4f view, Vec3 camera, MultiBufferSource buffers,
                               float partialTick, float charge, float time) {
        boolean shield = SuitData.isShielded(player.getItemBySlot(EquipmentSlot.CHEST));
        float strength = Math.max(motion.aim(partialTick), shield ? 1.0F : 0.0F);
        boolean ownEyes = stance.ownEyes();
        if (strength > 0.02F) {
            float size = shield ? (ownEyes ? 0.5F : 0.78F) : 0.3F + 0.45F * charge;
            for (int side = -1; side <= 1; side += 2) {
                Vec3 hand = stance.shoulders().add(stance.look().scale(shield ? 0.95 : 0.85)).add(stance.right().scale(side * (shield ? 0.62 : 0.36 + 0.2 * charge)));
                Vec3 normal = stance.look().add(stance.right().scale(side * 0.25));
                EffectRenderer.mandala(buffers, facing(at(view, camera, hand), normal), size * strength, time + side * 40.0F, ORANGE, strength * (ownEyes ? 0.6F : 1.0F));
            }
            // Caricando a fondo un terzo cerchio, enorme, si apre davanti ai palmi
            if (charge > 0.35F && motion.phase() == Combat.Phase.HEAVY) {
                float grow = (charge - 0.35F) / 0.65F;
                Vec3 front = stance.shoulders().add(stance.look().scale(1.5));
                EffectRenderer.mandala(buffers, facing(at(view, camera, front), stance.look()), 1.35F * grow, -time * 1.4F, 0xFFC860, grow * (ownEyes ? 0.35F : 0.9F));
            }
        }
        if (motion.power().equals("time_stone")) {
            EffectRenderer.timeRings(buffers, at(view, camera, player.getPosition(partialTick)), motion.powerWeight(partialTick), time);
        }
    }

    // ------------------------------------------------------------ Unibeam

    private static void chestBeam(Player player, Stance stance, Matrix4f view, Vec3 camera, MultiBufferSource buffers, float partialTick,
                                  float power, float age, float time) {
        Vec3 look = stance.look();
        Vec3 start = stance.shoulders().add(0.0, stance.ownEyes() ? -0.3 : -0.12, 0.0).add(look.scale((stance.ownEyes() ? 0.5 : 0.28) * stance.scale()));
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 far = eye.add(look.scale(64.0));
        Vec3 end = player.level().clip(new ClipContext(eye, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        float length = (float) start.distanceTo(end);
        Matrix4f along = facing(at(view, camera, start), end.subtract(start));
        VertexConsumer veil = buffers.getBuffer(EffectTypes.VEIL);
        VertexConsumer glow = EffectTypes.glow(buffers);
        float radius = 0.2F * power * (1.0F + 0.08F * Mth.sin(time * 2.7F));
        // Il fascio è fatto di strisce rivolte verso chi guarda, sfumate ai lati, con pulsazioni che corrono in avanti
        Matrix4f matrix = new Matrix4f(view);
        int pieces = Mth.clamp(Mth.ceil(length * 1.2F), 4, 56);
        for (int i = 0; i < pieces; i++) {
            Vec3 from = start.lerp(end, (double) i / pieces).subtract(camera);
            Vec3 to = start.lerp(end, (i + 1.0) / pieces).subtract(camera);
            float near = radius * (1.0F + 0.16F * Mth.sin(i * 0.85F - time * 1.9F) + 0.25F * i / pieces);
            float wide = radius * (1.0F + 0.16F * Mth.sin((i + 1) * 0.85F - time * 1.9F) + 0.25F * (i + 1) / pieces);
            BeamRenderer.taper(veil, matrix, from, to, near * 3.6F, wide * 3.6F, 0x1C6FE0, 0.6F);
            BeamRenderer.taper(glow, matrix, from, to, near * 3.2F, wide * 3.2F, REPULSOR, 0.75F);
            BeamRenderer.taper(glow, matrix, from, to, near * 1.9F, wide * 1.9F, 0x9CE4FF, 0.85F);
            BeamRenderer.taper(glow, matrix, from, to, radius * 1.1F, radius * 1.1F, 0xFFFFFF, 1.0F);
        }
        // Due nastri di energia si avvitano attorno al raggio, e anelli corrono verso il bersaglio
        for (int ribbon = 0; ribbon < 2; ribbon++) {
            int steps = Math.min(200, Mth.ceil(length * 4.0F));
            for (int i = 0; i < steps; i++) {
                float from = length * i / steps;
                float to = length * (i + 1) / steps;
                float first = from * 1.9F - time * 1.1F + ribbon * Mth.PI;
                float second = to * 1.9F - time * 1.1F + ribbon * Mth.PI;
                float reach = radius * 1.9F;
                EffectTypes.vertex(glow, along, Mth.cos(first) * reach, from, Mth.sin(first) * reach, 0xC8F4FF, 0.9F);
                EffectTypes.vertex(glow, along, Mth.cos(second) * reach, to, Mth.sin(second) * reach, 0xC8F4FF, 0.9F);
                EffectTypes.vertex(glow, along, Mth.cos(second) * reach * 1.18F, to, Mth.sin(second) * reach * 1.18F, REPULSOR, 0.0F);
                EffectTypes.vertex(glow, along, Mth.cos(first) * reach * 1.18F, from, Mth.sin(first) * reach * 1.18F, REPULSOR, 0.0F);
            }
        }
        for (float along2 = age * 1.7F % 5.0F; along2 < length; along2 += 5.0F) {
            EffectTypes.ring(glow, along, along2, radius * 2.3F, 0.05F * power, REPULSOR, 0.7F);
        }
        Matrix4f muzzle = facing(at(view, camera, start), look);
        EffectTypes.disc(glow, muzzle, 0.03F, radius * 3.6F, 0xDFF8FF, 0.9F);
        Matrix4f impact = at(view, camera, end.subtract(look.scale(0.05)));
        for (int i = 0; i < 3; i++) {
            EffectTypes.disc(glow, new Matrix4f(impact).rotateX(i * 1.05F).rotateZ(i * 1.57F), 0.0F, radius * (4.2F + Mth.sin(time * 3.1F + i)), 0xDFF8FF, 0.8F);
        }
        float ripple = age * 0.14F % 1.0F;
        EffectTypes.ring(glow, facing(impact, look), 0.0F, radius * 2.0F + 2.2F * ripple * power, 0.09F, REPULSOR, 1.0F - ripple);
    }

    private static Matrix4f at(Matrix4f view, Vec3 camera, Vec3 position) {
        return EffectRenderer.at(view, camera, position);
    }

    private static Matrix4f facing(Matrix4f matrix, Vec3 direction) {
        return EffectRenderer.facing(matrix, direction);
    }

    private static void streak(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float dx, float dy, float dz, float width, int color, float alpha) {
        EffectRenderer.streak(consumer, matrix, x, y, z, dx, dy, dz, width, color, alpha);
    }

    private static final int ORANGE = EffectRenderer.ORANGE;
}
