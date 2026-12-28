package com.legacyheroes.hero;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.entity.MjolnirEntity;
import com.legacyheroes.registry.ModItems;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID)
public final class Worthiness {
    private Worthiness() {}

    public static boolean mayLift(ServerPlayer player) {
        return !player.isSpectator() && player.isAlive() && Profile.of(player).isWorthy();
    }

    private static void message(ServerPlayer player, String id) {
        player.displayClientMessage(Component.translatable("message.legacyheroes." + id, Profile.of(player).valor()), true);
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("valore").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            message(player, "valor");
            return Profile.of(player).valor();
        }).then(Commands.literal("prova").requires(source -> source.hasPermission(2)).executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            if (!player.isCreative()) {
                return 0;
            }
            award(player, 100);
            return 1;
        })));
    }

    public static void award(ServerPlayer player, int points) {
        Profile profile = Profile.of(player);
        int before = profile.valor();
        if ((before == 100 && points > 0) || (before == 0 && points < 0)) {
            return;
        }
        profile.setValor(before + points);
        Profile.broadcast(player);
        message(player, profile.isWorthy() ? "worthy" : "valor");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void deed(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || player.isCreative()) {
            return;
        }
        var victim = event.getEntity();
        if (victim instanceof Villager || victim instanceof IronGolem || victim instanceof TamableAnimal pet && pet.isTame()) {
            award(player, -40);
        } else if (victim instanceof WitherBoss || victim instanceof EnderDragon) {
            award(player, 40);
        } else if (victim instanceof Raider raider && raider.hasActiveRaid()) {
            award(player, 8);
        } else if (victim instanceof Enemy && player.serverLevel().isVillage(victim.blockPosition())) {
            award(player, 4);
        }
    }

    @SubscribeEvent
    public static void progress(AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isCreative()) {
            switch (event.getAdvancement().getId().toString()) {
                case "minecraft:story/cure_zombie_villager" -> award(player, 30);
                case "minecraft:adventure/hero_of_the_village" -> award(player, 25);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void dropped(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof ItemEntity drop
                && drop.getItem().is(ModItems.MJOLNIR.get()) && MjolnirEntity.plant(level, drop.position(), drop.getItem(), false)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void melee(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.getMainHandItem().is(ModItems.MJOLNIR.get()) && !mayLift(player)) {
            event.setCanceled(true);
        }
    }

    public static void checkHands(ServerPlayer player) {
        if (player.isSpectator() || !player.isAlive()) {
            return;
        }
        for (var hand : net.minecraft.world.InteractionHand.values()) {
            ItemStack item = player.getItemInHand(hand);
            if (item.is(ModItems.MJOLNIR.get()) && !mayLift(player)
                    && MjolnirEntity.plant(player.serverLevel(), player.position().add(0, 0.4, 0), item, false)) {
                player.setItemInHand(hand, ItemStack.EMPTY);
                message(player, "unworthy");
            }
        }
    }

    public static boolean claim(ServerPlayer player, ItemStack hammer) {
        if (!mayLift(player)) {
            message(player, "unworthy");
            return false;
        }
        Profile profile = Profile.of(player);
        boolean first = !profile.notes().getBoolean("ThunderGift");
        if (first && Hero.SUIT_SLOTS.stream().anyMatch(slot -> !player.getItemBySlot(slot).isEmpty()) && !Heroes.THOR.isWornBy(player)) {
            message(player, "remove_armor");
            return false;
        }
        if (!player.getMainHandItem().isEmpty()) {
            message(player, "free_hand");
            return false;
        }
        player.setItemSlot(EquipmentSlot.MAINHAND, hammer.copy());
        if (first) {
            if (!Heroes.THOR.isWornBy(player)) {
                player.setItemSlot(EquipmentSlot.HEAD, ModItems.THOR_HELMET.get().getDefaultInstance());
                player.setItemSlot(EquipmentSlot.CHEST, ModItems.THOR_CHESTPLATE.get().getDefaultInstance());
                player.setItemSlot(EquipmentSlot.LEGS, ModItems.THOR_LEGGINGS.get().getDefaultInstance());
                player.setItemSlot(EquipmentSlot.FEET, ModItems.THOR_BOOTS.get().getDefaultInstance());
            }
            profile.notes().putBoolean("ThunderGift", true);
            profile.saveNotes();
        }
        ThorHero.skyLightning(player.serverLevel(), player.position(), false);
        if (Heroes.THOR.isWornBy(player)) {
            ThorHero.animate(player, "thor_dress");
        }
        return true;
    }

    @SubscribeEvent
    public static void storm(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD
                || level.getGameTime() % 400 != 0 || !level.isThundering() || level.players().isEmpty() || level.random.nextInt(6) != 0) {
            return;
        }
        ServerPlayer player = level.players().get(level.random.nextInt(level.players().size()));
        Profile profile = Profile.of(player);
        if (player.isSpectator() || profile.notes().getBoolean("Starfall")) {
            return;
        }
        BlockPos near = player.blockPosition().offset(level.random.nextInt(65) - 32, 0, level.random.nextInt(65) - 32);
        if (!level.hasChunkAt(near) || !level.getWorldBorder().isWithinBounds(near)) {
            return;
        }
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, near);
        if (!level.isRainingAt(top) || !earth(level, top.below()) || top.distSqr(player.blockPosition()) < 144 || level.isVillage(top)) {
            return;
        }
        if (MjolnirEntity.plant(level, Vec3.atBottomCenterOf(top.above(56)), ModItems.MJOLNIR.get().getDefaultInstance(), true)) {
            profile.notes().putBoolean("Starfall", true);
            profile.saveNotes();
            player.sendSystemMessage(Component.translatable("message.legacyheroes.starfall", top.getX(), top.getZ()));
        }
    }

    private static boolean earth(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.STONE) || state.is(Blocks.SAND);
    }

    public static void impact(ServerLevel level, Vec3 point) {
        ThorHero.skyLightning(level, point, false);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, point.x, point.y, point.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.FLAME, point.x, point.y, point.z, 120, 1.5, 0.2, 1.5, 0.12);
        BlockPos center = BlockPos.containing(point.add(0, -0.1, 0));
        if (!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) || level.isVillage(center)) {
            return;
        }
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-3, -2, -3), center.offset(3, 2, 3))) {
            if (!earth(level, pos) && !level.isEmptyBlock(pos) && !level.getBlockState(pos).is(Blocks.GRASS)) {
                return;
            }
        }
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-2, 0, -2), center.offset(2, 0, 2))) {
            if (earth(level, pos) && pos.distSqr(center) <= 5 && earth(level, pos.below())) {
                level.removeBlock(pos, false);
                if (pos.distSqr(center) == 4) {
                    level.setBlockAndUpdate(pos.below(), Blocks.CRACKED_STONE_BRICKS.defaultBlockState());
                }
            }
        }
    }
}
