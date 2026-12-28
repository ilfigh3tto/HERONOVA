package com.legacyheroes;

import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.registry.ModBlockEntities;
import com.legacyheroes.registry.ModBlocks;
import com.legacyheroes.registry.ModCreativeTabs;
import com.legacyheroes.registry.ModEntities;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.registry.ModMenus;
import com.legacyheroes.registry.ModSounds;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import software.bernie.geckolib.GeckoLib;

@Mod(LegacyHeroes.MOD_ID)
public class LegacyHeroes {
    public static final String MOD_ID = "legacyheroes";

    public LegacyHeroes(FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();

        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        ModMenus.MENUS.register(modBus);
        ModSounds.SOUNDS.register(modBus);
        ModCreativeTabs.TABS.register(modBus);

        modBus.addListener(ModEntities::registerAttributes);

        ModNetwork.register();
        GeckoLib.initialize();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
