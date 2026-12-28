package com.legacyheroes.registry;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.entity.BoulderEntity;
import com.legacyheroes.entity.IronLegionEntity;
import com.legacyheroes.entity.MissileEntity;
import com.legacyheroes.entity.MjolnirEntity;
import com.legacyheroes.entity.PortalEntity;
import com.legacyheroes.entity.SuitEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, LegacyHeroes.MOD_ID);

    public static final RegistryObject<EntityType<MjolnirEntity>> MJOLNIR =
            ENTITIES.register("mjolnir", () -> EntityType.Builder
                    .<MjolnirEntity>of(MjolnirEntity::new, MobCategory.MISC)
                    .sized(0.6F, 0.6F)
                    .fireImmune()
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build(LegacyHeroes.MOD_ID + ":mjolnir"));

    public static final RegistryObject<EntityType<MissileEntity>> MISSILE =
            ENTITIES.register("missile", () -> EntityType.Builder
                    .<MissileEntity>of(MissileEntity::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .noSave()
                    .build(LegacyHeroes.MOD_ID + ":missile"));

    public static final RegistryObject<EntityType<IronLegionEntity>> IRON_LEGION =
            ENTITIES.register("iron_legion", () -> EntityType.Builder
                    .<IronLegionEntity>of(IronLegionEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.9F)
                    .fireImmune()
                    .clientTrackingRange(8)
                    .noSave()
                    .build(LegacyHeroes.MOD_ID + ":iron_legion"));

    /** L'armatura vuota guidata dall'IA: a differenza della Legione è quella vera, e resta salvata nel mondo. */
    public static final RegistryObject<EntityType<SuitEntity>> SUIT =
            ENTITIES.register("suit", () -> EntityType.Builder
                    .<SuitEntity>of(SuitEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.9F)
                    .fireImmune()
                    .clientTrackingRange(12)
                    .updateInterval(1)
                    .build(LegacyHeroes.MOD_ID + ":suit"));

    public static final RegistryObject<EntityType<PortalEntity>> PORTAL =
            ENTITIES.register("portal", () -> EntityType.Builder
                    .<PortalEntity>of(PortalEntity::new, MobCategory.MISC)
                    .sized(2.7F, 2.7F)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .noSave()
                    .build(LegacyHeroes.MOD_ID + ":portal"));

    public static final RegistryObject<EntityType<BoulderEntity>> BOULDER =
            ENTITIES.register("boulder", () -> EntityType.Builder
                    .<BoulderEntity>of(BoulderEntity::new, MobCategory.MISC)
                    .sized(1.4F, 1.4F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .noSave()
                    .build(LegacyHeroes.MOD_ID + ":boulder"));

    private ModEntities() {
    }

    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(IRON_LEGION.get(), IronLegionEntity.createAttributes().build());
        event.put(SUIT.get(), SuitEntity.createAttributes().build());
    }
}
