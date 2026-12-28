package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.block.SuitGantryBlock;
import com.legacyheroes.block.SuitGantryBlockEntity;
import com.legacyheroes.client.anim.AssemblyAnimations;
import com.legacyheroes.client.anim.AssemblyPaths;
import com.legacyheroes.client.anim.HeroMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Le parti mobili della piattaforma: botole, quattro bracci porta-pezzi e due avvitatori più piccoli, luci e scansione.
 * Ogni braccio ha due segmenti di uguale lunghezza e un gomito calcolato con la cinematica inversa; la mano insegue
 * il suo obiettivo con un leggero ritardo, così i movimenti restano fluidi anche quando chi viene vestito cammina.
 */
public class SuitGantryRenderer implements BlockEntityRenderer<SuitGantryBlockEntity> {
    private static final ResourceLocation TEXTURE = LegacyHeroes.id("textures/entity/gantry_arm.png");
    private static final float SEGMENT = 1.25F;
    private static final float REST_DEPTH = 2.7F;
    private static final float FOLLOW_SPEED = 0.55F;
    private static final int CYAN = 0x59D8FF;
    private static final int WELD = 0xFFE2A0;
    private static final Vector3f UP = new Vector3f(0.0F, 1.0F, 0.0F);
    // Zone della texture: metallo giallo, acciaio, scuro, gomma, cromo, rame
    private static final int[] YELLOW = {0, 0};
    private static final int[] STEEL = {24, 0};
    private static final int[] DARK = {0, 24};
    private static final int[] RUBBER = {24, 24};
    private static final int[] CHROME = {48, 0};
    private static final int[] COPPER = {48, 24};

    /** Posizione attuale delle mani, conservata nel blocco fra un disegno e l'altro. */
    private static final class Rig {
        private final Vector3f[] tips = new Vector3f[AssemblyPaths.ARMS];
        private float lastTime;

        private Rig() {
            for (int i = 0; i < tips.length; i++) {
                Vector3f outlet = AssemblyPaths.outlet(i);
                tips[i] = new Vector3f(outlet.x, AssemblyPaths.REST_HEIGHT, outlet.z);
            }
        }
    }

    private final ModelPart base;
    private final ModelPart upper;
    private final ModelPart rod;
    private final ModelPart elbow;
    private final ModelPart lower;
    private final ModelPart extension;
    private final ModelPart wrist;
    private final ModelPart finger;
    private final ModelPart fingertip;
    private final ModelPart drill;
    private final ModelPart leaf;

    public SuitGantryRenderer(BlockEntityRendererProvider.Context context) {
        base = build(part -> part
                .box(DARK, -3.0F, -2.5F, -3.0F, 6.0F, 2.0F, 6.0F)
                .box(YELLOW, -2.0F, -0.5F, -2.0F, 4.0F, 2.0F, 4.0F)
                .box(STEEL, -2.6F, 0.4F, -0.8F, 5.2F, 1.6F, 1.6F));
        upper = build(part -> part
                .box(YELLOW, -2.1F, 0.0F, -0.9F, 1.0F, 19.0F, 1.8F)
                .box(YELLOW, 1.1F, 0.0F, -0.9F, 1.0F, 19.0F, 1.8F)
                .box(DARK, -1.1F, 3.0F, -0.5F, 2.2F, 0.8F, 1.0F)
                .box(DARK, -1.1F, 9.5F, -0.5F, 2.2F, 0.8F, 1.0F)
                .box(DARK, -1.1F, 16.0F, -0.5F, 2.2F, 0.8F, 1.0F)
                .box(CHROME, -0.6F, 1.5F, 1.0F, 1.2F, 8.0F, 1.2F)
                .box(RUBBER, -0.4F, 1.0F, -1.8F, 0.8F, 17.5F, 0.8F));
        rod = build(part -> part.box(STEEL, -0.3F, 0.0F, -0.3F, 0.6F, 9.5F, 0.6F));
        elbow = build(part -> part
                .box(STEEL, -2.7F, -0.8F, -0.8F, 5.4F, 1.6F, 1.6F)
                .box(DARK, -1.0F, -1.5F, -1.5F, 2.0F, 3.0F, 3.0F)
                .box(YELLOW, -2.9F, -1.3F, -1.3F, 0.8F, 2.6F, 2.6F)
                .box(YELLOW, 2.1F, -1.3F, -1.3F, 0.8F, 2.6F, 2.6F));
        lower = build(part -> part
                .box(STEEL, -0.9F, 0.0F, -0.9F, 1.8F, 11.0F, 1.8F)
                .box(YELLOW, -1.2F, 2.0F, -1.2F, 2.4F, 3.0F, 2.4F)
                .box(DARK, -1.1F, 10.0F, -1.1F, 2.2F, 1.4F, 2.2F)
                .box(RUBBER, -0.3F, 0.5F, -1.6F, 0.6F, 13.0F, 0.6F));
        extension = build(part -> part.box(CHROME, -0.6F, 11.0F, -0.6F, 1.2F, 7.6F, 1.2F));
        wrist = build(part -> part
                .box(DARK, -1.3F, -2.4F, -1.3F, 2.6F, 1.4F, 2.6F)
                .box(STEEL, -0.8F, -1.0F, -0.8F, 1.6F, 0.6F, 1.6F)
                .box(DARK, -1.6F, -0.4F, -1.6F, 3.2F, 0.7F, 3.2F));
        finger = build(part -> part.box(STEEL, -0.45F, 0.0F, -0.45F, 0.9F, 2.6F, 0.9F));
        fingertip = build(part -> part.box(DARK, -0.35F, 0.0F, -0.35F, 0.7F, 2.2F, 0.7F));
        drill = build(part -> part
                .box(COPPER, -0.7F, 0.2F, -0.7F, 1.4F, 1.2F, 1.4F)
                .box(CHROME, -0.3F, 1.4F, -0.3F, 0.6F, 3.0F, 0.6F));
        leaf = build(part -> part
                .box(DARK, -3.0F, 0.0F, -6.0F, 6.0F, 0.6F, 12.0F)
                .box(YELLOW, -0.6F, 0.6F, -2.0F, 1.2F, 0.3F, 4.0F));
    }

    /** Raccoglie le scatole di una parte del braccio. */
    private static final class Boxes {
        private CubeListBuilder cubes = CubeListBuilder.create();

        private Boxes box(int[] material, float x, float y, float z, float width, float height, float depth) {
            cubes = cubes.texOffs(material[0], material[1]).addBox(x, y, z, width, height, depth);
            return this;
        }
    }

    private static ModelPart build(UnaryOperator<Boxes> shape) {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("part", shape.apply(new Boxes()).cubes, PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    @Override
    public void render(SuitGantryBlockEntity gantry, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        float time = gantry.getLevel().getGameTime() % 24_000L + partialTick;
        Rig rig = gantry.animation instanceof Rig existing ? existing : new Rig();
        gantry.animation = rig;
        float elapsed = Mth.clamp(time - rig.lastTime, 0.0F, 3.0F);
        rig.lastTime = time;

        Vec3 center = SuitGantryBlock.standingPoint(gantry.getBlockPos());
        AssemblyAnimations.Animation animation = null;
        LivingEntity wearer = null;
        double nearest = 6.0;
        for (var entry : AssemblyAnimations.onGantries(gantry.getLevel())) {
            double distance = entry.getKey().getPosition(partialTick).distanceTo(center);
            if (distance < nearest) {
                nearest = distance;
                wearer = entry.getKey();
                animation = entry.getValue();
            }
        }
        poseStack.pushPose();
        // Da qui l'origine è al centro della superficie della pedana
        poseStack.translate(0.5, SuitGantryBlock.HEIGHT, 0.5);
        int light = LightTexture.pack(Math.max(11, LightTexture.block(packedLight)), LightTexture.sky(packedLight));
        float activity = 0.0F;
        for (int arm = 0; arm < AssemblyPaths.ARMS; arm++) {
            Vector3f outlet = AssemblyPaths.outlet(arm);
            AssemblyPaths.ArmState state = animation == null ? null : AssemblyPaths.arm(animation, arm,
                    wearer.getPosition(partialTick).subtract(center).toVector3f(),
                    Mth.rotLerp(partialTick, wearer.yBodyRotO, wearer.yBodyRot), partialTick);
            Vector3f goal = state != null ? state.tip() : new Vector3f(outlet.x, AssemblyPaths.REST_HEIGHT, outlet.z);
            // Chi porta un pezzo deve seguirlo da vicino, chi torna a riposo può prendersela comoda
            float speed = state != null && state.carrying() ? 1.6F : FOLLOW_SPEED;
            rig.tips[arm].lerp(goal, 1.0F - (float) Math.exp(-speed * elapsed));
            float extension = Mth.clamp((rig.tips[arm].y - AssemblyPaths.REST_HEIGHT) / 0.8F, 0.0F, 1.0F);
            activity = Math.max(activity, extension);
            if (extension > 0.01F) {
                hatch(poseStack, buffers, outlet, HeroMotion.smooth(Math.min(1.0F, extension * 1.6F)), light, arm >= AssemblyPaths.CARRIERS);
                arm(poseStack, buffers, outlet, rig.tips[arm], HeroMotion.smooth(extension), state, light, time, arm);
            }
        }
        lights(gantry, poseStack, buffers, time, activity, animation, wearer, center, partialTick);
        poseStack.popPose();
    }

    // ------------------------------------------------------------ Botole

    private void hatch(PoseStack poseStack, MultiBufferSource buffers, Vector3f outlet, float open, int light, boolean small) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        float size = small ? 0.55F : 1.0F;
        for (int side = -1; side <= 1; side += 2) {
            poseStack.pushPose();
            poseStack.translate(outlet.x + side * (0.1875F + 0.24F * open) * size, -0.012F, outlet.z);
            poseStack.scale(size, 1.0F, size);
            leaf.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }
        // Il fondo buio del pozzo
        float half = 0.36F * open * size;
        float depth = 0.36F * size;
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer dark = buffers.getBuffer(RenderType.debugQuads());
        float y = 0.004F;
        dark.vertex(matrix, outlet.x - half, y, outlet.z - depth).color(6, 9, 13, 255).endVertex();
        dark.vertex(matrix, outlet.x - half, y, outlet.z + depth).color(6, 9, 13, 255).endVertex();
        dark.vertex(matrix, outlet.x + half, y, outlet.z + depth).color(6, 9, 13, 255).endVertex();
        dark.vertex(matrix, outlet.x + half, y, outlet.z - depth).color(6, 9, 13, 255).endVertex();
        EffectTypes.ring(EffectTypes.glow(buffers), new Matrix4f(matrix).translate(outlet.x, 0.0F, outlet.z),
                0.012F, 0.5F * size, 0.05F, CYAN, 0.6F * open);
    }

    // ------------------------------------------------------------ Braccio

    private void arm(PoseStack poseStack, MultiBufferSource buffers, Vector3f outlet, Vector3f goal, float extension,
                     AssemblyPaths.ArmState state, int light, float time, int index) {
        boolean tool = index >= AssemblyPaths.CARRIERS;
        float thickness = tool ? 0.62F : 0.9F;
        Vector3f shoulder = new Vector3f(outlet.x, Mth.lerp(extension, -REST_DEPTH, 0.1F), outlet.z);
        Vector3f reach = new Vector3f(goal).sub(shoulder);
        float distance = Mth.clamp(reach.length(), 0.25F, SEGMENT * 2.0F - 0.02F);
        Vector3f direction = reach.normalize();
        Vector3f tip = new Vector3f(direction).mul(distance).add(shoulder);

        // Il gomito si piega sempre in fuori e verso l'alto, mai addosso a chi viene vestito
        Vector3f pole = new Vector3f(outlet).normalize().mul(0.8F).add(0.0F, 0.8F, 0.0F);
        pole.sub(new Vector3f(direction).mul(pole.dot(direction)));
        if (pole.lengthSquared() < 1.0E-4F) {
            pole.set(outlet.x, 0.0F, outlet.z);
        }
        float rise = Mth.sqrt(Math.max(0.0F, SEGMENT * SEGMENT - distance * distance / 4.0F));
        Vector3f joint = new Vector3f(direction).mul(distance / 2.0F).add(shoulder).add(pole.normalize().mul(rise));
        // L'asse del gomito: tutte le parti del braccio stanno nello stesso piano, come una vera macchina
        Vector3f hinge = new Vector3f(direction).cross(pole).normalize();

        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        Vector3f first = new Vector3f(joint).sub(shoulder).normalize();
        Vector3f second = new Vector3f(tip).sub(joint).normalize();
        draw(poseStack, consumer, base, shoulder, UP, hinge, thickness, light);
        draw(poseStack, consumer, upper, shoulder, first, hinge, thickness, light);
        // Lo stantuffo esce dal cilindro quando il gomito si apre
        float bend = first.dot(second);
        Vector3f pistonStart = new Vector3f(shoulder).add(new Vector3f(first).mul((0.30F + 0.10F * bend) * 1.0F))
                .add(new Vector3f(hinge).cross(first).mul(-0.1F * thickness));
        draw(poseStack, consumer, rod, pistonStart, first, hinge, thickness, light);
        draw(poseStack, consumer, elbow, joint, second, hinge, thickness, light);
        draw(poseStack, consumer, lower, joint, second, hinge, thickness, light);
        draw(poseStack, consumer, this.extension, joint, second, hinge, thickness, light);
        hand(poseStack, buffers, tip, second, hinge, state, light, time, thickness, tool);
    }

    private void hand(PoseStack poseStack, MultiBufferSource buffers, Vector3f tip, Vector3f direction, Vector3f hinge,
                      AssemblyPaths.ArmState state, int light, float time, float thickness, boolean tool) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        boolean working = state != null && state.working();
        boolean carrying = state != null && state.carrying();
        poseStack.pushPose();
        poseStack.translate(tip.x, tip.y, tip.z);
        poseStack.mulPose(frame(direction, hinge));
        poseStack.scale(thickness, thickness, thickness);
        wrist.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY);
        if (tool) {
            poseStack.mulPose(Axis.YP.rotation(working ? time * 2.2F : time * 0.1F));
            drill.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY);
        } else {
            poseStack.mulPose(Axis.YP.rotation(working ? Mth.sin(time * 0.7F) * 0.8F : 0.0F));
            float grip = carrying ? 0.55F : working ? 0.35F : 0.8F + 0.1F * Mth.sin(time * 0.2F);
            for (int i = 0; i < 3; i++) {
                poseStack.pushPose();
                poseStack.mulPose(Axis.YP.rotation(Mth.TWO_PI * i / 3.0F));
                poseStack.translate(0.0F, 0.02F, 0.075F);
                poseStack.mulPose(Axis.XP.rotation(grip));
                finger.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY);
                poseStack.translate(0.0F, 0.155F, 0.0F);
                poseStack.mulPose(Axis.XP.rotation(-grip * 1.7F));
                fingertip.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY);
                poseStack.popPose();
            }
        }
        Matrix4f matrix = new Matrix4f(poseStack.last().pose());
        poseStack.popPose();

        // Anello di stato sul polso: azzurro in movimento, ambra mentre lavora
        VertexConsumer glow = EffectTypes.glow(buffers);
        EffectTypes.ring(glow, new Matrix4f(matrix).translate(0.0F, -0.11F, 0.0F), 0.0F, 0.1F, 0.025F, working ? WELD : CYAN, 0.9F);
        if (working && tool) {
            // La saldatura: un lampo irregolare proprio sulla punta
            float flash = 0.5F + 0.5F * Mth.sin(time * 9.7F) * Mth.sin(time * 5.1F);
            Matrix4f spot = new Matrix4f(poseStack.last().pose()).translate(tip)
                    .translate(new Vector3f(direction).mul(0.26F * thickness));
            for (int i = 0; i < 3; i++) {
                EffectTypes.disc(glow, new Matrix4f(spot).rotateX(i * 1.05F).rotateZ(i * 1.57F),
                        0.0F, 0.12F + 0.2F * flash, WELD, 0.55F + 0.45F * flash);
            }
        }
    }

    /** Orientamento con +Y lungo il segmento e +X lungo l'asse del gomito. */
    private static Quaternionf frame(Vector3f direction, Vector3f hinge) {
        Vector3f side = new Vector3f(hinge).sub(new Vector3f(direction).mul(hinge.dot(direction))).normalize();
        Vector3f front = new Vector3f(side).cross(direction).normalize();
        return new Quaternionf().setFromNormalized(new Matrix3f(side, new Vector3f(direction).normalize(), front));
    }

    private static void draw(PoseStack poseStack, VertexConsumer consumer, ModelPart part, Vector3f position, Vector3f direction,
                             Vector3f hinge, float thickness, int light) {
        poseStack.pushPose();
        poseStack.translate(position.x, position.y, position.z);
        poseStack.mulPose(frame(direction, hinge));
        // La lunghezza dei segmenti non cambia, lo spessore sì
        poseStack.scale(thickness, 1.0F, thickness);
        part.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }

    // ------------------------------------------------------------ Luci

    private static void lights(SuitGantryBlockEntity gantry, PoseStack poseStack, MultiBufferSource buffers, float time, float activity,
                               AssemblyAnimations.Animation animation, LivingEntity wearer, Vec3 center, float partialTick) {
        VertexConsumer consumer = EffectTypes.glow(buffers);
        Matrix4f matrix = poseStack.last().pose();
        float pulse = 0.5F + 0.5F * Mth.sin(time * 0.08F);
        float strength = 0.25F + 0.2F * pulse + 0.5F * activity;
        List<Direction> links = Direction.Plane.HORIZONTAL.stream()
                .filter(direction -> SuitGantryBlock.isLinked(gantry.getLevel(), gantry.getBlockPos(), direction)).toList();
        if (links.isEmpty()) {
            EffectTypes.ring(consumer, matrix, 0.012F, 0.44F, 0.06F, CYAN, strength);
            EffectTypes.ring(consumer, matrix, 0.014F, 0.72F, 0.025F, CYAN, strength * 0.6F);
            Matrix4f turning = new Matrix4f(matrix).rotateY(time * 0.03F);
            for (int i = 0; i < 6; i++) {
                float angle = Mth.TWO_PI * i / 6.0F;
                EffectTypes.disc(consumer, new Matrix4f(turning).translate(Mth.cos(angle) * 0.58F, 0.0F, Mth.sin(angle) * 0.58F),
                        0.016F, 0.07F, CYAN, 0.35F + 0.5F * activity);
            }
        } else {
            runway(consumer, matrix, links, time, gantry.getBlockPos(), strength, activity);
        }
        if (animation == null || animation.isPaused()) {
            return;
        }
        Vec3 feet = wearer.getPosition(partialTick).subtract(center);
        if (Math.abs(feet.x) > 1.6 || Math.abs(feet.z) > 1.6) {
            return;
        }
        // Scansione del corpo mentre si comincia, e di nuovo alla fine
        float age = animation.age(partialTick);
        float scan = Math.max(sweep(age, 0.0F, 22.0F), sweep(age, animation.duration() - 18.0F, 18.0F));
        if (scan > 0.0F) {
            float height = 1.95F * (1.0F - Math.abs(1.0F - 2.0F * scan));
            Matrix4f body = new Matrix4f(matrix).translate(feet.toVector3f());
            EffectTypes.ring(consumer, body, height, 0.62F, 0.05F, CYAN, 0.9F);
            EffectTypes.disc(consumer, body, height, 0.62F, CYAN, 0.22F);
        }
    }

    /** Due binari di luce che attraversano tutti i moduli, percorsi da impulsi che corrono verso chi viene vestito. */
    private static void runway(VertexConsumer consumer, Matrix4f matrix, List<Direction> links, float time, BlockPos pos, float strength, float activity) {
        boolean alongX = links.get(0).getAxis() == Direction.Axis.X;
        float from = links.contains(Direction.NORTH) || links.contains(Direction.WEST) ? -1.5F : 0.0F;
        float to = links.contains(Direction.SOUTH) || links.contains(Direction.EAST) ? 1.5F : 0.0F;
        Matrix4f lane = new Matrix4f(matrix);
        if (alongX) {
            lane.rotateY(Mth.HALF_PI);
            float swap = from;
            from = -to;
            to = -swap;
        }
        for (int side = -1; side <= 1; side += 2) {
            strip(consumer, lane, side * 0.72F, from, to, 0.035F, strength * 0.8F);
            float along = (alongX ? pos.getX() : pos.getZ()) * (alongX ? -1.0F : 1.0F);
            for (float z = from + 0.125F; z < to; z += 0.25F) {
                float wave = 0.5F + 0.5F * Mth.sin((along + z) * 1.6F - time * 0.16F);
                EffectTypes.disc(consumer, new Matrix4f(lane).translate(side * 0.58F, 0.0F, z), 0.016F, 0.05F, CYAN, (0.12F + 0.75F * wave * wave * wave) * (0.5F + 0.5F * activity));
            }
        }
        if (from == 0.0F || to == 0.0F) {
            // L'estremità libera della corsia, a mezzo cerchio
            float turn = from == 0.0F ? Mth.PI : 0.0F;
            for (int i = 0; i < 18; i++) {
                float first = turn + Mth.PI * i / 18.0F;
                float second = turn + Mth.PI * (i + 1) / 18.0F;
                arc(consumer, lane, 0.70F, 0.74F, first, second, strength * 0.8F);
            }
        }
    }

    private static void strip(VertexConsumer consumer, Matrix4f matrix, float x, float from, float to, float width, float alpha) {
        EffectTypes.vertex(consumer, matrix, x - width, 0.014F, from, CYAN, alpha);
        EffectTypes.vertex(consumer, matrix, x - width, 0.014F, to, CYAN, alpha);
        EffectTypes.vertex(consumer, matrix, x + width, 0.014F, to, CYAN, alpha);
        EffectTypes.vertex(consumer, matrix, x + width, 0.014F, from, CYAN, alpha);
    }

    private static void arc(VertexConsumer consumer, Matrix4f matrix, float inner, float outer, float from, float to, float alpha) {
        EffectTypes.vertex(consumer, matrix, Mth.cos(from) * inner, 0.014F, Mth.sin(from) * inner, CYAN, alpha);
        EffectTypes.vertex(consumer, matrix, Mth.cos(to) * inner, 0.014F, Mth.sin(to) * inner, CYAN, alpha);
        EffectTypes.vertex(consumer, matrix, Mth.cos(to) * outer, 0.014F, Mth.sin(to) * outer, CYAN, alpha);
        EffectTypes.vertex(consumer, matrix, Mth.cos(from) * outer, 0.014F, Mth.sin(from) * outer, CYAN, alpha);
    }

    private static float sweep(float age, float start, float length) {
        float progress = (age - start) / length;
        return progress > 0.0F && progress < 1.0F ? progress : 0.0F;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
