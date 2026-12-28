package com.legacyheroes.registry;

import com.legacyheroes.LegacyHeroes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** I tipi di danno sono definiti in data/legacyheroes/damage_type. */
public final class ModDamageTypes {
    public static final ResourceKey<DamageType> ENERGY_BEAM = key("energy_beam");
    public static final ResourceKey<DamageType> DIVINE_LIGHTNING = key("divine_lightning");
    public static final ResourceKey<DamageType> MJOLNIR = key("mjolnir");
    public static final ResourceKey<DamageType> MISSILE = key("missile");

    private ModDamageTypes() {
    }

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, LegacyHeroes.id(name));
    }

    public static DamageSource source(Level level, ResourceKey<DamageType> type, Entity direct, Entity attacker) {
        return new DamageSource(
                level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type),
                direct, attacker);
    }
}
