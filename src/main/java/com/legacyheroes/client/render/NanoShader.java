package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.ShaderPacks;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Lo sciame di naniti: scopre l'armatura a partire dal reattore, con un fronte luminoso, una fascia di metallo
 * che brulica e infine il colore definitivo. Lo stesso shader disegna anche gli ologrammi del fabbricatore.
 */
public final class NanoShader extends RenderStateShard {
    private static ShaderInstance shader;
    private static final Vector3f ORIGIN = new Vector3f();
    private static final Vector3f UP = new Vector3f(0.0F, 1.0F, 0.0F);
    private static float front;
    private static float delay;
    private static float mode;
    private static int edgeColor;

    private static final Function<ResourceLocation, RenderType> TYPES = Util.memoize(texture ->
            RenderType.create(LegacyHeroes.MOD_ID + ":nano_armor", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS,
                    256, false, false, RenderType.CompositeState.builder()
                            .setShaderState(new ShaderStateShard(() -> shader))
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                            .setTexturingState(new TexturingStateShard("nano_front", NanoShader::upload, () -> { }))
                            .createCompositeState(false)));

    private NanoShader() {
        super("", () -> { }, () -> { });
    }

    public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), LegacyHeroes.id("rendertype_nano_armor"),
                DefaultVertexFormat.NEW_ENTITY), loaded -> shader = loaded);
    }

    public static RenderType type(ResourceLocation texture) {
        return isReplaced() ? RenderType.armorCutoutNoCull(texture) : TYPES.apply(texture);
    }

    /**
     * @param pose     matrice del modello
     * @param source   punto da cui parte l'onda, nel sistema del modello
     * @param distance fin dove è arrivata l'onda, in blocchi
     * @param lag      ritardo aggiunto a questo pezzo
     */
    public static void swarm(Matrix4f pose, Vector3f source, float distance, float lag, int color) {
        pose.transformPosition(source, ORIGIN);
        front = distance;
        delay = lag;
        edgeColor = color;
        mode = 0.0F;
    }

    /** @param built altezza già costruita, da 0 a 1; il resto appare come ologramma */
    public static void hologram(Matrix4f pose, float built, int color) {
        // Nei modelli di Minecraft l'asse verticale è rovesciato e i piedi stanno a 1,5
        pose.transformPosition(new Vector3f(0.0F, 1.5F, 0.0F), ORIGIN);
        pose.transformDirection(new Vector3f(0.0F, -1.0F, 0.0F), UP);
        front = built;
        delay = 0.0F;
        edgeColor = color;
        mode = 1.0F;
    }

    /** Con uno shader pack attivo gli shader propri non vengono disegnati: ci pensano le scaglie di NanoTiles. */
    static boolean isReplaced() {
        return shader == null || ShaderPacks.active();
    }

    static Vector3f origin() {
        return ORIGIN;
    }

    static Vector3f up() {
        return UP;
    }

    static float front() {
        return front - delay;
    }

    static boolean isHologram() {
        return mode > 0.5F;
    }

    static int edgeColor() {
        return edgeColor;
    }

    private static void upload() {
        if (shader == null) {
            return;
        }
        shader.safeGetUniform("Origin").set(ORIGIN.x, ORIGIN.y, ORIGIN.z);
        shader.safeGetUniform("Up").set(UP.x, UP.y, UP.z);
        shader.safeGetUniform("Front").set(front);
        shader.safeGetUniform("Delay").set(delay);
        shader.safeGetUniform("Mode").set(mode);
        shader.safeGetUniform("Time").set((Util.getMillis() % 100_000L) / 1_000.0F);
        shader.safeGetUniform("EdgeColor").set((edgeColor >> 16 & 0xFF) / 255.0F, (edgeColor >> 8 & 0xFF) / 255.0F,
                (edgeColor & 0xFF) / 255.0F);
    }
}
