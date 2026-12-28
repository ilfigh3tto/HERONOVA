package com.legacyheroes.registry;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.block.ArcReactorBlock;
import com.legacyheroes.block.SuitCaseBlock;
import com.legacyheroes.block.SuitFabricatorBlock;
import com.legacyheroes.block.SuitGantryBlock;
import java.util.function.Supplier;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, LegacyHeroes.MOD_ID);

    public static final RegistryObject<Block> PALLADIUM_ORE =
            withItem("palladium_ore", () -> ore(Blocks.IRON_ORE, 3.0F));
    public static final RegistryObject<Block> DEEPSLATE_PALLADIUM_ORE =
            withItem("deepslate_palladium_ore", () -> ore(Blocks.DEEPSLATE_IRON_ORE, 4.5F));
    public static final RegistryObject<Block> TITANIUM_ORE =
            withItem("titanium_ore", () -> ore(Blocks.IRON_ORE, 3.5F));
    public static final RegistryObject<Block> DEEPSLATE_TITANIUM_ORE =
            withItem("deepslate_titanium_ore", () -> ore(Blocks.DEEPSLATE_IRON_ORE, 5.0F));
    public static final RegistryObject<Block> URU_ORE =
            withItem("uru_ore", () -> ore(Blocks.END_STONE, 6.0F));

    public static final RegistryObject<Block> PALLADIUM_BLOCK = withItem("palladium_block", ModBlocks::metal);
    public static final RegistryObject<Block> TITANIUM_BLOCK = withItem("titanium_block", ModBlocks::metal);

    public static final RegistryObject<Block> ARC_REACTOR = withItem("arc_reactor",
            () -> new ArcReactorBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(5.0F, 12.0F)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.NETHERITE_BLOCK)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(ArcReactorBlock.LIT) ? 14 : 2)));

    public static final RegistryObject<Block> SUIT_FABRICATOR = withItem("suit_fabricator",
            () -> new SuitFabricatorBlock(machine().lightLevel(state -> 6)));
    public static final RegistryObject<Block> SUIT_GANTRY = withItem("suit_gantry",
            () -> new SuitGantryBlock(machine().lightLevel(state -> 4)));

    public static final RegistryObject<Block> SUIT_CASE = withItem("suit_case",
            () -> new SuitCaseBlock(machine().lightLevel(state -> 9)));

    private ModBlocks() {
    }

    private static Block ore(Block base, float hardness) {
        return new DropExperienceBlock(
                BlockBehaviour.Properties.copy(base).strength(hardness, 6.0F).requiresCorrectToolForDrops(),
                UniformInt.of(0, 2));
    }

    private static BlockBehaviour.Properties machine() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(4.0F, 12.0F)
                .requiresCorrectToolForDrops()
                .sound(SoundType.NETHERITE_BLOCK)
                .noOcclusion();
    }

    private static Block metal() {
        return new Block(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK));
    }

    private static RegistryObject<Block> withItem(String name, Supplier<Block> supplier) {
        RegistryObject<Block> block = BLOCKS.register(name, supplier);
        ModItems.ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
        return block;
    }
}
