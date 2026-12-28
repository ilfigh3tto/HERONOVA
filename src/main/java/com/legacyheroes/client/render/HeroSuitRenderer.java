package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.anim.AssemblyAnimations;
import com.legacyheroes.client.anim.HeroMotion;
import com.legacyheroes.client.anim.HeroPose;
import com.legacyheroes.entity.IronLegionEntity;
import com.legacyheroes.entity.SuitEntity;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.HulkHero;
import com.legacyheroes.hero.ThorHero;
import com.legacyheroes.item.HeroSuitItem;
import com.legacyheroes.item.MarkArmorItem;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.suit.BodyPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.model.DefaultedItemGeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.util.RenderUtils;

/**
 * Carica geo/item/armor/(modello).geo.json, textures/item/armor/(modello).png
 * e animations/item/armor/(animazione).animation.json.
 * I pixel presenti in (modello)_glowmask.png brillano al buio. Le ossa "jet..." segnano gli ugelli dei propulsori.
 */
public class HeroSuitRenderer extends GeoArmorRenderer<HeroSuitItem> {
    private static final int NANO_EDGE = 0x59D8FF;
    private static final float LEGION_THRUST = 0.4F;
    /** Centro del reattore nel sistema del modello: da qui partono i naniti. */
    private static final Vector3f REACTOR = new Vector3f(0.0F, 0.21F, -0.2F);
    private static final float BODY_REACH = 2.15F;
    private static final float HELMET_DELAY = 0.42F;

    /** Diverso da null mentre si disegna una sola sezione: il braccio in prima persona o un pezzo in viaggio. */
    private BodyPart onlyPart;
    private boolean nano;
    /** Quanto è già costruita l'armatura mostrata come ologramma; negativo quando non si tratta di un ologramma. */
    private float hologram = -1.0F;
    private int hologramColor;
    private static final String EYES = "eyes";
    private static final Map<String, BodyPart> PARTS = Map.of("armorHead", BodyPart.HELMET, "armorBody", BodyPart.TORSO,
            "armorLeftArm", BodyPart.LEFT_ARM, "armorRightArm", BodyPart.RIGHT_ARM, "armorLeftLeg", BodyPart.LEFT_LEG,
            "armorRightLeg", BodyPart.RIGHT_LEG, "armorLeftBoot", BodyPart.LEFT_BOOT, "armorRightBoot", BodyPart.RIGHT_BOOT);
    private final Map<String, Matrix4f> jets = new HashMap<>();
    /** Quanto è aperta alle spalle l'armatura, e la sezione che si sta disegnando. */
    private float shellOpen;
    private BodyPart shellPart = BodyPart.TORSO;
    private boolean glowPass;
    private final ShellOpening shell = new ShellOpening();

    public HeroSuitRenderer(String modelId, String animationId) {
        super(new DefaultedItemGeoModel<HeroSuitItem>(LegacyHeroes.id("armor/" + modelId))
                .withAltAnimations(LegacyHeroes.id("armor/" + animationId)));
        if (modelId.startsWith("mark_")) {
            addRenderLayer(new MetalLayer(this, LegacyHeroes.id("textures/item/armor/" + modelId + ".png")));
        }
        addRenderLayer(new GlowLayer(this, LegacyHeroes.id("textures/item/armor/" + modelId + "_glowmask.png")));
    }

    /** Durante la nanoassemblata le luci si accendono con lo shader, non con la glowmask. */
    boolean isForming() {
        return nano;
    }

    @Override
    public RenderType getRenderType(HeroSuitItem animatable, ResourceLocation texture, MultiBufferSource buffers, float partialTick) {
        return nano ? NanoShader.type(texture) : RenderType.armorCutoutNoCull(texture);
    }

    /** Con l'occultamento attivo sparisce anche l'armatura, non solo il corpo. */
    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        boolean cloaked = currentEntity instanceof LivingEntity living && living.isInvisible()
                && SuitData.isCloaked(living.getItemBySlot(EquipmentSlot.CHEST));
        if (cloaked && onlyPart == null) {
            return;
        }
        float partialTick = Minecraft.getInstance().getFrameTime();
        jets.clear();
        if (onlyPart == null) {
            shellOpen = currentEntity instanceof SuitEntity suit ? Mth.lerp(partialTick, suit.openAmountOld, suit.openAmount) : 0.0F;
        }
        nano = hologram >= 0.0F || prepareNano(poseStack.last().pose(), partialTick);
        if (hologram >= 0.0F) {
            NanoShader.hologram(poseStack.last().pose(), hologram, hologramColor);
        }
        try {
            super.renderToBuffer(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
            MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            if (nano) {
                // I valori del fronte sono di questo solo pezzo: va disegnato prima di passare al prossimo
                buffers.endBatch(NanoShader.type(getTextureLocation(getAnimatable())));
                if (NanoShader.isReplaced()) {
                    EffectTypes.BUFFERS.endBatch(EffectTypes.GLOW);
                }
            }
            if (shellOpen > 0.0F) {
                shell.drawSeams(EffectTypes.glow(buffers), shellOpen);
            }
            if (onlyPart == null) {
                renderJets(EffectTypes.glow(buffers), partialTick);
                renderThunderEyes(EffectTypes.glow(buffers), partialTick);
            }
        } finally {
            nano = false;
        }
    }

    // ------------------------------------------------------------ Naniti

    private boolean prepareNano(Matrix4f pose, float partialTick) {
        if (!(getAnimatable() instanceof MarkArmorItem item)) {
            return prepareCostume(pose, partialTick);
        }
        if (item.getMark().assembly() != Mark.Assembly.NANO) {
            return false;
        }
        AssemblyAnimations.Animation assembly = AssemblyAnimations.of(currentEntity);
        if (assembly != null && assembly.method() == Mark.Assembly.NANO) {
            float progress = assembly.nanoProgress(partialTick);
            // Parte piano dal reattore e poi dilaga
            float front = -0.1F + BODY_REACH * (0.35F * progress + 0.65F * progress * progress);
            NanoShader.swarm(pose, new Vector3f(REACTOR), front, currentSlot == EquipmentSlot.HEAD ? HELMET_DELAY : 0.0F, NANO_EDGE);
            return progress < 1.0F;
        }
        if (currentSlot == EquipmentSlot.HEAD && onlyPart == null && currentEntity instanceof Player) {
            // Il casco si scioglie verso la nuca e si riforma da lì
            float open = HeroMotion.of(currentEntity).visor(partialTick);
            NanoShader.swarm(pose, new Vector3f(0.0F, 0.1F, 0.3F), Mth.lerp(open, 1.45F, -0.25F), 0.0F, NANO_EDGE);
            return open > 0.0F;
        }
        return false;
    }

    /** Lo stesso fronte serve agli altri eroi: stoffa che si tesse, magia che avvolge, e la pelle di Banner che diventa verde. */
    private boolean prepareCostume(Matrix4f pose, float partialTick) {
        if (!(currentEntity instanceof Player player)) {
            return false;
        }
        Hero hero = getAnimatable().getHero();
        if (hero == Heroes.HULK) {
            int growth = HulkHero.growth(player);
            NanoShader.swarm(pose, new Vector3f(0.08F, 0.2F, 0.0F), -0.05F + 2.3F * growth / 100.0F, currentSlot == EquipmentSlot.HEAD ? 0.3F : 0.0F, 0x5BFF3A);
            return growth < 100;
        }
        float dress = HeroMotion.of(player).dress(partialTick);
        int color = hero == Heroes.THOR ? 0x9CC4FF : hero == Heroes.DOCTOR_STRANGE ? 0xFF9A2E : 0xFF5A60;
        NanoShader.swarm(pose, new Vector3f(REACTOR), -0.1F + BODY_REACH * dress, currentSlot == EquipmentSlot.HEAD ? HELMET_DELAY : 0.0F, color);
        return dress < 1.0F;
    }

    // ------------------------------------------------------------ Propulsori

    private void renderJets(VertexConsumer consumer, float partialTick) {
        if (jets.isEmpty() || !(getAnimatable() instanceof MarkArmorItem item) || item.getMark().has(Mark.Trait.NO_FLIGHT)) {
            return;
        }
        float boost = 0.0F;
        float thrust = LEGION_THRUST;
        if (currentEntity instanceof Player player) {
            boost = HeroMotion.of(player).boost(partialTick);
            thrust = HeroMotion.of(player).thrust(partialTick);
        } else if (currentEntity instanceof SuitEntity suit) {
            thrust = suit.isHovering() ? 0.4F + 0.6F * Math.abs(suit.tilt) : 0.0F;
            boost = Math.max(0.0F, suit.tilt);
        } else if (!(currentEntity instanceof IronLegionEntity)) {
            return;
        }
        float time = currentEntity.tickCount + partialTick;
        float power = thrust;
        float length = Mth.lerp(boost, 1.3F, 1.9F);
        JetRenderer.Palette palette = item.getMark().number() == 1 ? JetRenderer.Palette.FIRE : JetRenderer.Palette.REPULSOR;
        jets.forEach((name, matrix) -> {
            if (name.equals(EYES)) {
                return;
            }
            boolean boot = name.endsWith("Boot");
            JetRenderer.draw(consumer, matrix, boot ? power : power * 0.62F, boot ? 0.105F : 0.075F, length, time + name.length() * 3.0F, palette);
        });
    }

    /** Mentre richiama i fulmini, e finché ne è carico, gli occhi di Thor si accendono. */
    private void renderThunderEyes(VertexConsumer consumer, float partialTick) {
        Matrix4f face = jets.get(EYES);
        if (face == null || getAnimatable().getHero() != Heroes.THOR || !(currentEntity instanceof Player player)) {
            return;
        }
        HeroMotion motion = HeroMotion.of(player);
        boolean golden = ThorHero.isOvercharged(player);
        float strength = golden ? 1.0F : motion.power().equals("overcharge") || motion.power().equals("storm")
                ? motion.powerWeight(partialTick) : 0.0F;
        if (strength <= 0.0F) {
            return;
        }
        float flicker = 0.8F + 0.2F * Mth.sin((currentEntity.tickCount + partialTick) * 1.7F);
        for (int side = -1; side <= 1; side += 2) {
            Matrix4f eye = new Matrix4f(face).translate(side * 0.125F, 0.225F, -0.262F).rotateX(Mth.HALF_PI);
            EffectTypes.disc(consumer, eye, 0.0F, 0.16F, golden ? 0xFFB41E : 0x6FA8FF, 0.8F * strength * flicker);
            EffectTypes.disc(consumer, eye, -0.002F, 0.07F, 0xFFFFFF, strength);
        }
    }

    @Override
    public void renderRecursively(PoseStack poseStack, HeroSuitItem animatable, GeoBone bone, RenderType renderType,
                                  MultiBufferSource buffers, VertexConsumer buffer, boolean isReRender, float partialTick,
                                  int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
        String name = bone.getName();
        if (name.equals("armorHead") && !isReRender && currentSlot == EquipmentSlot.HEAD) {
            poseStack.pushPose();
            RenderUtils.prepMatrixForBone(poseStack, bone);
            RenderUtils.translateToPivotPoint(poseStack, bone);
            jets.put(EYES, new Matrix4f(poseStack.last().pose()));
            poseStack.popPose();
        }
        if (name.startsWith("jet")) {
            if (!isReRender) {
                poseStack.pushPose();
                RenderUtils.prepMatrixForBone(poseStack, bone);
                RenderUtils.translateToPivotPoint(poseStack, bone);
                jets.put(name, new Matrix4f(poseStack.last().pose()));
                poseStack.popPose();
            }
            return;
        }
        if (name.equals("visor") && onlyPart == null) {
            placeVisor(bone, partialTick);
        }
        glowPass = isReRender;
        shellPart = PARTS.getOrDefault(name, shellPart);
        float bend = onlyPart == null ? HeroPose.joints(currentEntity).angle(name) : 0.0F;
        if (bend != 0.0F) {
            // Nel sistema di GeckoLib l'asse X è rovesciato rispetto a Minecraft
            bone.setRotX(-bend);
        }
        super.renderRecursively(poseStack, animatable, bone, renderType, buffers, buffer, isReRender, partialTick,
                packedLight, packedOverlay, red, green, blue, alpha);
        if (bend != 0.0F) {
            bone.setRotX(0.0F);
        }
    }

    /** La visiera scatta in avanti, scorre sulla fronte e ci resta: la posizione dipende solo dallo stato del casco. */
    private void placeVisor(GeoBone bone, float partialTick) {
        float open;
        if (currentEntity instanceof Player) {
            open = HeroMotion.of(currentEntity).visor(partialTick);
        } else {
            open = 0.0F;
        }
        float eased = HeroMotion.smooth(open);
        bone.setRotX(eased * 88.0F * Mth.DEG_TO_RAD);
        bone.setPosY(0.9F * eased);
        bone.setPosZ(5.5F * eased - 0.6F * Mth.sin(Mth.PI * Math.min(1.0F, open * 3.0F)) * (1.0F - open));
    }

    // ------------------------------------------------------------ Una sezione alla volta

    public void renderPart(PoseStack poseStack, MultiBufferSource buffers, int packedLight, BodyPart part,
                           LivingEntity entity, ItemStack stack, HumanoidModel<?> pose) {
        onlyPart = part;
        try {
            prepForRender(entity, stack, part.slot, pose);
            renderToBuffer(poseStack, null, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        } finally {
            onlyPart = null;
        }
    }

    /** Come renderPart, ma con le piastre alle spalle aperte: 1 = spalancata. */
    public void renderShell(PoseStack poseStack, MultiBufferSource buffers, int packedLight, BodyPart part,
                            LivingEntity entity, ItemStack stack, HumanoidModel<?> pose, float open) {
        shellOpen = open;
        try {
            renderPart(poseStack, buffers, packedLight, part, entity, stack, pose);
        } finally {
            shellOpen = 0.0F;
        }
    }

    @Override
    public void createVerticesOfQuad(GeoQuad quad, Matrix4f pose, Vector3f normal, VertexConsumer buffer, int packedLight, int packedOverlay,
                                     float red, float green, float blue, float alpha) {
        if (nano && !glowPass && NanoShader.isReplaced()) {
            NanoTiles.emit(quad, pose, buffer, packedLight, packedOverlay, red, green, blue, alpha);
        } else if (shellOpen > 0.0F) {
            shell.emit(quad, pose, buffer, packedLight, packedOverlay, red, green, blue, alpha, shellPart, shellOpen, !glowPass);
        } else {
            super.createVerticesOfQuad(quad, pose, normal, buffer, packedLight, packedOverlay, red, green, blue, alpha);
        }
    }

    public void renderHologram(PoseStack poseStack, BodyPart part, LivingEntity viewer, ItemStack stack, HumanoidModel<?> pose,
                               float built, int color) {
        hologram = built;
        hologramColor = color;
        try {
            renderPart(poseStack, null, LightTexture.FULL_BRIGHT, part, viewer, stack, pose);
        } finally {
            hologram = -1.0F;
        }
    }

    @Override
    protected void applyBoneVisibilityBySlot(EquipmentSlot slot) {
        super.applyBoneVisibilityBySlot(slot);
        for (BodyPart part : BodyPart.values()) {
            if (part.slot != slot) {
                continue;
            }
            boolean hidden = onlyPart == null ? AssemblyAnimations.isHidden(currentEntity, part) : part != onlyPart;
            GeoBone bone = switch (part) {
                case HELMET -> head;
                case TORSO -> body;
                case LEFT_ARM -> leftArm;
                case RIGHT_ARM -> rightArm;
                case LEFT_LEG -> leftLeg;
                case RIGHT_LEG -> rightLeg;
                case LEFT_BOOT -> leftBoot;
                case RIGHT_BOOT -> rightBoot;
            };
            if (hidden) {
                setBoneVisible(bone, false);
            }
        }
    }
}
