package com.legacyheroes.registry;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.item.MarkArmorItem;
import com.legacyheroes.item.SuitCapsuleItem;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Marks;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, LegacyHeroes.MOD_ID);

    public static final RegistryObject<CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.legacyheroes"))
            .icon(() -> new ItemStack(ModItems.MINI_ARC_REACTOR.get()))
            .displayItems((parameters, output) -> ModItems.ITEMS.getEntries().stream()
                    .map(RegistryObject::get)
                    .filter(item -> !(item instanceof MarkArmorItem) && !(item instanceof SuitCapsuleItem)
                            && item != ModItems.MICRO_MISSILE.get())
                    .forEach(output::accept))
            .build());

    /** Tutte le Mark, già cariche. */
    public static final RegistryObject<CreativeModeTab> ARMORS = TABS.register("armors", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.legacyheroes.armors"))
            .icon(() -> new ItemStack(ModItems.markPiece(Marks.get(3), ArmorItem.Type.HELMET)))
            .withTabsBefore(MAIN.getKey())
            .displayItems((parameters, output) -> {
                ModItems.capsules().forEach(capsule -> output.accept(charged(capsule.get())));
                Marks.all().forEach(mark -> {
                    for (ArmorItem.Type type : ArmorItem.Type.values()) {
                        output.accept(charged(ModItems.markPiece(mark, type)));
                    }
                });
            })
            .build());

    private ModCreativeTabs() {
    }

    private static ItemStack charged(Item item) {
        ItemStack stack = new ItemStack(item);
        SuitData.setEnergy(stack, SuitData.getCapacity(stack));
        return stack;
    }
}
