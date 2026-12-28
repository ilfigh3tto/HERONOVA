package com.legacyheroes.suit;

import com.legacyheroes.block.SuitCaseBlock;
import com.legacyheroes.block.SuitCaseBlockEntity;
import com.legacyheroes.block.SuitFabricatorBlockEntity;
import com.legacyheroes.entity.SuitEntity;
import com.legacyheroes.hero.Costumes;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.item.SuitCapsuleItem;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.network.ArmoryPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.network.SuitOrdersPacket;
import com.legacyheroes.registry.ModBlocks;
import com.legacyheroes.registry.ModItems;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/** Le azioni del giocatore sulle armature: costruire, indossare, richiamare, lasciare in piedi, riporre. */
public final class SuitCommands {
    private static final double BLOCK_USE_RANGE = 8.0;
    /** Oltre questa distanza l'armatura non parte dalla teca ma scende dal cielo. */
    private static final double CASE_RANGE = 160.0;
    private static final double ORDER_RANGE = 48.0;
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

    // ------------------------------------------------------------ Tasto costume (B)

    /** B: toglie il costume, oppure richiama l'ultimo indossato. Accovacciati + B: apre la sala delle armature. */
    public static boolean onSuitKey(ServerPlayer player) {
        if (SuitAssembly.isRunning(player)) {
            return SuitAssembly.isOnGantry(player) && GantryControl.under(player) == null && fail(player, "gantry_paused");
        }
        if (player.isShiftKeyDown()) {
            return openArmory(player);
        }
        if (SuitPieces.wornMark(player) != null) {
            return dismiss(player);
        }
        Hero worn = Heroes.wornBy(player);
        if (worn != null) {
            return worn.undress(player);
        }
        Hangar.Bay bay = Hangar.of(player);
        Hero lastHero = bay.lastHero();
        if (lastHero != null && lastHero.dressUp(player)) {
            return true;
        }
        Mark last = Marks.get(bay.getSelected());
        if (last != null && (isReady(player, bay, last) || !findStanding(player, last).isEmpty())) {
            return recall(player, bay, last);
        }
        ItemStack capsule = findCapsule(player.getInventory(), null);
        if (!capsule.isEmpty()) {
            return deployCapsule(player, capsule);
        }
        Hero carried = Costumes.carried(player);
        if (carried != null) {
            return carried.dressUp(player);
        }
        if (bay.hasGamma()) {
            return Heroes.HULK.dressUp(player);
        }
        return bay.hasImplants() ? openArmory(player) : fail(player, "no_suit");
    }

    private static boolean isReady(ServerPlayer player, Hangar.Bay bay, Mark mark) {
        return !findCapsule(player.getInventory(), mark).isEmpty() || bay.hasSuit(mark.number())
                || mark.assembly() == Mark.Assembly.MANUAL && SuitPieces.hasLooseSet(player.getInventory(), mark);
    }

    /** L'armatura può trovarsi in piedi nel mondo, nel suo contenitore, nella sala o smontata nello zaino. */
    private static boolean recall(ServerPlayer player, Hangar.Bay bay, Mark mark) {
        List<SuitEntity> standing = findStanding(player, mark);
        if (!standing.isEmpty()) {
            standing.get(0).setOrder(SuitEntity.Order.COME);
            return true;
        }
        ItemStack capsule = findCapsule(player.getInventory(), mark);
        if (!capsule.isEmpty()) {
            return deployCapsule(player, capsule);
        }
        if (bay.hasSuit(mark.number())) {
            return wear(player, mark);
        }
        SuitAssembly.start(player, mark, Mark.Assembly.MANUAL, SuitPieces.collect(player, mark), null, null);
        return true;
    }

    private static List<SuitEntity> findStanding(ServerPlayer player, Mark mark) {
        return SuitEntity.of(player).stream().filter(suit -> suit.mark() == mark).toList();
    }

    private static boolean openArmory(ServerPlayer player) {
        if (!Hangar.of(player).hasImplants() && !player.isCreative()) {
            return fail(player, "needs_implants");
        }
        sendArmory(player, ArmoryPacket.Mode.HANGAR, player.blockPosition(), true);
        return true;
    }

    /** @param mark la Mark cercata, o null per accettarle tutte */
    private static ItemStack findCapsule(Inventory inventory, Mark mark) {
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).getItem() instanceof SuitCapsuleItem item && (mark == null || item.getMark() == mark)) {
                return inventory.getItem(i);
            }
        }
        return ItemStack.EMPTY;
    }

    // ------------------------------------------------------------ Indossare

    /** I bracci lavorano sulle armature rigide; valigetta, naniti, rottami e Hulkbuster hanno il loro modo. */
    public static boolean canUseGantry(Mark mark) {
        return mark != null && !mark.assembly().isPortable() && mark.assembly() != Mark.Assembly.MANUAL
                && mark.assembly() != Mark.Assembly.DROP;
    }

    static boolean wearOnGantry(ServerPlayer player, Mark mark, BlockPos platform) {
        Hangar.Bay bay = Hangar.of(player);
        if (SuitAssembly.isRunning(player) || !canUseGantry(mark) || !bay.hasSuit(mark.number()) || SuitPieces.wornMark(player) != null) {
            return false;
        }
        bay.setSelected(mark.number());
        SuitAssembly.start(player, mark, Mark.Assembly.GANTRY, bay.take(mark.number(), player.level().getGameTime()), platform, null);
        return true;
    }

    static boolean removeOnGantry(ServerPlayer player, Mark mark, BlockPos platform) {
        if (SuitAssembly.isRunning(player) || !canUseGantry(mark)) {
            return false;
        }
        for (EquipmentSlot slot : Hero.SUIT_SLOTS) {
            SuitData.clearTransientState(player.getItemBySlot(slot));
        }
        SuitAssembly.startLeaving(player, mark, Mark.Assembly.GANTRY, platform, null);
        return true;
    }

    /** Richiama l'armatura con il suo metodo, quello del film. Sopra una piattaforma ci pensano i bracci. */
    public static boolean wear(ServerPlayer player, Mark mark) {
        Hangar.Bay bay = Hangar.of(player);
        if (SuitAssembly.isRunning(player) || !bay.hasSuit(mark.number())) {
            return false;
        }
        BlockPos platform = GantryControl.under(player);
        if (platform != null && canUseGantry(mark)) {
            return wearOnGantry(player, mark, platform);
        }
        if (!canCall(player, bay, mark.assembly()) || SuitPieces.wornMark(player) != null && !dismiss(player)) {
            return false;
        }
        SuitAssembly.finishNow(player);
        bay.setSelected(mark.number());
        Map<EquipmentSlot, ItemStack> pieces = bay.take(mark.number(), player.level().getGameTime());
        BlockPos home = reachableHome(player, mark);
        if (home != null) {
            openCase(player.level(), home);
        }
        if (mark.assembly() == Mark.Assembly.AUTOPILOT) {
            Vec3 start = home != null ? caseFront(player.level(), home) : skyStart(player);
            float yaw = home != null ? player.level().getBlockState(home).getValue(SuitCaseBlock.FACING).toYRot() : player.getYRot();
            SuitEntity.spawn(player, mark, pieces, start, yaw, SuitEntity.Order.COME);
            player.level().playSound(null, BlockPos.containing(start), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.5F, 0.8F);
        } else {
            Vec3 origin = home == null || mark.assembly() == Mark.Assembly.DROP ? null : Vec3.atCenterOf(home).add(0.0, 0.5, 0.0);
            SuitAssembly.start(player, mark, mark.assembly(), pieces, null, origin);
        }
        return true;
    }

    /** In alto e alle spalle, dove il cielo è libero. */
    private static Vec3 skyStart(ServerPlayer player) {
        Vec3 behind = Vec3.directionFromRotation(0.0F, player.getYRot() + 180.0F + player.getRandom().nextInt(90) - 45);
        for (double distance = 30.0; distance > 4.0; distance -= 4.0) {
            Vec3 spot = player.position().add(behind.scale(distance * 0.8)).add(0.0, distance * 0.7, 0.0);
            if (player.level().noCollision(AABB.ofSize(spot.add(0.0, 1.0, 0.0), 0.8, 2.0, 0.8))) {
                return spot;
            }
        }
        return player.position().add(behind.scale(2.0));
    }

    private static boolean canCall(ServerPlayer player, Hangar.Bay bay, Mark.Assembly method) {
        // Anche in creativa la Mark II resta un'armatura da montare con i bracci
        return switch (method) {
            case GANTRY -> fail(player, "needs_gantry");
            case BRACELETS -> player.isCreative() || bay.hasImplants()
                    || player.getInventory().contains(new ItemStack(ModItems.BRACELETS.get())) || fail(player, "needs_bracelets");
            default -> player.isCreative() || bay.hasImplants() || fail(player, "needs_implants");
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
        SuitAssembly.finishNow(player);
        Hangar.of(player).setSelected(mark.number());
        SuitAssembly.start(player, mark, mark.assembly(), pieces, null, null);
        return true;
    }

    // ------------------------------------------------------------ Riporre

    /** Ogni armatura se ne va come nei film: la Mark II e le altre rigide solo sulla piattaforma. */
    public static boolean dismiss(ServerPlayer player) {
        Mark mark = SuitPieces.wornMark(player);
        if (mark == null) {
            return false;
        }
        BlockPos platform = GantryControl.under(player);
        if (platform != null && canUseGantry(mark)) {
            return removeOnGantry(player, mark, platform);
        }
        Vec3 home = reachableHome(player, mark) == null ? null : Vec3.atCenterOf(reachableHome(player, mark)).add(0.0, 0.5, 0.0);
        switch (mark.assembly()) {
            case GANTRY -> {
                return fail(player, "needs_gantry_off");
            }
            case AUTOPILOT -> {
                return leave(player, SuitEntity.Order.HOME);
            }
            case NANO -> SuitAssembly.startLeaving(player, mark, Mark.Assembly.NANO, null, null);
            default -> {
                stow(player, mark);
                SuitAssembly.startLeaving(player, mark, mark.assembly(), null, home);
            }
        }
        return true;
    }

    /** Il pilota esce e l'armatura resta un'entità a sé. */
    private static boolean leave(ServerPlayer player, SuitEntity.Order order) {
        Mark mark = SuitPieces.wornMark(player);
        Map<EquipmentSlot, ItemStack> pieces = SuitPieces.collect(player, mark);
        pieces.values().forEach(SuitData::clearTransientState);
        SuitEntity suit = SuitEntity.spawn(player, mark, pieces, player.position(), player.yBodyRot, order);
        suit.setOpen(true);
        Vec3 forward = Vec3.directionFromRotation(0.0F, player.yBodyRot).scale(0.9 + 0.5 * mark.scale());
        if (player.level().noCollision(player, player.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(player.position().add(forward)))) {
            player.teleportTo(player.getX() + forward.x, player.getY(), player.getZ() + forward.z);
        }
        player.hurtMarked = true;
        return true;
    }

    /** N: esce dall'armatura e la lascia in piedi, pronta a ricevere ordini. */
    public static boolean eject(ServerPlayer player) {
        Mark mark = SuitPieces.completeMark(player);
        if (mark == null || !mark.assembly().isAutonomous() || SuitAssembly.isRunning(player)) {
            return fail(player, "cannot_eject");
        }
        leave(player, SuitEntity.Order.STAY);
        fail(player, "ejected");
        return true;
    }

    /** N senza costume: gli ordini per la propria armatura più vicina. */
    public static void openNearestOrders(ServerPlayer player) {
        SuitEntity.of(player).stream().filter(suit -> suit.distanceTo(player) < ORDER_RANGE)
                .min(Comparator.comparingDouble(player::distanceToSqr))
                .ifPresentOrElse(suit -> openOrders(player, suit), () -> fail(player, "no_standing_suit"));
    }

    public static void openOrders(ServerPlayer player, SuitEntity suit) {
        ModNetwork.sendTo(player, new SuitOrdersPacket(suit.getId(), suit.order()));
    }

    public static void onOrder(ServerPlayer player, SuitEntity suit, SuitEntity.Order order) {
        if (!player.getUUID().equals(suit.getOwnerUUID()) || suit.distanceTo(player) > ORDER_RANGE * 2.0) {
            return;
        }
        if (order == SuitEntity.Order.COME && (Heroes.wornBy(player) != null || SuitAssembly.isRunning(player))) {
            fail(player, "already_wearing");
            return;
        }
        suit.setOrder(order);
        fail(player, "order_" + order.name().toLowerCase(Locale.ROOT));
    }

    /** Sposta l'armatura dal corpo al posto in cui si conserva. */
    static void stow(ServerPlayer player, Mark mark) {
        Map<EquipmentSlot, ItemStack> pieces = SuitPieces.collect(player, mark);
        pieces.values().forEach(SuitData::clearTransientState);
        switch (mark.assembly()) {
            case MANUAL -> pieces.values().forEach(stack -> give(player, stack));
            case SUITCASE, NANO -> {
                ItemStack capsule = new ItemStack(ModItems.capsule(mark));
                capsule.getOrCreateTag().put(PIECES, SuitPieces.save(pieces));
                SuitData.setEnergy(capsule, SuitData.getEnergy(pieces.getOrDefault(EquipmentSlot.CHEST, ItemStack.EMPTY)));
                give(player, capsule);
            }
            default -> Hangar.of(player).store(mark, pieces, player.level().getGameTime());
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

    // ------------------------------------------------------------ Teche

    /** La teca di quella Mark, se è vicina abbastanza da veder uscire l'armatura; altrimenti null. */
    private static BlockPos reachableHome(ServerPlayer player, Mark mark) {
        GlobalPos home = Hangar.of(player).home(mark.number());
        boolean reachable = home != null && home.dimension() == player.level().dimension() && player.level().isLoaded(home.pos())
                && player.level().getBlockState(home.pos()).is(ModBlocks.SUIT_CASE.get())
                && home.pos().getCenter().distanceTo(player.position()) < CASE_RANGE;
        return reachable ? home.pos() : null;
    }

    public static Vec3 caseFront(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        Direction facing = state.is(ModBlocks.SUIT_CASE.get()) ? state.getValue(SuitCaseBlock.FACING) : Direction.NORTH;
        return Vec3.atBottomCenterOf(pos).add(facing.getStepX() * 0.95, 0.15, facing.getStepZ() * 0.95);
    }

    public static void openCase(Level level, BlockPos pos) {
        level.blockEvent(pos, ModBlocks.SUIT_CASE.get(), SuitCaseBlockEntity.OPEN_EVENT, 0);
        level.playSound(null, pos, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.5F, 1.6F);
    }

    /** Clic sulla teca: chi esce dall'armatura la affida lì; se è vuota si sceglie chi ci abita; se è piena la si chiama. */
    public static void useCase(ServerPlayer player, SuitCaseBlockEntity suitCase) {
        if (suitCase.isAssigned() && !suitCase.isOwnedBy(player)) {
            fail(player, "case_taken");
            return;
        }
        Mark worn = SuitPieces.wornMark(player);
        if (worn != null && !player.isShiftKeyDown() && canUseGantry(worn) && (!suitCase.isAssigned() || suitCase.mark() == worn.number())) {
            suitCase.assign(player, worn);
            dismiss(player);
            return;
        }
        if (suitCase.isPresent() && worn == null && !player.isShiftKeyDown()) {
            wear(player, Marks.get(suitCase.mark()));
            return;
        }
        sendArmory(player, ArmoryPacket.Mode.CASE, suitCase.getBlockPos(), true);
    }

    public static void assignCase(ServerPlayer player, Mark mark, BlockPos pos) {
        boolean near = pos.getCenter().distanceTo(player.position()) <= BLOCK_USE_RANGE;
        if (near && player.level().getBlockEntity(pos) instanceof SuitCaseBlockEntity suitCase
                && (!suitCase.isAssigned() || suitCase.isOwnedBy(player)) && Hangar.of(player).hasSuit(mark.number())) {
            suitCase.assign(player, mark);
            openCase(player.level(), pos);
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
        fabricator.showConstruction(mark.number());
        player.level().playSound(null, pos, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        player.level().playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.8F, 1.4F);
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
