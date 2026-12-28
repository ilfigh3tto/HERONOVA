package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.block.SuitGantryBlock;
import com.legacyheroes.block.SuitGantryBlockEntity;
import com.legacyheroes.client.anim.AssemblyAnimations;
import com.legacyheroes.client.anim.AssemblyPaths;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Le parti mobili della piattaforma: botole, quattro bracci robotici a due segmenti, luci e anello di scansione. */
public class SuitGantryRenderer implements BlockEntityRenderer<SuitGantryBlockEntity> {
    private static final ResourceLocation TEXTURE = LegacyHeroes.id("textures/entity/gantry_arm.png");
    private static final float SEGMENT = 1.25F;
    private static final float REST_DEPTH = 2.6F;
    private static final int CYAN = 0x59D8FF;
    private static final Vector3f UP = new Vector3f(0.0F, 1.0F, 0.0F);

    private final ModelPart upper;
    private final ModelPart lower;
    private final ModelPart joint;
    private final ModelPart base;
    private final ModelPart hand;
    private final ModelPart claw;
    private final ModelPart leaf;

    public SuitGantryRenderer(BlockEntityRendererProvider.Context context) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        add(root, "upper", 0, 0, -2.5F, 0.0F, -2.5F, 5.0F, 20.0F, 5.0F);
        add(root, "lower", 20, 0, -2.0F, 0.0F, -2.0F, 4.0F, 20.0F, 4.0F);
        add(root, "joint", 36, 0, -3.5F, -3.5F, -3.5F, 7.0F, 7.0F, 7.0F);
        add(root, "base", 0, 26, -4.5F, -3.0F, -4.5F, 9.0F, 6.0F, 9.0F);
        add(root, "hand", 36, 24, -2.5F, -3.0F, -2.5F, 5.0F, 3.0F, 5.0F);
        add(root, "claw", 36, 14, -1.0F, 0.0F, -1.0F, 2.0F, 6.0F, 2.0F);
        add(root, "leaf", 0, 42, -3.0F, 0.0F, -6.0F, 6.0F, 1.0F, 12.0F);
        ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        upper = baked.getChild("upper");
        lower = baked.getChild("lower");
        joint = baked.getChild("joint");
        base = baked.getChild("base");
        hand = baked.getChild("hand");
        claw = baked.getChild("claw");
        leaf = baked.getChild("leaf");
    }

    private static void add(PartDefinition root, String name, int u, int v, float x, float y, float z, float width, float height, float depth) {
        root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, width, height, depth), PartPose.ZERO);
    }

    @Override
    public void render(SuitGantryBlockEntity gantry, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        AssemblyAnimations.Animation animation = AssemblyAnimations.onPlatform(gantry.getBlockPos());
        float time = gantry.getLevel().getGameTime() % 24_000L + partialTick;
        poseStack.pushPose();
        // Da qui l'origine è ai piedi di chi viene vestito
        poseStack.translate(0.5, SuitGantryBlock.HEIGHT, 0.5);
        float open = 0.0F;
        if (animation != null) {
            float age = animation.forwardAge(partialTick);
            open = AssemblyPaths.hatch(age, animation.duration());
            int light = LightTexture.pack(Math.max(11, LightTexture.block(packedLight)), LightTexture.sky(packedLight));
            for (int arm = 0; arm < AssemblyPaths.ARMS; arm++) {
                Vector3f corner = AssemblyPaths.corner(arm, animation.yaw());
                hatch(poseStack, buffers, corner, open, light);
                arm(poseStack, buffers, corner, AssemblyPaths.arm(arm, age, animation.yaw()), light, time);
            }
        }
        lights(poseStack, buffers, time, open, animation, partialTick);
        poseStack.popPose();
    }

    // ------------------------------------------------------------ Botole

    private void hatch(PoseStack poseStack, MultiBufferSource buffers, Vector3f corner, float open, int light) {
        if (open <= 0.0F) {
            return;
        }
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        for (int side = -1; side <= 1; side += 2) {
            poseStack.pushPose();
            poseStack.translate(corner.x + side * (0.1875F + 0.24F * open), -0.03F, corner.z);
            leaf.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }
        // Il fondo buio del pozzo
        float half = 0.36F * open;
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer dark = buffers.getBuffer(RenderType.debugQuads());
        float y = 0.004F;
        dark.vertex(matrix, corner.x - half, y, corner.z - 0.36F).color(6, 9, 13, 255).endVertex();
        dark.vertex(matrix, corner.x - half, y, corner.z + 0.36F).color(6, 9, 13, 255).endVertex();
        dark.vertex(matrix, corner.x + half, y, corner.z + 0.36F).color(6, 9, 13, 255).endVertex();
        dark.vertex(matrix, corner.x + half, y, corner.z - 0.36F).color(6, 9, 13, 255).endVertex();
        EffectTypes.ring(buffers.getBuffer(EffectTypes.GLOW), new Matrix4f(matrix).translate(corner.x, 0.0F, corner.z),
                0.012F, 0.5F, 0.07F, CYAN, 0.6F * open);
    }

    // ------------------------------------------------------------ Braccio

    private void arm(PoseStack poseStack, MultiBufferSource buffers, Vector3f corner, AssemblyPaths.ArmState state, int light, float time) {
        Vector3f tip = new Vector3f(state.tip());
        float extension = Mth.clamp((tip.y + 0.9F) / 0.9F, 0.0F, 1.0F);
        if (extension <= 0.0F) {
            return;
        }
        extension = extension * extension * (3.0F - 2.0F * extension);
        Vector3f shoulder = new Vector3f(corner.x, Mth.lerp(extension, -REST_DEPTH, 0.12F), corner.z);
        Vector3f reach = new Vector3f(tip).sub(shoulder);
        float distance = Mth.clamp(reach.length(), 0.2F, SEGMENT * 2.0F - 0.02F);
        Vector3f direction = reach.normalize();
        tip = new Vector3f(direction).mul(distance).add(shoulder);

        // Il gomito si piega sempre in fuori e verso l'alto, mai addosso a chi viene vestito
        Vector3f pole = new Vector3f(corner).normalize().mul(0.9F).add(0.0F, 0.75F, 0.0F);
        pole.sub(new Vector3f(direction).mul(pole.dot(direction)));
        if (pole.lengthSquared() < 1.0E-4F) {
            pole.set(corner.x, 0.0F, corner.z);
        }
        float rise = Mth.sqrt(Math.max(0.0F, SEGMENT * SEGMENT - distance * distance / 4.0F));
        Vector3f elbow = new Vector3f(direction).mul(distance / 2.0F).add(shoulder).add(pole.normalize().mul(rise));

        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        piece(poseStack, consumer, base, shoulder, UP, light);
        piece(poseStack, consumer, upper, shoulder, new Vector3f(elbow).sub(shoulder), light);
        piece(poseStack, consumer, joint, elbow, new Vector3f(tip).sub(elbow), light);
        Vector3f forearm = new Vector3f(tip).sub(elbow).normalize();
        piece(poseStack, consumer, lower, elbow, forearm, light);
        hand(poseStack, consumer, tip, forearm, state, light, time);

        if (state.working()) {
            // La saldatura: un lampo irregolare proprio sulla punta
            float flash = 0.5F + 0.5F * Mth.sin(time * 9.7F) * Mth.sin(time * 5.1F);
            Matrix4f matrix = new Matrix4f(poseStack.last().pose()).translate(tip);
            for (int i = 0; i < 3; i++) {
                EffectTypes.disc(buffers.getBuffer(EffectTypes.GLOW), new Matrix4f(matrix).rotateX(i * 1.05F).rotateZ(i * 1.57F),
                        0.0F, 0.22F + 0.25F * flash, 0xFFE2A0, 0.55F + 0.45F * flash);
            }
        }
    }

    private void hand(PoseStack poseStack, VertexConsumer consumer, Vector3f tip, Vector3f direction, AssemblyPaths.ArmState state,
                      int light, float time) {
        poseStack.pushPose();
        poseStack.translate(tip.x, tip.y, tip.z);
        poseStack.mulPose(new Quaternionf().rotationTo(UP, direction));
        if (state.working()) {
            // L'avvitatore gira
            poseStack.mulPose(Axis.YP.rotation(time * 1.4F));
        }
        hand.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY);
        float grip = state.carrying() ? 0.25F : state.working() ? 0.05F : 0.65F;
        for (int i = 0; i < 3; i++) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotation(Mth.TWO_PI * i / 3.0F));
            poseStack.translate(0.0F, 0.0F, 0.11F);
            poseStack.mulPose(Axis.XP.rotation(grip));
            claw.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    private static void piece(PoseStack poseStack, VertexConsumer consumer, ModelPart part, Vector3f position, Vector3f direction, int light) {
        poseStack.pushPose();
        poseStack.translate(position.x, position.y, position.z);
        poseStack.mulPose(new Quaternionf().rotationTo(UP, new Vector3f(direction).normalize()));
        part.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }

    // ------------------------------------------------------------ Luci

    private static void lights(PoseStack poseStack, MultiBufferSource buffers, float time, float open,
                               AssemblyAnimations.Animation animation, float partialTick) {
        VertexConsumer consumer = buffers.getBuffer(EffectTypes.GLOW);
        Matrix4f matrix = poseStack.last().pose();
        float pulse = 0.5F + 0.5F * Mth.sin(time * 0.08F);
        float strength = 0.25F + 0.2F * pulse + 0.5F * open;
        EffectTypes.ring(consumer, matrix, 0.012F, 0.44F, 0.06F, CYAN, strength);
        EffectTypes.ring(consumer, matrix, 0.014F, 0.72F, 0.025F, CYAN, strength * 0.6F);
        Matrix4f turning = new Matrix4f(matrix).rotateY(time * 0.03F);
        for (int i = 0; i < 6; i++) {
            float angle = Mth.TWO_PI * i / 6.0F;
            EffectTypes.disc(consumer, new Matrix4f(turning).translate(Mth.cos(angle) * 0.58F, 0.0F, Mth.sin(angle) * 0.58F),
                    0.016F, 0.07F, CYAN, 0.35F + 0.5F * open);
        }
        if (animation == null) {
            return;
        }
        // Scansione del corpo prima che arrivino i pezzi, e di nuovo alla fine
        float age = animation.age(partialTick);
        float scan = Math.max(sweep(age, 0.0F, 26.0F), sweep(age, animation.duration() - 22.0F, 20.0F));
        if (scan > 0.0F) {
            float height = 1.95F * (1.0F - Math.abs(1.0F - 2.0F * scan));
            EffectTypes.ring(consumer, matrix, height, 0.62F, 0.05F, CYAN, 0.9F);
            EffectTypes.disc(consumer, matrix, height, 0.62F, CYAN, 0.22F);
        }
    }

    private static float sweep(float age, float start, float length) {
        float progress = (age - start) / length;
        return progress > 0.0F && progress < 1.0F ? progress : 0.0F;
    }
}
