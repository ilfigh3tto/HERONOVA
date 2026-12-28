package com.legacyheroes.client.render;

import com.legacyheroes.LegacyHeroes;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;

/** Il cielo dello spazio: stelle, nessuna nuvola e nessuna foschia all'orizzonte. */
public final class SpaceSky extends DimensionSpecialEffects {
    private SpaceSky() {
        super(Float.NaN, false, SkyType.NORMAL, false, false);
    }

    public static void register(RegisterDimensionSpecialEffectsEvent event) {
        event.register(LegacyHeroes.id("spazio"), new SpaceSky());
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
        return new Vec3(0.004, 0.004, 0.012);
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return false;
    }
}
