package com.legacyheroes.hero;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.entity.MjolnirEntity;
import com.legacyheroes.entity.PortalEntity;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.registry.ModDamageTypes;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.suit.GantryControl;
import com.legacyheroes.suit.SuitAssembly;
import com.legacyheroes.suit.SuitCommands;
import com.legacyheroes.util.Velocity;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.MissingMappingsEvent;

@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID)
public final class HeroEvents {
    private static final double CLOAK_VISIBILITY = 0.07;
    /** Ultima scala nota di ogni giocatore, per ricalcolare l'ingombro solo quando cambia. */
    private static final Map<Player, Float> KNOWN_SCALE = new WeakHashMap<>();

    private HeroEvents() {
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        updateSize(event.player);
        if (event.player instanceof ServerPlayer player) {
            Velocity.track(player);
            GantryControl.tick(player);
            SuitAssembly.tick(player);
            Hero hero = Heroes.wornBy(player);
            HeroFlight.serverTick(player, hero);
            if (hero != Heroes.DOCTOR_STRANGE) {
                Spells.stop(player);
                Illusions.forget(player);
            }
            if (hero != Heroes.THOR) {
                SkySlam.forget(player);
            }
            if (hero != Heroes.HULK) {
                PunyGod.forget(player);
            }
            if (hero != null) {
                hero.serverTick(player);
            }
            Combat.tick(player, hero);
            Worthiness.checkHands(player);
            SpaceTravel.tick(player, hero);
            ForgeScene.tick(player);
            Palladium.tick(player);
            Landing.tick(player, hero);
        }
    }

    private static synchronized void updateSize(Player player) {
        float scale = Heroes.scaleOf(player);
        Float previous = KNOWN_SCALE.put(player, scale);
        if (previous == null ? scale != 1.0F : previous != scale) {
            player.refreshDimensions();
        }
    }

    @SubscribeEvent
    public static void onSize(EntityEvent.Size event) {
        // Durante la costruzione dell'entità l'inventario non esiste ancora
        if (event.getEntity() instanceof Player player && player.getInventory() != null) {
            float scale = Heroes.scaleOf(player);
            if (scale != 1.0F) {
                event.setNewSize(event.getNewSize().scale(scale));
                event.setNewEyeHeight(event.getNewEyeHeight() * scale);
            }
        }
    }

    /** Le immunità totali vanno annullate prima, così non si vedono né sentono i colpi. */
    @SubscribeEvent
    public static void onAttacked(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Hero hero = Heroes.wornBy(player);
            if (hero != null && hero != Heroes.IRON_MAN && hero.modifyDamage(player, event.getSource(), event.getAmount()) <= 0.0F) {
                event.setCanceled(true);
            } else if (hero == Heroes.DOCTOR_STRANGE && (Illusions.decoys(player, event.getSource()) || Spells.reflects(player, event.getSource(), event.getAmount()))) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (event.getSource().getDirectEntity() instanceof ServerPlayer attacker
                && !event.getSource().is(ModDamageTypes.ENERGY_BEAM) && !event.getSource().is(ModDamageTypes.DIVINE_LIGHTNING)) {
            Hero hero = Heroes.wornBy(attacker);
            if (hero != null) {
                hero.onMeleeHit(attacker, event);
            }
        }
        if (event.getEntity() instanceof Player player) {
            Hero hero = Heroes.wornBy(player);
            if (hero != null) {
                float amount = hero.modifyDamage(player, event.getSource(), event.getAmount());
                event.setAmount(amount);
                event.setCanceled(amount <= 0.0F);
            }
        }
    }

    /** Con l'occultamento attivo i mostri ti notano solo da vicinissimo, anche se indossi un'armatura. */
    @SubscribeEvent
    public static void onVisibility(LivingEvent.LivingVisibilityEvent event) {
        LivingEntity entity = event.getEntity();
        if (SuitData.isCloaked(entity.getItemBySlot(EquipmentSlot.CHEST)) && entity.isInvisible()) {
            event.modifyVisibility(CLOAK_VISIBILITY);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            endMoves(player);
            PortalEntity.close(player);
        }
        if (event.getEntity() instanceof ServerPlayer player && Heroes.HULK.isWornBy(player)) {
            // Chi muore è Banner: la sua armatura vera torna al suo posto prima che gli oggetti cadano
            HulkHero.restoreBanner(player);
        }
        if (event.getEntity() instanceof ServerPlayer player
                && !player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
            SuitCommands.stowOnDeath(player);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Profile.broadcast(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Profile.broadcast(player);
        }
    }

    @SubscribeEvent
    public static void onDimensionChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            endMoves(player);
            Profile.broadcast(player);
        }
    }

    /** Chi entra nel raggio visivo riceve subito l'aspetto di quel giocatore. */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher) {
            Profile.of(target).send(target, watcher);
        }
    }

    private static void endMoves(ServerPlayer player) {
        ForgeScene.forget(player);
        SkySlam.forget(player);
        PunyGod.forget(player);
        Spells.forget(player);
        Illusions.forget(player);
        Landing.forget(player);
        Combat.forget(player);
        ChestBeam.forget(player);
    }

    /** Se il giocatore esce mentre martello o armatura sono in volo, li riceve prima del salvataggio. */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MjolnirEntity.recallAll(player);
            SuitAssembly.finishNow(player);
            BifrostTravel.forget(player);
            GantryControl.forget(player);
            Velocity.forget(player);
            endMoves(player);
            PortalEntity.close(player);
            AbilityCooldowns.forget(player.getUUID());
        }
    }

    /** Nella versione 0.1 esisteva solo "iron_man_*": quei pezzi diventano la Mark III. */
    @SubscribeEvent
    public static void onMissingMappings(MissingMappingsEvent event) {
        // Fino alla 0.2 i pezzi in volo erano entità: ora li disegnano i client
        event.getMappings(ForgeRegistries.Keys.ENTITY_TYPES, LegacyHeroes.MOD_ID).stream()
                .filter(mapping -> mapping.getKey().getPath().equals("suit_piece"))
                .forEach(MissingMappingsEvent.Mapping::ignore);
        for (var mapping : event.getMappings(ForgeRegistries.Keys.ITEMS, LegacyHeroes.MOD_ID)) {
            for (ArmorItem.Type type : ArmorItem.Type.values()) {
                if (mapping.getKey().getPath().equals("iron_man_" + type.getName())) {
                    mapping.remap(ModItems.markPiece(Marks.get(3), type));
                }
            }
        }
    }
}
