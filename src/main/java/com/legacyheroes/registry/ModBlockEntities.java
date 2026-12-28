package com.legacyheroes.registry;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.block.ArcReactorBlockEntity;
import com.legacyheroes.block.SuitCaseBlockEntity;
import com.legacyheroes.block.SuitFabricatorBlockEntity;
import com.legacyheroes.block.SuitGantryBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, LegacyHeroes.MOD_ID);

    public static final RegistryObject<BlockEntityType<ArcReactorBlockEntity>> ARC_REACTOR =
            BLOCK_ENTITIES.register("arc_reactor", () -> BlockEntityType.Builder
                    .of(ArcReactorBlockEntity::new, ModBlocks.ARC_REACTOR.get())
                    .build(null));

    public static final RegistryObject<BlockEntityType<SuitFabricatorBlockEntity>> SUIT_FABRICATOR =
            BLOCK_ENTITIES.register("suit_fabricator", () -> BlockEntityType.Builder
                    .of(SuitFabricatorBlockEntity::new, ModBlocks.SUIT_FABRICATOR.get())
                    .build(null));

    public static final RegistryObject<BlockEntityType<SuitGantryBlockEntity>> SUIT_GANTRY =
            BLOCK_ENTITIES.register("suit_gantry", () -> BlockEntityType.Builder
                    .of(SuitGantryBlockEntity::new, ModBlocks.SUIT_GANTRY.get())
                    .build(null));

    public static final RegistryObject<BlockEntityType<SuitCaseBlockEntity>> SUIT_CASE =
            BLOCK_ENTITIES.register("suit_case", () -> BlockEntityType.Builder
                    .of(SuitCaseBlockEntity::new, ModBlocks.SUIT_CASE.get())
                    .build(null));

    private ModBlockEntities() {
    }
}
