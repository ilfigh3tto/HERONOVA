package com.legacyheroes.client;

import com.legacyheroes.hero.AbilityKey;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/** Tasti predefiniti: R per la guardia, Z X C V B N per i poteri. Modificabili in Opzioni > Comandi. */
public final class ModKeys {
    private static final String CATEGORY = "key.categories.legacyheroes";
    /** Tenuto premuto si sta in guardia: il clic sinistro è l'attacco leggero, il destro quello pesante. */
    public static final KeyMapping AIM = new KeyMapping("key.legacyheroes.aim", GLFW.GLFW_KEY_R, CATEGORY);
    public static final Map<AbilityKey, KeyMapping> ABILITIES = new EnumMap<>(AbilityKey.class);

    static {
        register(AbilityKey.Z, GLFW.GLFW_KEY_Z);
        register(AbilityKey.X, GLFW.GLFW_KEY_X);
        register(AbilityKey.C, GLFW.GLFW_KEY_C);
        register(AbilityKey.V, GLFW.GLFW_KEY_V);
        register(AbilityKey.B, GLFW.GLFW_KEY_B);
        register(AbilityKey.N, GLFW.GLFW_KEY_N);
    }

    private ModKeys() {
    }

    private static void register(AbilityKey key, int defaultCode) {
        ABILITIES.put(key, new KeyMapping("key.legacyheroes.ability_" + (key.ordinal() + 1), defaultCode, CATEGORY));
    }
}
