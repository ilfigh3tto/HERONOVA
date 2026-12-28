package com.legacyheroes.client;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.render.ArcReactorRenderer;
import com.legacyheroes.client.render.BifrostRenderer;
import com.legacyheroes.client.render.BoulderRenderer;
import com.legacyheroes.client.render.IronLegionRenderer;
import com.legacyheroes.client.render.MetalLayer;
import com.legacyheroes.client.render.MjolnirRenderer;
import com.legacyheroes.client.render.NanoShader;
import com.legacyheroes.client.render.PortalRenderer;
import com.legacyheroes.client.render.PortalViews;
import com.legacyheroes.client.render.ReactorLayer;
import com.legacyheroes.client.render.SuitCaseRenderer;
import com.legacyheroes.client.render.SuitEntityRenderer;
import com.legacyheroes.client.render.SuitFabricatorRenderer;
import com.legacyheroes.client.render.SuitGantryRenderer;
import com.legacyheroes.client.screen.ArcReactorScreen;
import com.legacyheroes.registry.ModBlockEntities;
import com.legacyheroes.registry.ModEntities;
import com.legacyheroes.registry.ModMenus;
import java.io.IOException;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClientSetup {
    private ClientSetup() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(ModMenus.ARC_REACTOR.get(), ArcReactorScreen::new));
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.MJOLNIR.get(), MjolnirRenderer::new);
        event.registerEntityRenderer(ModEntities.MISSILE.get(), context -> new ThrownItemRenderer<>(context, 0.6F, true));
        event.registerEntityRenderer(ModEntities.IRON_LEGION.get(), IronLegionRenderer::new);
        event.registerEntityRenderer(ModEntities.SUIT.get(), SuitEntityRenderer::new);
        event.registerEntityRenderer(ModEntities.PORTAL.get(), PortalRenderer::new);
        event.registerEntityRenderer(ModEntities.BOULDER.get(), BoulderRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SUIT_CASE.get(), SuitCaseRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SUIT_GANTRY.get(), SuitGantryRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ARC_REACTOR.get(), ArcReactorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SUIT_FABRICATOR.get(), SuitFabricatorRenderer::new);
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (String skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new ReactorLayer(renderer));
            }
        }
    }

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent event) throws IOException {
        NanoShader.register(event);
        PortalViews.registerShader(event);
        MetalLayer.register(event);
    }

    @SubscribeEvent
    public static void registerSkies(net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent event) {
        com.legacyheroes.client.render.SpaceSky.register(event);
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(ModKeys.AIM);
        event.register(ModKeys.WHEEL);
        ModKeys.ABILITIES.values().forEach(event::register);
    }

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerBelowAll("helmet_hud", new HelmetHud());
        event.registerAboveAll("ability_bar", new AbilityBar());
        event.registerAboveAll("bifrost_tunnel", new BifrostRenderer());
    }
}
