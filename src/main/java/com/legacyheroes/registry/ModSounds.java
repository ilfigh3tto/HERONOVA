package com.legacyheroes.registry;

import com.legacyheroes.LegacyHeroes;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Suoni originali, generati da tools/suoni.py. */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, LegacyHeroes.MOD_ID);

    public static final RegistryObject<SoundEvent> THRUSTER = register("thruster");
    public static final RegistryObject<SoundEvent> THRUSTER_INSIDE = register("thruster_inside");
    public static final RegistryObject<SoundEvent> REPULSOR = register("repulsor");
    public static final RegistryObject<SoundEvent> CHARGE = register("charge");
    public static final RegistryObject<SoundEvent> UNIBEAM = register("unibeam");
    public static final RegistryObject<SoundEvent> SUIT_ONLINE = register("suit_online");
    public static final RegistryObject<SoundEvent> NANITES = register("nanites");
    public static final RegistryObject<SoundEvent> SERVO = register("servo");
    public static final RegistryObject<SoundEvent> WEB = register("web");
    public static final RegistryObject<SoundEvent> MAGIC = register("magic");
    public static final RegistryObject<SoundEvent> PORTAL = register("portal");
    public static final RegistryObject<SoundEvent> PORTAL_HUM = register("portal_hum");
    public static final RegistryObject<SoundEvent> TIME = register("time");
    public static final RegistryObject<SoundEvent> HULK_TRANSFORM = register("hulk_transform");
    public static final RegistryObject<SoundEvent> HULK_ROAR = register("hulk_roar");
    public static final RegistryObject<SoundEvent> HULK_CLAP = register("hulk_clap");
    public static final RegistryObject<SoundEvent> HEAVY_HIT = register("heavy_hit");

    private ModSounds() {
    }

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(LegacyHeroes.id(name)));
    }
}
