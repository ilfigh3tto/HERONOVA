package com.legacyheroes.registry;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.entity.IronLegionEntity;
import com.legacyheroes.entity.MissileEntity;
import com.legacyheroes.entity.MjolnirEntity;
import com.legacyheroes.entity.SuitPieceEntity;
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

    public static final RegistryObject<EntityType<SuitPieceEntity>> SUIT_PIECE =
            ENTITIES.register("suit_piece", () -> EntityType.Builder
                    .<SuitPieceEntity>of(SuitPieceEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .fireImmune()
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .noSave()
                    .build(LegacyHeroes.MOD_ID + ":suit_piece"));

    public static final RegistryObject<EntityType<IronLegionEntity>> IRON_LEGION =
            ENTITIES.register("iron_legion", () -> EntityType.Builder
                    .<IronLegionEntity>of(IronLegionEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.9F)
                    .fireImmune()
                    .clientTrackingRange(8)
                    .noSave()
                    .build(LegacyHeroes.MOD_ID + ":iron_legion"));

    private ModEntities() {
    }

    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(IRON_LEGION.get(), IronLegionEntity.createAttributes().build());
    }
}
