package com.legacyheroes.hero;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Un incarico volontario per professione; il commercio normale resta sul clic destro senza Maiusc. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID)
public final class Mentors {
    public enum Path {
        WEB("web", VillagerProfession.FLETCHER, Items.SPIDER_EYE, 8),
        MYSTIC("mystic", VillagerProfession.LIBRARIAN, Items.AMETHYST_SHARD, 12),
        GAMMA("gamma", VillagerProfession.CLERIC, Items.SLIME_BALL, 16);

        final String id;
        final VillagerProfession profession;
        final Item sample;
        final int count;

        Path(String id, VillagerProfession profession, Item sample, int count) {
            this.id = id;
            this.profession = profession;
            this.sample = sample;
            this.count = count;
        }

        Item prize() {
            return switch (this) {
                case WEB -> ModItems.WEB_SHOOTER.get();
                case MYSTIC -> ModItems.SLING_RING.get();
                case GAMMA -> ModItems.GAMMA_SERUM.get();
            };
        }
    }

    @SubscribeEvent
    public static void approach(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Villager villager) || villager.isBaby() || !villager.isAlive()
                || event.getHand() != InteractionHand.MAIN_HAND || !event.getEntity().isShiftKeyDown() || event.getEntity().isSpectator()) {
            return;
        }
        for (Path path : Path.values()) {
            if (villager.getVillagerData().getProfession() == path.profession) {
                if (event.getEntity() instanceof ServerPlayer player) {
                    visit(player, path);
                }
                event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
                event.setCanceled(true);
                return;
            }
        }
    }

    public static void visit(ServerPlayer player, Path path) {
        Profile profile = Profile.of(player);
        String key = "mentor_" + path.id;
        int step = profile.notes().getInt(key);
        if (step == 0) {
            profile.notes().putInt(key, 1);
        } else if (step == 1 && player.getMainHandItem().is(path.sample) && player.getMainHandItem().getCount() >= path.count) {
            player.getMainHandItem().shrink(path.count);
            ItemStack prize = path.prize().getDefaultInstance();
            if (!player.getInventory().add(prize)) {
                player.drop(prize, false);
            }
            profile.notes().putInt(key, 2);
            step = 2;
        }
        profile.saveNotes();
        player.sendSystemMessage(Component.translatable(step == 2 ? "mentor.legacyheroes.complete" : "mentor.legacyheroes." + path.id));
    }
    private Mentors() {}
}
