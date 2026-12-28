package com.legacyheroes.gametest;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.block.ArcReactorBlock;
import com.legacyheroes.block.ArcReactorBlockEntity;
import com.legacyheroes.block.SuitFabricatorBlockEntity;
import com.legacyheroes.block.SuitGantryBlock;
import com.legacyheroes.entity.IronLegionEntity;
import com.legacyheroes.entity.MjolnirEntity;
import com.legacyheroes.hero.Ability;
import com.legacyheroes.hero.AbilityCooldowns;
import com.legacyheroes.hero.AbilityKey;
import com.legacyheroes.hero.Attack;
import com.legacyheroes.hero.BifrostTravel;
import com.legacyheroes.hero.Combat;
import com.legacyheroes.hero.ForgeScene;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.HeroFlight;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.Mentors;
import com.legacyheroes.hero.Palladium;
import com.legacyheroes.hero.Profile;
import com.legacyheroes.hero.Reactor;
import com.legacyheroes.hero.SkySlam;
import com.legacyheroes.hero.SpaceTravel;
import com.legacyheroes.hero.ThorHero;
import com.legacyheroes.hero.Worthiness;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.registry.ModBlocks;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.suit.Hangar;
import com.legacyheroes.suit.SuitAssembly;
import com.legacyheroes.suit.SuitCommands;
import com.legacyheroes.suit.SuitPieces;
import com.mojang.authlib.GameProfile;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.RegistryObject;

/** Test nel gioco: gradlew runGameTestServer. Esclusi dal jar finale. */
@GameTestHolder(LegacyHeroes.MOD_ID)
@PrefixGameTestTemplate(false)
public class HeroGameTests {
    private static final String EMPTY = "test_empty";
    private static final int EXPECTED_RECIPES = 51;
    private static final int EXPECTED_MARKS = 51;
    private static final BlockPos CENTER = new BlockPos(4, 2, 4);

    // ------------------------------------------------------------ Strumenti

    private static ServerPlayer player(GameTestHelper helper) {
        // Il giocatore di prova vanilla non ha una connessione valida con i canali di Forge
        ServerPlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "test"));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 position = helper.absoluteVec(new Vec3(4.5, 2.0, 1.5));
        player.moveTo(position.x, position.y, position.z, 0.0F, 0.0F);
        return player;
    }

    /** Chi ha un reattore nel petto: senza, il richiamo con B non esiste. */
    private static ServerPlayer tony(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Profile.of(player).setReactor(Reactor.PALLADIUM);
        return player;
    }

    private static ServerPlayer ironMan(GameTestHelper helper, int number) {
        ServerPlayer player = player(helper);
        SuitPieces.createNew(Marks.get(number)).forEach(player::setItemSlot);
        return player;
    }

    private static ServerPlayer thor(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Profile.of(player).setValor(100);
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.THOR_HELMET.get()));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.THOR_CHESTPLATE.get()));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.THOR_LEGGINGS.get()));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.THOR_BOOTS.get()));
        return player;
    }

    private static ItemStack chestplate(LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.CHEST);
    }

    private static Husk target(GameTestHelper helper, ServerPlayer player) {
        helper.setBlock(new BlockPos(4, 1, 7), Blocks.STONE);
        Husk husk = helper.spawn(EntityType.HUSK, new BlockPos(4, 2, 7));
        husk.setNoAi(true);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, husk.getBoundingBox().getCenter());
        return husk;
    }

    private static void finish(GameTestHelper helper, ServerPlayer player) {
        player.discard();
        helper.succeed();
    }

    private static int countPieces(ServerPlayer player) {
        int worn = (int) Hero.SUIT_SLOTS.stream().filter(slot -> !player.getItemBySlot(slot).isEmpty()).count();
        return worn + (int) player.getInventory().items.stream().filter(stack -> !stack.isEmpty()).count();
    }

    // ------------------------------------------------------------ Reattore e dati

    @GameTest(template = EMPTY)
    public static void reactorTurnsPalladiumIntoEnergy(GameTestHelper helper) {
        helper.setBlock(CENTER, ModBlocks.ARC_REACTOR.get());
        ArcReactorBlockEntity reactor = (ArcReactorBlockEntity) helper.getBlockEntity(CENTER);
        helper.assertFalse(reactor.getFuel().insertItem(0, new ItemStack(ModItems.TITANIUM_INGOT.get()), false).isEmpty(),
                "Il reattore non deve accettare titanio");
        reactor.getFuel().insertItem(0, new ItemStack(ModItems.PALLADIUM_INGOT.get(), 2), false);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(reactor.getEnergy() >= 15 * ArcReactorBlockEntity.GENERATION_PER_TICK, "Energia non prodotta");
            helper.assertBlockProperty(CENTER, ArcReactorBlock.LIT, true);
            ItemStack suit = new ItemStack(ModItems.markPiece(Marks.get(3), net.minecraft.world.item.ArmorItem.Type.CHESTPLATE));
            int before = reactor.getEnergy();
            int moved = reactor.chargeStack(suit);
            helper.assertTrue(moved > 0 && SuitData.getEnergy(suit) == moved && reactor.getEnergy() == before - moved,
                    "Ricarica del costume errata");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public static void reactorPowersFabricator(GameTestHelper helper) {
        helper.setBlock(CENTER, ModBlocks.ARC_REACTOR.get());
        helper.setBlock(CENTER.east(), ModBlocks.SUIT_FABRICATOR.get());
        ((ArcReactorBlockEntity) helper.getBlockEntity(CENTER)).getFuel()
                .insertItem(0, new ItemStack(ModItems.PALLADIUM_INGOT.get()), false);
        helper.runAfterDelay(20, () -> {
            int energy = ((SuitFabricatorBlockEntity) helper.getBlockEntity(CENTER.east())).getEnergy();
            helper.assertTrue(energy > 0, "Il reattore non alimenta il fabbricatore");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public static void dataFilesAreLoaded(GameTestHelper helper) {
        long recipes = helper.getLevel().getRecipeManager().getRecipeIds()
                .filter(id -> id.getNamespace().equals(LegacyHeroes.MOD_ID)).count();
        helper.assertTrue(recipes == EXPECTED_RECIPES, "Ricette caricate: " + recipes + " su " + EXPECTED_RECIPES);
        for (RegistryObject<Block> block : ModBlocks.BLOCKS.getEntries()) {
            LootTable table = helper.getLevel().getServer().getLootData().getLootTable(block.get().getLootTable());
            helper.assertTrue(table != LootTable.EMPTY, "Bottino mancante: " + block.getId());
        }
        var features = helper.getLevel().registryAccess().registryOrThrow(Registries.PLACED_FEATURE);
        for (String ore : new String[]{"palladium_ore", "titanium_ore", "uru_ore"}) {
            helper.assertTrue(features.containsKey(ResourceKey.create(Registries.PLACED_FEATURE, LegacyHeroes.id(ore))),
                    "Generazione mancante: " + ore);
        }
        for (Mark mark : Marks.all()) {
            for (Mark.Cost cost : Marks.tier(mark).costs()) {
                Item item = SuitCommands.itemOf(cost);
                helper.assertTrue(item != null && item != Items.AIR, "Materiale inesistente: " + cost.item());
            }
        }
        helper.succeed();
    }

    // ------------------------------------------------------------ Tutte le Mark

    @GameTest(template = EMPTY)
    public static void everyMarkIsRecognised(GameTestHelper helper) {
        helper.assertTrue(Marks.all().size() == EXPECTED_MARKS, "Armature caricate: " + Marks.all().size());
        for (Mark mark : Marks.all()) {
            ServerPlayer player = ironMan(helper, mark.number());
            String name = "Mark " + mark.number();
            helper.assertTrue(SuitPieces.completeMark(player) == mark, name + " non riconosciuta");
            helper.assertTrue(Heroes.IRON_MAN.abilities(player).size() == mark.abilities().size(), name + ": abilità mancanti");
            helper.assertTrue(Heroes.IRON_MAN.canFly(player) != mark.has(Mark.Trait.NO_FLIGHT), name + ": volo errato");
            int capacity = chestplate(player).getCapability(ForgeCapabilities.ENERGY)
                    .map(battery -> battery.getMaxEnergyStored()).orElse(0);
            helper.assertTrue(capacity == mark.capacity(), name + ": batteria errata");
            helper.assertTrue(mark.requires() == 0 || Marks.get(mark.requires()) != null, name + ": prerequisito inesistente");
            Heroes.IRON_MAN.serverTick(player);
            player.discard();
        }
        helper.succeed();
    }

    /** In un gruppo a parte: alcune armi hanno una gittata maggiore dell'area di prova. */
    @GameTest(template = EMPTY, batch = "poteri")
    public static void everyAbilityWorks(GameTestHelper helper) {
        Set<String> tested = new HashSet<>();
        for (Mark mark : Marks.all()) {
            for (boolean heavy : new boolean[]{false, true}) {
                if (!tested.add(heavy ? mark.heavy() : mark.light())) {
                    continue;
                }
                ServerPlayer player = ironMan(helper, mark.number());
                Husk husk = target(helper, player);
                Attack attack = Heroes.IRON_MAN.attack(player, heavy);
                int before = SuitData.getEnergy(chestplate(player));
                helper.assertTrue(attack != null && Combat.fire(player, Heroes.IRON_MAN, attack, 0.5F),
                        "Mark " + mark.number() + ": attacco " + (heavy ? mark.heavy() : mark.light()) + " non funziona");
                helper.assertTrue(SuitData.getEnergy(chestplate(player)) == before - attack.ability().energyCost(), "Consumo errato: " + attack.ability().id());
                husk.discard();
                player.discard();
            }
            for (Map.Entry<AbilityKey, String> entry : mark.abilities().entrySet()) {
                if (entry.getValue().equals("suit") || entry.getValue().equals("eject") || !tested.add(entry.getValue())) {
                    continue;
                }
                ServerPlayer player = ironMan(helper, mark.number());
                Hangar.of(player).store(Marks.get(17), SuitPieces.createNew(Marks.get(17)), 0L);
                Husk husk = target(helper, player);
                int before = SuitData.getEnergy(chestplate(player));
                Ability ability = Heroes.IRON_MAN.abilities(player).get(entry.getKey());
                helper.assertTrue(Heroes.IRON_MAN.useAbility(player, entry.getKey()),
                        "Mark " + mark.number() + ": " + entry.getValue() + " non funziona");
                helper.assertTrue(SuitData.getEnergy(chestplate(player)) == before - ability.energyCost(),
                        entry.getValue() + ": consumo errato");
                husk.discard();
                player.discard();
            }
        }
        helper.killAllEntities();
        helper.assertTrue(tested.size() >= 27, "Poteri provati: " + tested.size());
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void repulsorDamagesAndUsesEnergy(GameTestHelper helper) {
        ServerPlayer player = ironMan(helper, 3);
        Husk husk = target(helper, player);
        float health = husk.getHealth();
        int energy = SuitData.getEnergy(chestplate(player));
        Attack repulsor = Heroes.IRON_MAN.attack(player, false);
        helper.assertTrue(repulsor.ability().id().equals("repulsor") && Combat.fire(player, Heroes.IRON_MAN, repulsor, 0.0F), "Repulsore non partito");
        float weak = health - husk.getHealth();
        helper.assertTrue(weak > 0.0F, "Bersaglio non colpito");
        helper.assertTrue(SuitData.getEnergy(chestplate(player)) == energy - repulsor.ability().energyCost(), "Consumo errato");
        helper.assertFalse(Combat.fire(player, Heroes.IRON_MAN, repulsor, 0.0F), "La ricarica non viene rispettata");
        AbilityCooldowns.forget(player.getUUID());
        husk.setHealth(health);
        Combat.fire(player, Heroes.IRON_MAN, repulsor, 1.0F);
        float strong = health - husk.getHealth();
        helper.assertTrue(strong > weak * 1.3F && strong < weak * 1.7F, "Colpo carico: " + strong + " contro " + weak);
        helper.assertTrue(repulsor.charge(100_000.0F) == 1.0F, "La carica deve avere un massimo");
        SuitData.setEnergy(chestplate(player), 100);
        helper.assertFalse(Heroes.IRON_MAN.useAbility(player, AbilityKey.C), "Unibeam partito senza energia");
        finish(helper, player);
    }

    @GameTest(template = EMPTY)
    public static void suitGrantsAndRemovesFlight(GameTestHelper helper) {
        ServerPlayer player = ironMan(helper, 3);
        Hero hero = Heroes.wornBy(player);
        HeroFlight.serverTick(player, hero);
        helper.assertTrue(player.getAbilities().mayfly, "Il volo doveva attivarsi");
        player.getAbilities().flying = true;
        HeroFlight.serverTick(player, hero);
        helper.assertTrue(HeroFlight.isFlying(player), "Stato di volo non salvato");
        SuitData.setEnergy(chestplate(player), 0);
        HeroFlight.serverTick(player, hero);
        helper.assertFalse(player.getAbilities().mayfly || player.getAbilities().flying, "Senza energia non si vola");
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(
                ModItems.markPiece(Marks.get(4), net.minecraft.world.item.ArmorItem.Type.BOOTS)));
        helper.assertTrue(SuitPieces.completeMark(player) == null && !Heroes.IRON_MAN.canFly(player), "Gli stivali di un'altra Mark non fanno volare");
        finish(helper, player);
    }

    @GameTest(template = EMPTY)
    public static void suitsReduceDamage(GameTestHelper helper) {
        ServerPlayer player = ironMan(helper, 3);
        float reduced = Heroes.IRON_MAN.modifyDamage(player, player.damageSources().generic(), 10.0F);
        helper.assertTrue(reduced == 6.0F, "Danno assorbito errato: " + reduced);
        helper.assertTrue(Heroes.IRON_MAN.modifyDamage(player, player.damageSources().fall(), 10.0F) == 0.0F,
                "La caduta va annullata finché c'è energia");
        SuitData.setShielded(chestplate(player), true);
        float shielded = Heroes.IRON_MAN.modifyDamage(player, player.damageSources().generic(), 10.0F);
        helper.assertTrue(Math.abs(shielded - 1.0F) < 0.001F, "Lo scudo deve fermare il 90%: " + shielded);
        SuitData.setEnergy(chestplate(player), 0);
        helper.assertTrue(Heroes.IRON_MAN.modifyDamage(player, player.damageSources().fall(), 10.0F) == 10.0F,
                "Senza energia la caduta fa male");
        helper.assertTrue(Heroes.THOR.modifyDamage(player, player.damageSources().lightningBolt(), 10.0F) == 0.0F,
                "Thor deve essere immune ai fulmini");
        finish(helper, player);
    }

    @GameTest(template = EMPTY)
    public static void markTwoFreezesAtAltitude(GameTestHelper helper) {
        ServerPlayer player = ironMan(helper, 2);
        player.setPos(player.getX(), 230.0, player.getZ());
        Heroes.IRON_MAN.serverTick(player);
        helper.assertTrue(SuitData.isFrozen(chestplate(player)) && !Heroes.IRON_MAN.canFly(player), "La Mark II doveva ghiacciarsi");
        player.setPos(player.getX(), 100.0, player.getZ());
        Heroes.IRON_MAN.serverTick(player);
        helper.assertTrue(Heroes.IRON_MAN.canFly(player), "La Mark II doveva ripartire");
        finish(helper, player);
    }

    @GameTest(template = EMPTY)
    public static void hulkbusterIsBigger(GameTestHelper helper) {
        ServerPlayer player = ironMan(helper, 44);
        player.refreshDimensions();
        helper.assertTrue(player.getBbHeight() > 3.0F && player.getEyeHeight() > 2.6F,
                "Dimensioni: " + player.getBbHeight() + " occhi " + player.getEyeHeight());
        finish(helper, player);
    }

    // ------------------------------------------------------------ Costruire e indossare

    @GameTest(template = EMPTY)
    public static void fabricatorChecksEverything(GameTestHelper helper) {
        helper.setBlock(CENTER, ModBlocks.SUIT_FABRICATOR.get());
        BlockPos pos = helper.absolutePos(CENTER);
        SuitFabricatorBlockEntity fabricator = (SuitFabricatorBlockEntity) helper.getBlockEntity(CENTER);
        ServerPlayer player = player(helper);
        Hangar.Bay bay = Hangar.of(player);
        Mark mark = Marks.get(3);
        for (Mark.Cost cost : Marks.tier(mark).costs()) {
            player.getInventory().add(new ItemStack(SuitCommands.itemOf(cost), cost.count()));
        }
        fabricator.getCapability(ForgeCapabilities.ENERGY).ifPresent(energy -> {
            for (int i = 0; i < 10; i++) {
                energy.receiveEnergy(50_000, false);
            }
        });
        helper.assertFalse(SuitCommands.build(player, mark, pos), "Deve pretendere la Mark II");
        bay.markBuilt(2);
        int energy = fabricator.getEnergy();
        helper.assertTrue(SuitCommands.build(player, mark, pos), "Costruzione non riuscita");
        helper.assertTrue(bay.hasSuit(3) && player.getInventory().isEmpty(), "Materiali non consumati o armatura assente");
        helper.assertTrue(fabricator.getEnergy() == energy - Marks.tier(mark).energy(), "Energia non consumata");
        helper.assertFalse(SuitCommands.build(player, mark, pos), "Non deve costruire un doppione");
        helper.assertFalse(SuitCommands.build(player, Marks.get(4), pos), "Senza materiali non deve costruire");
        finish(helper, player);
    }

    @GameTest(template = EMPTY, timeoutTicks = 420)
    public static void gantryAssemblesPieceByPiece(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Mark mark = Marks.get(3);
        Hangar.of(player).store(mark, SuitPieces.createNew(mark), helper.getLevel().getGameTime());
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        helper.assertFalse(SuitCommands.wear(player, mark), "Senza piattaforma la Mark III non si indossa");
        helper.setBlock(new BlockPos(4, 1, 1), ModBlocks.SUIT_GANTRY.get());
        helper.assertTrue(SuitCommands.wear(player, mark), "La piattaforma non funziona");
        helper.onEachTick(() -> SuitAssembly.tick(player));
        helper.runAfterDelay(70, () -> {
            helper.assertTrue(SuitPieces.completeMark(player) == null && SuitPieces.wornMark(player) == mark,
                    "Il montaggio deve procedere un pezzo alla volta");
            helper.assertFalse(SuitCommands.onSuitKey(player), "A montaggio in corso il tasto non deve fare nulla");
        });
        helper.runAfterDelay(180, () -> {
            helper.assertTrue(SuitPieces.completeMark(player) == mark, "Montaggio incompleto");
            helper.assertTrue(player.getInventory().contains(new ItemStack(Items.DIAMOND_HELMET)), "Elmo precedente perso");
            helper.assertFalse(Hangar.of(player).hasSuit(3), "Armatura duplicata");
            helper.assertTrue(SuitCommands.dismiss(player) && SuitAssembly.isRunning(player), "I bracci devono smontare i pezzi");
            helper.assertTrue(SuitPieces.wornMark(player) == mark, "I pezzi vanno tolti uno alla volta");
            SuitAssembly.finishNow(player);
            helper.assertTrue(SuitPieces.wornMark(player) == null && Hangar.of(player).hasCompleteSuit(3), "Non torna nella sala");
            finish(helper, player);
        });
    }

    /** La piattaforma occupa nove blocchi, si rompe tutta insieme e restituisce un solo oggetto. */
    @GameTest(template = EMPTY)
    public static void gantryIsThreeByThree(GameTestHelper helper) {
        BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
        var level = helper.getLevel();
        var state = ModBlocks.SUIT_GANTRY.get().defaultBlockState();
        level.setBlockAndUpdate(center, state);
        state.getBlock().setPlacedBy(level, center, state, null, ItemStack.EMPTY);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1))) {
            var part = level.getBlockState(pos);
            helper.assertTrue(part.is(state.getBlock()) && SuitGantryBlock.centerOf(pos, part).equals(center), "Casella errata: " + pos);
        }
        level.destroyBlock(center.offset(1, 0, -1), true);
        helper.assertTrue(BlockPos.betweenClosedStream(center.offset(-1, 0, -1), center.offset(1, 0, 1))
                .noneMatch(pos -> level.getBlockState(pos).is(state.getBlock())), "Sono rimaste delle caselle");
        int dropped = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(center).inflate(4.0))
                .stream().mapToInt(item -> item.getItem().getCount()).sum();
        helper.assertTrue(dropped == 1, "Piattaforme restituite: " + dropped);
        helper.killAllEntities();
        helper.succeed();
    }

    /** B richiama sempre l'ultimo costume indossato, che sia nella sala, in un contenitore o nello zaino. */
    @GameTest(template = EMPTY)
    public static void suitKeyRemembersTheLastSuit(GameTestHelper helper) {
        ServerPlayer player = tony(helper);
        Hangar.Bay bay = Hangar.of(player);
        bay.installImplants();
        bay.store(Marks.get(3), SuitPieces.createNew(Marks.get(3)), 0L);
        bay.store(Marks.get(42), SuitPieces.createNew(Marks.get(42)), 0L);
        helper.assertFalse(SuitCommands.wear(player, Marks.get(3)), "La Mark III si indossa solo con i bracci, anche con gli impianti");
        player.getInventory().add(new ItemStack(ModItems.capsule(Marks.get(85))));
        helper.assertTrue(SuitCommands.wear(player, Marks.get(42)), "La Mark XLII deve arrivare");
        SuitAssembly.finishNow(player);
        helper.assertTrue(SuitCommands.onSuitKey(player), "Non si toglie");
        SuitAssembly.finishNow(player);
        helper.assertTrue(SuitCommands.onSuitKey(player), "Non si richiama");
        SuitAssembly.finishNow(player);
        helper.assertTrue(SuitPieces.completeMark(player) == Marks.get(42), "Doveva tornare la Mark XLII, non il contenitore");
        SuitCommands.dismiss(player);
        SuitAssembly.finishNow(player);

        for (EquipmentSlot slot : Hero.SUIT_SLOTS) {
            player.getInventory().add(thor(helper).getItemBySlot(slot).copy());
        }
        bay.rememberHero(Heroes.THOR);
        helper.assertTrue(SuitCommands.onCostumeKey(player) && Heroes.wornBy(player) == Heroes.THOR, "Il costume di Thor non torna");
        finish(helper, player);
    }

    @GameTest(template = EMPTY, timeoutTicks = 260)
    public static void implantsCallFlyingPieces(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Mark mark = Marks.get(42);
        Hangar.Bay bay = Hangar.of(player);
        bay.store(mark, SuitPieces.createNew(mark), helper.getLevel().getGameTime());
        Profile.of(player).setReactor(Reactor.CAVE);
        helper.assertFalse(SuitCommands.onSuitKey(player), "Senza impianti il richiamo non deve funzionare");
        bay.installImplants();
        Profile.of(player).setReactor(Reactor.NONE);
        helper.assertFalse(SuitCommands.onSuitKey(player), "Senza reattore nel petto non si è Iron Man");
        Profile.of(player).setReactor(Reactor.PALLADIUM);
        helper.assertTrue(SuitCommands.onSuitKey(player), "Il richiamo non è partito");
        helper.onEachTick(() -> SuitAssembly.tick(player));
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(SuitPieces.completeMark(player) == mark, "I pezzi non sono arrivati");
            SuitData.setEnergy(chestplate(player), 500_000);
            helper.assertTrue(SuitCommands.onSuitKey(player), "L'armatura non si ripone");
            long now = helper.getLevel().getGameTime();
            helper.assertTrue(bay.energyOf(42, now) == 500_000, "Energia persa: " + bay.energyOf(42, now));
            helper.assertTrue(bay.energyOf(42, now + 100) == 510_000, "L'hangar deve ricaricare");
            helper.assertTrue(countPieces(player) == 0, "Pezzi duplicati");
            finish(helper, player);
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void portableSuitsDeployAndRetract(GameTestHelper helper) {
        ServerPlayer suitcase = tony(helper);
        ServerPlayer nano = tony(helper);
        Map<ServerPlayer, Mark> cases = Map.of(suitcase, Marks.get(5), nano, Marks.get(85));
        cases.forEach((player, mark) -> {
            ItemStack capsule = new ItemStack(ModItems.capsule(mark));
            SuitData.setEnergy(capsule, 123_456);
            player.getInventory().add(capsule);
            helper.assertTrue(SuitCommands.onSuitKey(player), mark.modelId() + " non si apre");
        });
        helper.onEachTick(() -> cases.keySet().forEach(SuitAssembly::tick));
        helper.runAfterDelay(75, () -> {
            cases.forEach((player, mark) -> {
                helper.assertTrue(SuitPieces.completeMark(player) == mark, mark.modelId() + " non indossata");
                helper.assertTrue(SuitData.getEnergy(chestplate(player)) == 123_456, "Energia non trasferita");
                helper.assertTrue(SuitCommands.onSuitKey(player), mark.modelId() + " non si richiude");
                SuitAssembly.finishNow(player);
                ItemStack capsule = player.getInventory().items.get(0);
                helper.assertTrue(capsule.is(ModItems.capsule(mark)) && SuitData.getEnergy(capsule) == 123_456,
                        "Contenitore non restituito");
                helper.assertTrue(countPieces(player) == 1, "Pezzi duplicati");
                player.discard();
            });
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public static void suitSurvivesDeathAndSaving(GameTestHelper helper) {
        ServerPlayer player = ironMan(helper, 46);
        SuitCommands.stowOnDeath(player);
        helper.assertTrue(Hangar.of(player).hasCompleteSuit(46) && countPieces(player) == 0, "Armatura persa alla morte");

        Hangar hangar = new Hangar();
        UUID id = UUID.randomUUID();
        hangar.bay(id).store(Marks.get(7), SuitPieces.createNew(Marks.get(7)), 50L);
        hangar.bay(id).installImplants();
        Hangar.Bay restored = Hangar.load(hangar.save(new CompoundTag())).bay(id);
        helper.assertTrue(restored.hasImplants() && restored.hasCompleteSuit(7) && restored.hasBuilt(7)
                && restored.energyOf(7, 50L) == Marks.get(7).capacity(), "L'hangar non si salva correttamente");
        finish(helper, player);
    }

    @GameTest(template = EMPTY, timeoutTicks = 200, batch = "legione")
    public static void ironLegionFightsForItsOwner(GameTestHelper helper) {
        ServerPlayer player = ironMan(helper, 43);
        helper.getLevel().addFreshEntity(player);
        Husk husk = target(helper, player);
        IronLegionEntity.deploy(player, Marks.get(17), 0, 1, 400);
        // Parte lontano, fuori dalla zona che il server di prova tiene attiva
        helper.getLevel().getEntitiesOfClass(IronLegionEntity.class, player.getBoundingBox().inflate(40.0))
                .forEach(drone -> drone.setPos(player.position().add(0.0, 3.0, 0.0)));
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(husk.getHealth() < husk.getMaxHealth() || !husk.isAlive(), "Il drone non ha attaccato");
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "Il drone ha colpito il proprietario");
            helper.getLevel().getEntitiesOfClass(IronLegionEntity.class, player.getBoundingBox().inflate(40.0))
                    .forEach(IronLegionEntity::discard);
            finish(helper, player);
        });
    }

    // ------------------------------------------------------------ Thor

    @GameTest(template = EMPTY)
    public static void thorPowersHitEnemiesOnly(GameTestHelper helper) {
        ServerPlayer player = thor(helper);
        Husk husk = target(helper, player);
        float health = husk.getHealth();
        helper.assertTrue(Combat.fire(player, Heroes.THOR, Heroes.THOR.attack(player, true), 0.0F), "Fulmine non partito");
        float afterStrike = husk.getHealth();
        helper.assertTrue(afterStrike < health, "Il fulmine non ha colpito");
        husk.invulnerableTime = 0;
        helper.assertTrue(player.getHealth() == player.getMaxHealth(), "Thor si è fatto male da solo");
        helper.assertFalse(Heroes.THOR.useAbility(player, AbilityKey.V), "Bifrost aperto senza Stormbreaker");
        player.getInventory().add(new ItemStack(ModItems.STORMBREAKER.get()));
        player.lookAt(EntityAnchorArgument.Anchor.EYES, helper.absoluteVec(new Vec3(4.5, 1.9, 7.5)));
        husk.discard();
        helper.assertFalse(Heroes.THOR.useAbility(player, AbilityKey.V) || BifrostTravel.isTravelling(player),
                "In piedi si apre solo la schermata, senza ricarica");
        player.setShiftKeyDown(true);
        helper.assertTrue(Heroes.THOR.useAbility(player, AbilityKey.V) && BifrostTravel.isTravelling(player), "Bifrost non aperto");
        helper.assertFalse(Heroes.THOR.useAbility(player, AbilityKey.V), "Il Bifrost deve ricaricarsi");
        BifrostTravel.forget(player);
        finish(helper, player);
    }

    /** Sale, raccoglie i fulmini e li scarica: chi è davanti viene colpito, chi è lontano alle spalle no. */
    @GameTest(template = EMPTY, timeoutTicks = 200, batch = "schianto")
    public static void skySlamSweepsWhatIsAhead(GameTestHelper helper) {
        ServerPlayer player = thor(helper);
        Vec3 middle = helper.absoluteVec(new Vec3(4.5, 2.0, 7.5));
        player.moveTo(middle.x, middle.y, middle.z, 180.0F, 0.0F);
        Husk ahead = helper.spawn(EntityType.HUSK, new BlockPos(4, 2, 1));
        ahead.setNoAi(true);
        ahead.setNoGravity(true);
        float health = ahead.getHealth();
        helper.assertTrue(Heroes.THOR.useAbility(player, AbilityKey.Z) && SkySlam.isActive(player), "Lo schianto non parte");
        player.setOnGround(true);
        helper.onEachTick(() -> Heroes.THOR.serverTick(player));
        helper.runAfterDelay(30, () -> helper.assertTrue(ahead.getHealth() == health, "Prima si carica, poi colpisce"));
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(ahead.getHealth() < health || !ahead.isAlive(), "L'onda non ha raggiunto chi era davanti");
            helper.assertFalse(SkySlam.isActive(player) || player.isNoGravity(), "Finito lo schianto si torna normali");
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "Thor si è fatto male da solo");
            ahead.discard();
            finish(helper, player);
        });
    }

    /** Il palladio avvelena poco a poco, il nuovo elemento guarisce; tutto si salva con il mondo. */
    @GameTest(template = EMPTY, batch = "palladio")
    public static void palladiumPoisonsAndNewElementCures(GameTestHelper helper) {
        ServerPlayer player = tony(helper);
        Profile profile = Profile.of(player);
        helper.assertTrue(Reactor.CAVE.toxicityPerMinute > Reactor.PALLADIUM.toxicityPerMinute && Reactor.NEW_ELEMENT.toxicityPerMinute < 0.0F, "Ordine dei reattori errato");
        for (int i = 0; i < 40; i++) {
            player.tickCount = 40 * (i + 1);
            Palladium.tick(player);
        }
        helper.assertTrue(profile.toxicity() > 0.0F, "Il palladio deve avvelenare");
        profile.setToxicity(80.0F);
        profile.setReactor(Reactor.NEW_ELEMENT);
        for (int i = 0; i < 60; i++) {
            player.tickCount = 40 * (i + 1);
            Palladium.tick(player);
        }
        helper.assertTrue(profile.toxicity() == 0.0F, "Il nuovo elemento deve guarire: " + profile.toxicity());
        finish(helper, player);
    }

    @GameTest(template = EMPTY)
    public static void gammaMentorOnlyRewardsOnce(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SLIME_BALL, 32));
        for (int visit = 0; visit < 3; visit++) {
            Mentors.visit(player, Mentors.Path.GAMMA);
        }
        helper.assertTrue(player.getInventory().countItem(ModItems.GAMMA_SERUM.get()) == 1, "Ricompensa duplicata o mancante");
        helper.assertTrue(player.getInventory().countItem(Items.SLIME_BALL) == 16, "Costo errato");
        finish(helper, player);
    }

    /** Lo spazio: chi può andarci, chi ci respira, quanto pesa ogni mondo, e che i mondi si costruiscano davvero. */
    @GameTest(template = EMPTY, batch = "spazio", timeoutTicks = 400)
    public static void spaceIsBuiltAndGuarded(GameTestHelper helper) {
        ServerPlayer thor = thor(helper);
        ServerPlayer guest = player(helper);
        helper.assertTrue(SpaceTravel.canLeaveAtmosphere(thor, Heroes.THOR) && !SpaceTravel.canLeaveAtmosphere(guest, null), "Uscita dall'atmosfera errata");
        ServerPlayer tony = ironMan(helper, 46);
        helper.assertTrue(SpaceTravel.canLeaveAtmosphere(tony, Heroes.IRON_MAN) && SpaceTravel.canBreathe(tony, Heroes.IRON_MAN), "Iron Man deve poter partire");
        tony.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        helper.assertFalse(SpaceTravel.canBreathe(tony, Heroes.IRON_MAN) || SpaceTravel.canBreathe(guest, null), "Senza casco non si respira");
        var server = helper.getLevel().getServer();
        for (var key : SpaceTravel.WORLDS) {
            var world = server.getLevel(key);
            helper.assertTrue(world != null, "Mondo assente: " + key.location());
            SpaceTravel.prepare(world);
            int y = key == SpaceTravel.ORBIT ? 0 : 8;
            helper.assertTrue(BifrostTravel.surfaceNear(world, 0.5, y + 0.5) != null, "Nessun approdo in " + key.location());
        }
        helper.assertTrue(SpaceTravel.gravity(server.getLevel(SpaceTravel.VETRIA)) < 1.0 && SpaceTravel.gravity(server.getLevel(SpaceTravel.FERRALTO)) > 1.0
                && SpaceTravel.gravity(helper.getLevel()) == 1.0, "Gravità errate");
        var body = SpaceTravel.BODIES.get(SpaceTravel.VETRIA);
        helper.assertFalse(server.getLevel(SpaceTravel.ORBIT).getBlockState(body.center()).isAir(), "Il pianeta non si vede dall'orbita");
        guest.discard();
        tony.discard();
        finish(helper, thor);
    }

    /** La forgia: solo Thor, solo con l'uru, e alla fine Stormbreaker con le paratie richiuse. */
    @GameTest(template = EMPTY, batch = "forgia", timeoutTicks = 400)
    public static void starForgeMakesStormbreaker(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(SpaceTravel.FORGE);
        SpaceTravel.prepare(level);
        ServerPlayer guest = player(helper);
        helper.assertFalse(ForgeScene.ask(guest, ForgeScene.HALL), "Il fabbro lavora solo per Thor");
        ServerPlayer thor = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "thor"));
        thor.setGameMode(GameType.SURVIVAL);
        Profile.of(thor).setValor(100);
        for (var type : net.minecraft.world.item.ArmorItem.Type.values()) {
            Item piece = switch (type) {
                case HELMET -> ModItems.THOR_HELMET.get();
                case CHESTPLATE -> ModItems.THOR_CHESTPLATE.get();
                case LEGGINGS -> ModItems.THOR_LEGGINGS.get();
                default -> ModItems.THOR_BOOTS.get();
            };
            thor.setItemSlot(type.getSlot(), new ItemStack(piece));
        }
        thor.setPos(0.5, 65.0, -5.5);
        helper.assertFalse(ForgeScene.ask(thor, ForgeScene.HALL), "Senza uru non si forgia");
        thor.getInventory().add(new ItemStack(ModItems.URU_INGOT.get(), 10));
        helper.assertFalse(ForgeScene.ask(thor, ForgeScene.HALL.above()), "La sala non può essere spostata");
        helper.assertTrue(ForgeScene.ask(thor, ForgeScene.HALL), "Avvio della forgia fallito");
        for (int tick = 0; tick < 212; tick++) {
            ForgeScene.tick(thor);
        }
        thor.setPos(20.5, 65.0, 0.5);
        ForgeScene.tick(thor);
        helper.assertTrue(!ForgeScene.isRunning(thor) && thor.getInventory().countItem(ModItems.URU_INGOT.get()) == 10
                && thor.getInventory().countItem(ModItems.STORMBREAKER.get()) == 0, "Interruzione: rimborso o duplicazione errati");
        thor.setPos(0.5, 65.0, -5.5);
        helper.assertTrue(ForgeScene.ask(thor, ForgeScene.HALL) && thor.getInventory().countItem(ModItems.URU_INGOT.get()) == 1, "Costo errato");
        for (int i = 0; i < 120; i++) {
            ForgeScene.tick(thor);
        }
        helper.assertTrue(level.getBlockState(ForgeScene.HALL.offset(0, 3, -10)).isAir(), "Le paratie devono aprirsi");
        for (int i = 0; i < ForgeScene.LENGTH; i++) {
            ForgeScene.tick(thor);
        }
        helper.assertTrue(thor.getInventory().countItem(ModItems.STORMBREAKER.get()) == 1 && !ForgeScene.isRunning(thor), "Stormbreaker non forgiata");
        helper.assertFalse(level.getBlockState(ForgeScene.HALL.offset(0, 3, -10)).isAir(), "Le paratie devono richiudersi");
        helper.assertTrue(thor.getHealth() > 0.0F, "La luce non deve ucciderlo");
        thor.discard();
        finish(helper, guest);
    }

    @GameTest(template = EMPTY, batch = "degno")
    public static void onlyTheWorthyLiftMjolnir(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Vec3 spot = helper.absoluteVec(new Vec3(4.5, 2.0, 4.5));
        helper.assertTrue(MjolnirEntity.plant(helper.getLevel(), spot, new ItemStack(ModItems.MJOLNIR.get()), false), "Martello non piantato");
        MjolnirEntity hammer = helper.getLevel().getEntitiesOfClass(MjolnirEntity.class, new net.minecraft.world.phys.AABB(spot, spot).inflate(2.0)).get(0);
        hammer.setOnGround(true);
        hammer.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(!hammer.isRemoved() && player.getMainHandItem().isEmpty(), "Un indegno lo ha sollevato");
        Worthiness.award(player, 60);
        Worthiness.award(player, 60);
        helper.assertTrue(Profile.of(player).valor() == 100 && Worthiness.mayLift(player), "Valore non accumulato");
        hammer.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(hammer.isRemoved() && player.getMainHandItem().is(ModItems.MJOLNIR.get()), "Il degno non lo solleva");
        helper.assertTrue(Heroes.THOR.isWornBy(player), "La prima presa deve trasformare in Thor");
        Worthiness.award(player, -40);
        Worthiness.checkHands(player);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "Chi perde il valore deve lasciarlo cadere");
        helper.killAllEntities();
        finish(helper, player);
    }

    @GameTest(template = EMPTY, timeoutTicks = 200, batch = "bifrost")
    public static void bifrostReachesOtherWorlds(GameTestHelper helper) {
        ServerPlayer player = thor(helper);
        var server = helper.getLevel().getServer();
        for (var dimension : List.of(net.minecraft.world.level.Level.OVERWORLD, net.minecraft.world.level.Level.NETHER, net.minecraft.world.level.Level.END)) {
            var world = server.getLevel(dimension);
            Vec3 landing = BifrostTravel.surfaceNear(world, 0.5, 0.5);
            helper.assertTrue(landing != null, "Nessun terreno in " + dimension.location());
            BlockPos feet = BlockPos.containing(landing);
            helper.assertTrue(world.getBlockState(feet).getCollisionShape(world, feet).isEmpty()
                    && !world.getBlockState(feet.below()).isAir(), "Arrivo pericoloso in " + dimension.location());
        }
        var nether = net.minecraft.world.level.Level.NETHER.location();
        helper.assertFalse(BifrostTravel.request(player, nether, 0, 0, 0, true), "Serve la Stormbreaker");
        player.getInventory().add(new ItemStack(ModItems.STORMBREAKER.get()));
        helper.assertFalse(BifrostTravel.request(player, LegacyHeroes.id("nowhere"), 0, 0, 0, true), "Mondo inesistente accettato");
        helper.assertFalse(BifrostTravel.request(player, nether, 1.0E9, 0, 0, true), "Oltre il confine del mondo");
        helper.assertFalse(BifrostTravel.request(player, nether, Double.NaN, 0, 0, true), "Coordinate non valide accettate");
        helper.assertTrue(BifrostTravel.request(player, nether, 0.5, 0, 0.5, true) && BifrostTravel.isTravelling(player), "Viaggio non partito");
        BifrostTravel.forget(player);

        int places = BifrostTravel.places(player).size();
        BifrostTravel.editPlace(player, "Torre", false);
        helper.assertTrue(BifrostTravel.places(player).size() == places + 1, "Meta non salvata");
        BifrostTravel.editPlace(player, "Torre", true);
        helper.assertTrue(BifrostTravel.places(player).size() == places, "Meta non cancellata");
        finish(helper, player);
    }

    @GameTest(template = EMPTY, timeoutTicks = 200, batch = "odino")
    public static void overchargeBuildsUpAndEmpowersThor(GameTestHelper helper) {
        ServerPlayer player = thor(helper);
        player.getInventory().add(new ItemStack(ModItems.MJOLNIR.get()));
        helper.assertTrue(Heroes.THOR.useAbility(player, AbilityKey.N), "La carica non parte");
        helper.assertTrue(player.getMainHandItem().is(ModItems.MJOLNIR.get()), "Il martello deve arrivare in mano");
        helper.assertFalse(ThorHero.isOvercharged(player), "Il potere arriva solo alla fine della carica");
        helper.onEachTick(() -> Heroes.THOR.serverTick(player));
        helper.runAfterDelay(ThorHero.CHARGE_TICKS + 4, () -> {
            helper.assertTrue(ThorHero.isOvercharged(player), "Sovraccarico non raggiunto");
            Husk husk = target(helper, player);
            float health = husk.getHealth();
            AbilityCooldowns.forget(player.getUUID());
            helper.assertTrue(Combat.fire(player, Heroes.THOR, Heroes.THOR.attack(player, true), 0.0F), "Fulmine non partito");
            helper.assertTrue(health - husk.getHealth() > 17.0F || !husk.isAlive(), "Il sovraccarico non aumenta i danni");
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "Thor si è ferito");
            finish(helper, player);
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 120)
    public static void mjolnirHitsAndReturnsToHand(GameTestHelper helper) {
        ServerPlayer player = thor(helper);
        Husk husk = target(helper, player);
        float health = husk.getHealth();
        ItemStack hammer = new ItemStack(ModItems.MJOLNIR.get());
        hammer.getOrCreateTag().putString("Mark", "original");
        player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        helper.assertTrue(Heroes.THOR.useAbility(player, AbilityKey.X), "Lancio non riuscito");
        helper.assertTrue(player.getMainHandItem().isEmpty(), "Il martello deve lasciare la mano");
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(husk.getHealth() < health, "Il martello non ha colpito");
            ItemStack returned = player.getMainHandItem();
            helper.assertTrue(returned.is(ModItems.MJOLNIR.get()), "Il martello non è tornato in mano");
            helper.assertTrue("original".equals(returned.getOrCreateTag().getString("Mark")), "Dati del martello persi");
            finish(helper, player);
        });
    }

    @GameTest(template = EMPTY)
    public static void weaponsAreRecalledOnLogout(GameTestHelper helper) {
        ServerPlayer player = thor(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.STORMBREAKER.get()));
        player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        MjolnirEntity.recallAll(player);
        helper.assertTrue(player.getMainHandItem().is(ModItems.STORMBREAKER.get()), "Arma persa all'uscita");
        finish(helper, player);
    }
}
