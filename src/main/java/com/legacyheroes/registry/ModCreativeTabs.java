package com.legacyheroes.registry;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModCreativeTabs {
    private static final int COLUMNS = 9;

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, LegacyHeroes.MOD_ID);

    /** Una riga per argomento: macchinari, minerali, componenti, oggetti degli eroi. */
    public static final RegistryObject<CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.legacyheroes"))
            .icon(() -> new ItemStack(ModItems.MINI_ARC_REACTOR.get()))
            .withTabFactory(builder -> new GridTab(builder, ModCreativeTabs::objects))
            .displayItems((parameters, output) -> objects().stream().filter(stack -> !stack.isEmpty()).forEach(output::accept))
            .build());

    /** Due costumi per riga, con una casella libera in mezzo. */
    public static final RegistryObject<CreativeModeTab> ARMORS = TABS.register("armors", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.legacyheroes.armors"))
            .icon(() -> new ItemStack(ModItems.markPiece(Marks.get(3), ArmorItem.Type.HELMET)))
            .withTabsBefore(MAIN.getKey())
            .withTabFactory(builder -> new GridTab(builder, ModCreativeTabs::suits))
            .displayItems((parameters, output) -> suits().stream().filter(stack -> !stack.isEmpty()).forEach(output::accept))
            .build());

    /** Una scheda con caselle vuote: Minecraft non le accetta fra gli oggetti, ma le mostra se sono nell'elenco finale. */
    private static final class GridTab extends CreativeModeTab {
        private final Supplier<List<ItemStack>> grid;

        private GridTab(Builder builder, Supplier<List<ItemStack>> grid) {
            super(builder);
            this.grid = grid;
        }

        @Override
        public Collection<ItemStack> getDisplayItems() {
            return grid.get();
        }
    }

    private ModCreativeTabs() {
    }

    private static List<ItemStack> objects() {
        List<ItemStack> grid = new ArrayList<>();
        row(grid, ModBlocks.ARC_REACTOR.get(), ModBlocks.SUIT_FABRICATOR.get(), ModBlocks.SUIT_GANTRY.get(), ModBlocks.SUIT_CASE.get());
        row(grid, ModBlocks.PALLADIUM_ORE.get(), ModBlocks.DEEPSLATE_PALLADIUM_ORE.get(), ModItems.RAW_PALLADIUM.get(),
                ModItems.PALLADIUM_INGOT.get(), ModBlocks.PALLADIUM_BLOCK.get());
        row(grid, ModBlocks.TITANIUM_ORE.get(), ModBlocks.DEEPSLATE_TITANIUM_ORE.get(), ModItems.RAW_TITANIUM.get(),
                ModItems.TITANIUM_INGOT.get(), ModBlocks.TITANIUM_BLOCK.get());
        row(grid, ModBlocks.URU_ORE.get(), ModItems.RAW_URU.get(), ModItems.URU_INGOT.get());
        row(grid, ModItems.GOLD_TITANIUM_INGOT.get(), ModItems.STARK_CIRCUIT.get(), ModItems.REPULSOR.get(), ModItems.CAVE_REACTOR.get(), ModItems.MINI_ARC_REACTOR.get(),
                ModItems.NEW_ELEMENT_CORE.get(), ModItems.NANITES.get(), ModItems.BRACELETS.get(), ModItems.SUBDERMAL_IMPLANTS.get());
        row(grid, ModItems.MJOLNIR.get(), ModItems.STORMBREAKER.get(), ModItems.WEB_SHOOTER.get(), ModItems.SLING_RING.get(),
                ModItems.EYE_OF_AGAMOTTO.get(), ModItems.GAMMA_SERUM.get(), ModItems.CHLOROPHYLL.get());
        return grid;
    }

    private static List<ItemStack> suits() {
        List<ItemStack> grid = new ArrayList<>();
        List<List<ItemStack>> suits = new ArrayList<>();
        suits.add(stacks(List.of(ModItems.THOR_HELMET.get(), ModItems.THOR_CHESTPLATE.get(), ModItems.THOR_LEGGINGS.get(), ModItems.THOR_BOOTS.get())));
        suits.add(stacks(ModItems.costume("spider_man")));
        suits.add(stacks(ModItems.costume("doctor_strange")));
        // Valigetta e reattori a naniti accanto a Strange, per riempire la riga
        suits.add(ModItems.capsules().stream().map(capsule -> charged(capsule.get())).toList());
        for (Mark mark : Marks.all()) {
            suits.add(stacks(Arrays.stream(ArmorItem.Type.values()).map(type -> ModItems.markPiece(mark, type)).toList()));
        }
        for (int i = 0; i < suits.size(); i++) {
            grid.addAll(suits.get(i));
            // La quinta casella resta libera fra il primo costume e il secondo
            pad(grid, i % 2 == 0 ? grid.size() / COLUMNS * COLUMNS + 5 : grid.size());
            if (i % 2 == 1) {
                pad(grid, (grid.size() + COLUMNS - 1) / COLUMNS * COLUMNS);
            }
        }
        return grid;
    }

    private static List<ItemStack> stacks(List<Item> items) {
        return items.stream().map(ModCreativeTabs::charged).toList();
    }

    private static void row(List<ItemStack> grid, ItemLike... items) {
        for (ItemLike item : items) {
            grid.add(new ItemStack(item));
        }
        pad(grid, (grid.size() + COLUMNS - 1) / COLUMNS * COLUMNS);
    }

    private static void pad(List<ItemStack> grid, int size) {
        while (grid.size() < size) {
            grid.add(ItemStack.EMPTY);
        }
    }

    private static ItemStack charged(Item item) {
        ItemStack stack = new ItemStack(item);
        SuitData.setEnergy(stack, SuitData.getCapacity(stack));
        return stack;
    }
}
