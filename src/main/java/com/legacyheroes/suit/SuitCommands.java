package com.legacyheroes.suit;

import com.legacyheroes.block.SuitFabricatorBlockEntity;
import com.legacyheroes.entity.SuitPieceEntity;
import com.legacyheroes.item.SuitCapsuleItem;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.network.ArmoryPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.registry.ModBlocks;
import com.legacyheroes.registry.ModItems;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/** Le azioni del giocatore sulle armature: costruire, indossare, richiamare, riporre. */
public final class SuitCommands {
    private static final int GANTRY_RANGE = 3;
    private static final double BLOCK_USE_RANGE = 8.0;
    private static final String PIECES = "Pieces";

    private SuitCommands() {
    }

    private static boolean fail(ServerPlayer player, String message, Object... arguments) {
        player.displayClientMessage(Component.translatable("message.legacyheroes." + message, arguments), true);
        return false;
    }

    static void give(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    // ------------------------------------------------------------ Tasto armatura (N)

    /** N: indossa o ripone. Accovacciati + N: apre la sala delle armature. */
    public static boolean onSuitKey(ServerPlayer player) {
        if (SuitAssembly.isRunning(player)) {
            return false;
        }
        if (player.isShiftKeyDown()) {
            return openArmory(player);
        }
        if (SuitPieces.wornMark(player) != null) {
            return dismiss(player);
        }
        ItemStack capsule = findCapsule(player.getInventory());
        if (!capsule.isEmpty()) {
            return deployCapsule(player, capsule);
        }
        Hangar.Bay bay = Hangar.of(player);
        Mark selected = Marks.get(bay.getSelected());
        if (selected == null || !bay.hasSuit(selected.number())) {
            return bay.hasImplants() || isNearGantry(player) ? openArmory(player) : fail(player, "no_suit");
        }
        return wear(player, selected);
    }

    private static boolean openArmory(ServerPlayer player) {
        boolean gantry = isNearGantry(player);
        if (!gantry && !Hangar.of(player).hasImplants() && !player.isCreative()) {
            return fail(player, "needs_implants");
        }
        sendArmory(player, ArmoryPacket.Mode.HANGAR, player.blockPosition(), true);
        return true;
    }

    private static ItemStack findCapsule(Inventory inventory) {
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).getItem() instanceof SuitCapsuleItem) {
                return inventory.getItem(i);
            }
        }
        return ItemStack.EMPTY;
    }

    public static boolean isNearGantry(Player player) {
        BlockPos center = player.blockPosition();
        return BlockPos.betweenClosedStream(center.offset(-GANTRY_RANGE, -2, -GANTRY_RANGE),
                        center.offset(GANTRY_RANGE, 1, GANTRY_RANGE))
                .anyMatch(pos -> player.level().getBlockState(pos).is(ModBlocks.SUIT_GANTRY.get()));
    }

    // ------------------------------------------------------------ Indossare

    /** Prende l'armatura dall'hangar col metodo della Mark, oppure con i bracci se si è sulla piattaforma. */
    public static boolean wear(ServerPlayer player, Mark mark) {
        Hangar.Bay bay = Hangar.of(player);
        if (SuitAssembly.isRunning(player) || !bay.hasSuit(mark.number())) {
            return false;
        }
        Mark.Assembly method = mark.assembly();
        boolean gantry = isNearGantry(player);
        if (gantry && method != Mark.Assembly.DROP) {
            method = Mark.Assembly.GANTRY;
        } else if (!canCall(player, bay, method)) {
            return false;
        }
        if (SuitPieces.wornMark(player) != null && !dismiss(player)) {
            return false;
        }
        bay.setSelected(mark.number());
        SuitAssembly.start(player, mark, method, bay.take(mark.number(), player.level().getGameTime()));
        return true;
    }

    private static boolean canCall(ServerPlayer player, Hangar.Bay bay, Mark.Assembly method) {
        if (player.isCreative()) {
            return method != Mark.Assembly.GANTRY || fail(player, "needs_gantry");
        }
        return switch (method) {
            case BRACELETS -> bay.hasImplants()
                    || player.getInventory().contains(new ItemStack(ModItems.BRACELETS.get()))
                    || fail(player, "needs_bracelets");
            case IMPLANTS, DROP -> bay.hasImplants() || fail(player, "needs_implants");
            default -> fail(player, "needs_gantry");
        };
    }

    public static boolean deployCapsule(ServerPlayer player, ItemStack capsule) {
        if (SuitAssembly.isRunning(player) || !(capsule.getItem() instanceof SuitCapsuleItem item)) {
            return false;
        }
        if (SuitPieces.wornMark(player) != null && !dismiss(player)) {
            return false;
        }
        Mark mark = item.getMark();
        Map<EquipmentSlot, ItemStack> pieces = SuitPieces.createNew(mark);
        if (capsule.hasTag() && capsule.getTag().contains(PIECES)) {
            pieces.putAll(SuitPieces.load(capsule.getTag().getList(PIECES, Tag.TAG_COMPOUND)));
        }
        SuitData.setEnergy(pieces.get(EquipmentSlot.CHEST), SuitData.getEnergy(capsule));
        capsule.shrink(1);
        SuitAssembly.start(player, mark, mark.assembly(), pieces);
        return true;
    }

    // ------------------------------------------------------------ Riporre

    public static boolean dismiss(ServerPlayer player) {
        Mark mark = SuitPieces.wornMark(player);
        if (mark == null) {
            return false;
        }
        boolean needsGantry = mark.assembly() == Mark.Assembly.GANTRY;
        if (needsGantry && !isNearGantry(player) && !player.isCreative()) {
            return fail(player, "needs_gantry_off");
        }
        stow(player, mark);
        player.level().playSound(null, player.blockPosition(), SoundEvents.IRON_DOOR_OPEN, SoundSource.PLAYERS, 0.7F, 1.4F);
        return true;
    }

    private static void stow(ServerPlayer player, Mark mark) {
        Map<EquipmentSlot, ItemStack> pieces = SuitPieces.collect(player, mark);
        pieces.values().forEach(SuitData::clearTransientState);
        switch (mark.assembly()) {
            case MANUAL -> pieces.values().forEach(stack -> give(player, stack));
            case SUITCASE, NANO -> {
                ItemStack capsule = new ItemStack(ModItems.capsule(mark));
                capsule.getOrCreateTag().put(PIECES, SuitPieces.save(pieces));
                SuitData.setEnergy(capsule, SuitData.getEnergy(pieces.getOrDefault(EquipmentSlot.CHEST, ItemStack.EMPTY)));
                give(player, capsule);
                if (mark.assembly() == Mark.Assembly.NANO) {
                    var dust = new DustParticleOptions(Vec3.fromRGB24(mark.primaryColor()).toVector3f(), 0.7F);
                    player.serverLevel().sendParticles(dust, player.getX(), player.getY() + 1.0, player.getZ(),
                            80, 0.4, 0.8, 0.4, 0.02);
                }
            }
            default -> {
                if (mark.assembly() != Mark.Assembly.GANTRY) {
                    pieces.forEach((slot, stack) -> SuitPieceEntity.launchAway(player, stack, slot));
                }
                Hangar.of(player).store(mark, pieces, player.level().getGameTime());
            }
        }
    }

    /** Alla morte l'armatura torna al sicuro invece di cadere a terra; la Mark I, fatta di rottami, cade. */
    public static void stowOnDeath(ServerPlayer player) {
        SuitAssembly.finishNow(player);
        Mark mark = SuitPieces.wornMark(player);
        if (mark != null && mark.assembly() != Mark.Assembly.MANUAL) {
            stow(player, mark);
        }
    }

    // ------------------------------------------------------------ Costruire

    public static boolean isFabricatorReachable(ServerPlayer player, BlockPos pos) {
        return player.level().isLoaded(pos) && player.level().getBlockEntity(pos) instanceof SuitFabricatorBlockEntity
                && pos.getCenter().distanceTo(player.position()) <= BLOCK_USE_RANGE;
    }

    public static boolean build(ServerPlayer player, Mark mark, BlockPos pos) {
        if (!isFabricatorReachable(player, pos)) {
            return false;
        }
        Hangar.Bay bay = Hangar.of(player);
        SuitFabricatorBlockEntity fabricator = (SuitFabricatorBlockEntity) player.level().getBlockEntity(pos);
        Mark.Tier tier = Marks.tier(mark);
        boolean free = player.isCreative();
        if (mark.assembly() == Mark.Assembly.MANUAL) {
            return fail(player, "build_by_hand");
        }
        if (bay.hasCompleteSuit(mark.number())) {
            return fail(player, "already_stored");
        }
        if (!free) {
            if (!bay.hasBuilt(mark.requires())) {
                return fail(player, "needs_previous", Marks.get(mark.requires()).displayName());
            }
            if (fabricator.getEnergy() < tier.energy()) {
                return fail(player, "needs_energy");
            }
            for (Mark.Cost cost : tier.costs()) {
                if (player.getInventory().countItem(itemOf(cost)) < cost.count()) {
                    return fail(player, "needs_materials");
                }
            }
            for (Mark.Cost cost : tier.costs()) {
                player.getInventory().clearOrCountMatchingItems(
                        stack -> stack.is(itemOf(cost)), cost.count(), player.inventoryMenu.getCraftSlots());
            }
            fabricator.useEnergy(tier.energy());
        }
        if (mark.assembly().isPortable()) {
            ItemStack capsule = new ItemStack(ModItems.capsule(mark));
            SuitData.setEnergy(capsule, mark.capacity());
            give(player, capsule);
            bay.markBuilt(mark.number());
        } else {
            bay.store(mark, SuitPieces.createNew(mark), player.level().getGameTime());
        }
        player.level().playSound(null, pos, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        player.displayClientMessage(Component.translatable("message.legacyheroes.built", mark.displayName()), false);
        return true;
    }

    public static Item itemOf(Mark.Cost cost) {
        return ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(cost.item()));
    }

    // ------------------------------------------------------------ Schermata

    /** Salva nell'hangar le armature complete che il giocatore porta smontate nello zaino. */
    public static void storeLooseSuits(ServerPlayer player) {
        for (Mark mark : Marks.all()) {
            boolean storable = mark.assembly() != Mark.Assembly.MANUAL && !mark.assembly().isPortable();
            if (storable && SuitPieces.wornMark(player) != mark && !Hangar.of(player).hasSuit(mark.number())
                    && SuitPieces.hasLooseSet(player.getInventory(), mark)) {
                Hangar.of(player).store(mark, SuitPieces.collect(player, mark), player.level().getGameTime());
            }
        }
    }

    public static void sendArmory(ServerPlayer player, ArmoryPacket.Mode mode, BlockPos pos, boolean open) {
        Hangar.Bay bay = Hangar.of(player);
        int energy = player.level().getBlockEntity(pos) instanceof SuitFabricatorBlockEntity fabricator
                ? fabricator.getEnergy() : 0;
        ModNetwork.sendTo(player, new ArmoryPacket(mode, pos, energy, bay.getSelected(), bay.builtNumbers(),
                bay.storedNumbers().stream().collect(java.util.stream.Collectors.toMap(number -> number,
                        number -> bay.energyOf(number, player.level().getGameTime()))), open));
    }
}
