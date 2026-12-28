package com.legacyheroes.gametest;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.block.SuitCaseBlockEntity;
import com.legacyheroes.block.SuitGantryBlock;
import com.legacyheroes.network.PortalViewPacket;
import com.legacyheroes.network.PortalEntitiesPacket;
import com.legacyheroes.entity.PortalEntity;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import com.legacyheroes.block.SuitGantryBlockEntity;
import com.legacyheroes.entity.PortalEntity;
import com.legacyheroes.entity.SuitEntity;
import com.legacyheroes.hero.AbilityCooldowns;
import com.legacyheroes.hero.AbilityKey;
import com.legacyheroes.hero.BifrostTravel;
import com.legacyheroes.hero.Combat;
import com.legacyheroes.hero.Hero;
import com.legacyheroes.hero.HeroFlight;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.HulkHero;
import com.legacyheroes.hero.Illusions;
import com.legacyheroes.hero.Profile;
import com.legacyheroes.hero.PunyGod;
import com.legacyheroes.hero.Reactor;
import com.legacyheroes.hero.Spell;
import com.legacyheroes.hero.Spells;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.registry.ModBlocks;
import com.legacyheroes.registry.ModCreativeTabs;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.suit.AssemblyTimeline;
import com.legacyheroes.suit.BodyPart;
import com.legacyheroes.suit.GantryControl;
import com.legacyheroes.suit.Hangar;
import com.legacyheroes.suit.SuitAssembly;
import com.legacyheroes.suit.SuitCommands;
import com.legacyheroes.suit.SuitParts;
import com.legacyheroes.suit.SuitPieces;
import com.mojang.authlib.GameProfile;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Le novità della 0.4: passerelle, pezzi singoli, pilota automatico, teche e i tre nuovi eroi. */
@GameTestHolder(LegacyHeroes.MOD_ID)
@PrefixGameTestTemplate(false)
public class SuitGameTests {
    private static final String EMPTY = "test_empty";

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "test"));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 position = helper.absoluteVec(new Vec3(4.5, 2.0, 1.5));
        player.moveTo(position.x, position.y, position.z, 0.0F, 0.0F);
        return player;
    }

    private static ServerPlayer dressed(GameTestHelper helper, List<Item> pieces) {
        ServerPlayer player = player(helper);
        for (Item piece : pieces) {
            player.setItemSlot(((ArmorItem) piece).getEquipmentSlot(), piece.getDefaultInstance());
        }
        return player;
    }

    private static Husk target(GameTestHelper helper, ServerPlayer player) {
        helper.setBlock(new BlockPos(4, 1, 7), Blocks.STONE);
        Husk husk = helper.spawn(EntityType.HUSK, new BlockPos(4, 2, 7));
        husk.setNoAi(true);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, husk.getBoundingBox().getCenter());
        return husk;
    }

    private static void finish(GameTestHelper helper, ServerPlayer player) {
        SuitAssembly.finishNow(player);
        player.discard();
        helper.killAllEntities();
        helper.succeed();
    }

    private static BlockPos gantry(GameTestHelper helper, BlockPos relative) {
        BlockPos center = helper.absolutePos(relative);
        BlockState state = ModBlocks.SUIT_GANTRY.get().defaultBlockState();
        helper.getLevel().setBlockAndUpdate(center, state);
        state.getBlock().setPlacedBy(helper.getLevel(), center, state, null, ItemStack.EMPTY);
        return center;
    }

    @GameTest(template = EMPTY, batch = "long_gantry")
    public static void fourUnitsShareOneBay(GameTestHelper helper) {
        BlockPos first = gantry(helper, new BlockPos(4, 2, 1));
        try {
            for (int i = 1; i <= 4; i++) {
                BlockPos next = gantry(helper, new BlockPos(4, 2, 1 + 3 * i));
                int expected = i < 4 ? i + 1 : 1;
                helper.assertTrue(GantryControl.units(helper.getLevel(), next).size() == expected, "Modulo " + i);
            }
            helper.assertTrue(GantryControl.units(helper.getLevel(), first).size() == 4, "Limite passerella");
        } finally {
            for (int i = 0; i < 5; i++) {
                helper.getLevel().removeBlock(helper.absolutePos(new BlockPos(4, 2, 1 + 3 * i)), false);
            }
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void separatePilotsAndPortalPackets(GameTestHelper helper) {
        ServerPlayer owner = player(helper);
        ServerPlayer guest = player(helper);
        Profile.of(owner).setReactor(Reactor.NEW_ELEMENT);
        helper.assertFalse(Profile.of(guest).reactor().isInstalled() || SuitCommands.onSuitKey(guest), "Reattore condiviso");
        PortalEntity first = PortalEntity.open(owner, helper.getLevel(), owner.position());
        PortalEntity.open(guest, helper.getLevel(), guest.position());
        helper.assertTrue(PortalEntity.close(guest) && PortalEntity.hasOpen(owner), "Chiusura della coppia sbagliata");
        helper.spawn(EntityType.HUSK, 4, 2, 3);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            PortalViewPacket view = PortalViewPacket.capture(first.getId(), helper.getLevel(), owner.position());
            view.write(buf);
            PortalViewPacket decoded = PortalViewPacket.read(buf);
            helper.assertTrue(Arrays.equals(view.unpack(), decoded.unpack()) && decoded.portalId() == first.getId(), "Vista alterata");
            PortalEntitiesPacket moving = PortalEntitiesPacket.capture(first.getId(), helper.getLevel(), owner.position(), true);
            moving.write(buf);
            PortalEntitiesPacket copy = PortalEntitiesPacket.read(buf);
            helper.assertTrue(!buf.isReadable() && copy.entities().stream().anyMatch(e -> e.type() == EntityType.HUSK), "Mob assente");
        } finally {
            buf.release();
            PortalEntity.close(owner);
            guest.discard();
        }
        finish(helper, owner);
    }

    // ------------------------------------------------------------ Metodi di vestizione

    /** Le armature da piattaforma non si indossano né si tolgono in nessun altro modo, nemmeno in creativa. */
    @GameTest(template = EMPTY)
    public static void platformSuitsNeedThePlatform(GameTestHelper helper) {
        for (Mark mark : Marks.all()) {
            if (mark.assembly() != Mark.Assembly.GANTRY) {
                continue;
            }
            ServerPlayer player = player(helper);
            player.setGameMode(GameType.CREATIVE);
            Hangar.of(player).installImplants();
            Hangar.of(player).store(mark, SuitPieces.createNew(mark), 0L);
            helper.assertFalse(SuitCommands.wear(player, mark), "Mark " + mark.number() + " richiamata senza piattaforma");
            SuitPieces.createNew(mark).forEach(player::setItemSlot);
            helper.assertFalse(SuitCommands.onSuitKey(player) || SuitCommands.eject(player), "Mark " + mark.number() + " tolta senza piattaforma");
            helper.assertTrue(SuitPieces.completeMark(player) == mark && !SuitAssembly.isRunning(player), "Mark " + mark.number() + " smontata in volo");
            player.discard();
        }
        helper.assertTrue(Marks.get(2).assembly() == Mark.Assembly.GANTRY, "La Mark II deve essere da piattaforma");
        helper.succeed();
    }

    /** Si sale e i bracci partono da soli; scendendo si fermano, risalendo riprendono dallo stesso punto. */
    @GameTest(template = EMPTY, timeoutTicks = 500)
    public static void platformWorksAloneAndResumes(GameTestHelper helper) {
        BlockPos center = gantry(helper, new BlockPos(4, 1, 4));
        ServerPlayer player = player(helper);
        Mark mark = Marks.get(2);
        Hangar.of(player).store(mark, SuitPieces.createNew(mark), 0L);
        ((SuitGantryBlockEntity) helper.getLevel().getBlockEntity(center)).add(player.getUUID(), mark);
        Vec3 on = SuitGantryBlock.standingPoint(center);
        Vec3 off = on.add(0.0, 1.0, -3.4);
        int[] worn = new int[1];
        helper.onEachTick(() -> {
            GantryControl.tick(player);
            SuitAssembly.tick(player);
        });
        // Sospeso a pelo della pedana, come chi arriva in volo in creativa
        player.setPos(on.add(0.0, 0.05, 0.0));
        helper.runAfterDelay(55, () -> {
            worn[0] = SuitParts.of(player).size();
            helper.assertTrue(worn[0] > 0 && worn[0] < 8, "Pezzi montati: " + worn[0]);
            player.setPos(off);
        });
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(SuitParts.of(player).size() == worn[0] && SuitAssembly.isRunning(player), "Fuori dalla piattaforma i bracci devono fermarsi");
            player.setPos(on);
        });
        helper.runAfterDelay(215, () -> {
            helper.assertTrue(SuitPieces.completeMark(player) == mark && !SuitAssembly.isRunning(player), "Il lavoro non è ripreso");
            player.setPos(off);
        });
        helper.runAfterDelay(220, () -> player.setPos(on));
        helper.runAfterDelay(365, () -> {
            helper.assertTrue(SuitPieces.wornMark(player) == null && Hangar.of(player).hasCompleteSuit(2), "Risalendo l'armatura va tolta");
            finish(helper, player);
        });
    }

    /** Piattaforme affiancate diventano una passerella: ci si muove e i bracci continuano, più in fretta. */
    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "passerella")
    public static void platformsJoinIntoAWalkway(GameTestHelper helper) {
        BlockPos first = gantry(helper, new BlockPos(4, 1, 2));
        BlockPos second = gantry(helper, new BlockPos(4, 1, 5));
        helper.assertTrue(GantryControl.units(helper.getLevel(), first).size() == 2, "Le piattaforme non si collegano");
        helper.assertTrue(helper.getLevel().getBlockState(first).getValue(BlockStateProperties.SOUTH)
                && helper.getLevel().getBlockState(second).getValue(BlockStateProperties.NORTH), "Il bordo fra le due deve sparire");
        ServerPlayer player = player(helper);
        for (int number : new int[]{2, 3, 4}) {
            Hangar.of(player).store(Marks.get(number), SuitPieces.createNew(Marks.get(number)), 0L);
            // I posti sono gli stessi da qualunque modulo li si guardi
            helper.assertTrue(((SuitGantryBlockEntity) helper.getLevel().getBlockEntity(number == 3 ? second : first)).add(player.getUUID(), Marks.get(number)), "Tre posti");
        }
        SuitGantryBlockEntity platform = (SuitGantryBlockEntity) helper.getLevel().getBlockEntity(first);
        helper.assertFalse(platform.add(player.getUUID(), Marks.get(6)), "Una quarta armatura non ci sta");
        helper.assertFalse(((SuitGantryBlockEntity) helper.getLevel().getBlockEntity(second)).add(player.getUUID(), Marks.get(6)), "Nemmeno dall'altro modulo");
        platform.setMode(player.getUUID(), SuitGantryBlockEntity.AutoMode.FIRST);
        player.setOnGround(true);
        int[] ticks = new int[1];
        helper.onEachTick(() -> {
            // Avanti e indietro da una piattaforma all'altra
            double along = 1.5 + 1.5 * Math.sin(ticks[0]++ * 0.08);
            player.setPos(SuitGantryBlock.standingPoint(first).add(0.0, 0.0, along));
            GantryControl.tick(player);
            SuitAssembly.tick(player);
        });
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(SuitPieces.completeMark(player) == Marks.get(2), "Camminando i bracci devono finire la prima armatura della pila");
            helper.getLevel().destroyBlock(second, false);
            helper.assertFalse(helper.getLevel().getBlockState(first).getValue(BlockStateProperties.SOUTH), "Il bordo deve tornare");
            finish(helper, player);
        });
    }

    // ------------------------------------------------------------ Un pezzo alla volta

    @GameTest(template = EMPTY)
    public static void everyPieceWorksOnItsOwn(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        var pieces = SuitPieces.createNew(Marks.get(42));
        player.setItemSlot(EquipmentSlot.FEET, pieces.get(EquipmentSlot.FEET));
        helper.assertTrue(Heroes.IRON_MAN.canFly(player) && HeroFlight.isUnstable(player), "Con i soli stivali si vola, ma male");
        double legsOnly = Heroes.IRON_MAN.boostSpeed(player);
        helper.assertTrue(Heroes.IRON_MAN.attack(player, false) == null, "Senza mani non si spara");
        helper.assertTrue(Heroes.IRON_MAN.abilities(player).get(AbilityKey.C) == null, "Senza busto niente unibeam");
        player.setItemSlot(EquipmentSlot.CHEST, pieces.get(EquipmentSlot.CHEST));
        helper.assertTrue(Heroes.IRON_MAN.attack(player, false) != null && Heroes.IRON_MAN.abilities(player).get(AbilityKey.C) != null, "Con il busto si spara");
        helper.assertTrue(Heroes.IRON_MAN.boostSpeed(player) > legsOnly * 1.5 && !HeroFlight.isUnstable(player), "Con le mani si vola meglio");
        helper.assertTrue(Heroes.IRON_MAN.abilities(player).get(AbilityKey.V) == null, "Senza casco niente visiera");
        player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        helper.assertFalse(Heroes.IRON_MAN.canFly(player), "Senza stivali non si vola");
        finish(helper, player);
    }

    @GameTest(template = EMPTY)
    public static void helmetAlwaysArrivesLast(GameTestHelper helper) {
        Set<BodyPart> firsts = new HashSet<>();
        for (long seed = 0; seed < 60; seed++) {
            AssemblyTimeline timeline = AssemblyTimeline.of(Mark.Assembly.IMPLANTS, false, seed);
            BodyPart first = Arrays.stream(BodyPart.values()).min(Comparator.comparingInt(timeline::end)).orElseThrow();
            BodyPart last = Arrays.stream(BodyPart.values()).max(Comparator.comparingInt(timeline::end)).orElseThrow();
            firsts.add(first);
            helper.assertTrue(last == BodyPart.HELMET, "Ultimo pezzo: " + last);
        }
        helper.assertTrue(firsts.size() >= 5, "L'ordine deve cambiare ogni volta: " + firsts);
        helper.succeed();
    }

    // ------------------------------------------------------------ Pilota automatico, ordini e teche

    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "ordini")
    public static void emptySuitStandsObeysAndReturns(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        helper.getLevel().addFreshEntity(player);
        SuitPieces.createNew(Marks.get(46)).forEach(player::setItemSlot);
        helper.assertTrue(Heroes.IRON_MAN.useAbility(player, AbilityKey.N) || SuitPieces.wornMark(player) == null, "Con N si esce");
        helper.assertTrue(SuitPieces.wornMark(player) == null && SuitEntity.of(player).size() == 1, "L'armatura deve restare in piedi");
        SuitEntity suit = SuitEntity.of(player).get(0);
        helper.assertTrue(suit.order() == SuitEntity.Order.STAY && suit.pieces().size() == 4, "Deve stare ferma, completa");
        SuitCommands.onOrder(player, suit, SuitEntity.Order.DEFEND);
        Husk husk = target(helper, player);
        helper.runAfterDelay(90, () -> {
            helper.assertTrue(husk.getHealth() < husk.getMaxHealth() || !husk.isAlive(), "In difesa deve sparare ai nemici");
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "Ha colpito il proprietario");
            husk.discard();
            SuitCommands.onOrder(player, suit, SuitEntity.Order.COME);
        });
        helper.onEachTick(() -> SuitAssembly.tick(player));
        helper.runAfterDelay(330, () -> {
            helper.assertTrue(SuitPieces.completeMark(player) == Marks.get(46), "Richiamata, deve infilarsi");
            helper.assertTrue(SuitEntity.of(player).isEmpty(), "Armatura duplicata");
            finish(helper, player);
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "teche")
    public static void suitsLeaveFromTheirCase(GameTestHelper helper) {
        BlockPos base = helper.absolutePos(new BlockPos(1, 2, 7));
        BlockState state = ModBlocks.SUIT_CASE.get().defaultBlockState();
        helper.getLevel().setBlockAndUpdate(base, state);
        state.getBlock().setPlacedBy(helper.getLevel(), base, state, null, ItemStack.EMPTY);
        ServerPlayer player = player(helper);
        helper.getLevel().addFreshEntity(player);
        Mark mark = Marks.get(17);
        Profile.of(player).setReactor(Reactor.NEW_ELEMENT);
        Hangar.of(player).installImplants();
        Hangar.of(player).store(mark, SuitPieces.createNew(mark), 0L);
        SuitCaseBlockEntity suitCase = (SuitCaseBlockEntity) helper.getLevel().getBlockEntity(base);
        suitCase.assign(player, mark);
        helper.assertTrue(suitCase.isPresent() && suitCase.isOwnedBy(player), "L'armatura deve stare nella teca");
        helper.assertTrue(SuitCommands.onSuitKey(player), "Il richiamo non parte");
        List<SuitEntity> suits = SuitEntity.of(player);
        helper.assertTrue(suits.size() == 1 && suits.get(0).position().distanceTo(base.getCenter()) < 2.5, "Deve uscire dalla teca");
        helper.onEachTick(() -> SuitAssembly.tick(player));
        helper.runAfterDelay(200, () -> {
            helper.assertTrue(SuitPieces.completeMark(player) == mark && !suitCase.isPresent(), "Non è arrivata");
            helper.assertTrue(SuitCommands.onSuitKey(player), "Non si toglie");
        });
        helper.runAfterDelay(390, () -> {
            helper.assertTrue(Hangar.of(player).hasCompleteSuit(17) && suitCase.isPresent(), "Non è tornata nella teca");
            helper.getLevel().destroyBlock(base.above(), true);
            helper.assertTrue(Hangar.of(player).home(17) == null && helper.getLevel().getBlockState(base).isAir(), "Rotta la teca, la casa si dimentica");
            finish(helper, player);
        });
    }

    // ------------------------------------------------------------ I nuovi eroi

    @GameTest(template = EMPTY, batch = "ragno")
    public static void spiderManPowersWork(GameTestHelper helper) {
        ServerPlayer player = dressed(helper, ModItems.costume("spider_man"));
        helper.assertTrue(Heroes.wornBy(player) == Heroes.SPIDER_MAN, "Costume non riconosciuto");
        Husk husk = target(helper, player);
        float health = husk.getHealth();
        helper.assertTrue(Combat.fire(player, Heroes.SPIDER_MAN, Heroes.SPIDER_MAN.attack(player, false), 1.0F), "Ragnatela non partita");
        helper.assertTrue(husk.getHealth() < health && husk.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Il nemico deve restare invischiato");
        helper.assertTrue(Combat.fire(player, Heroes.SPIDER_MAN, Heroes.SPIDER_MAN.attack(player, true), 0.0F), "Strattone non partito");
        helper.assertTrue(husk.getDeltaMovement().z < 0.0, "Il nemico deve volare verso Spider-Man");
        for (AbilityKey key : new AbilityKey[]{AbilityKey.C, AbilityKey.V, AbilityKey.N}) {
            husk.setHealth(husk.getMaxHealth());
            helper.assertTrue(Heroes.SPIDER_MAN.useAbility(player, key), key + " non funziona");
        }
        helper.assertTrue(husk.hasEffect(MobEffects.GLOWING), "Il senso di ragno deve svelare i nemici");
        helper.assertTrue(Heroes.SPIDER_MAN.modifyDamage(player, player.damageSources().fall(), 20.0F) == 0.0F, "Non si fa male cadendo");
        finish(helper, player);
    }

    @GameTest(template = EMPTY, batch = "mistico", timeoutTicks = 200)
    public static void doctorStrangePowersWork(GameTestHelper helper) {
        ServerPlayer player = dressed(helper, ModItems.costume("doctor_strange"));
        Hero strange = Heroes.DOCTOR_STRANGE;
        helper.assertTrue(Heroes.wornBy(player) == strange && strange.canFly(player), "Il Mantello deve far volare");
        Husk husk = target(helper, player);
        float health = husk.getHealth();
        helper.assertTrue(Combat.fire(player, strange, strange.attack(player, false), 0.0F) && husk.getHealth() < health, "Dardo non riuscito");
        husk.setHealth(husk.getMaxHealth());
        helper.assertTrue(strange.useAbility(player, AbilityKey.X) && husk.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Cyttorak non lega");
        helper.assertTrue(strange.useAbility(player, AbilityKey.Z), "Scudo non aperto");
        helper.assertTrue(strange.modifyDamage(player, player.damageSources().generic(), 10.0F) < 2.0F, "Lo scudo deve parare");
        helper.assertTrue(strange.useAbility(player, AbilityKey.C), "Le copie non appaiono");
        husk.setHealth(husk.getMaxHealth());
        husk.setNoAi(false);
        helper.assertTrue(strange.useAbility(player, AbilityKey.N), "Il tempo non si ferma");
        Vec3 frozen = husk.position();
        helper.assertFalse(strange.useAbility(player, AbilityKey.V), "Il portale si apre solo dopo aver scelto la meta");
        Vec3 exit = player.position().add(3.0, 0.0, 3.0);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(husk.position().distanceTo(frozen) < 0.05, "Il nemico si muove a tempo fermo");
            helper.assertTrue(BifrostTravel.request(player, helper.getLevel().dimension().location(), exit.x, exit.y, exit.z, false), "Portale non aperto");
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(PortalEntity.class, player.getBoundingBox().inflate(12.0)).size() == 2, "Servono due aperture collegate");
            helper.assertTrue(PortalEntity.hasOpen(player), "Il portale deve risultare aperto");
            Heroes.DOCTOR_STRANGE.useAbility(player, AbilityKey.V);
            helper.assertFalse(PortalEntity.hasOpen(player), "Premendo ancora V il portale si richiude");
            finish(helper, player);
        });
    }

    /** Un portale scagliato raggiunge il bersaglio e lo spedisce all'ultima meta. */
    @GameTest(template = EMPTY, batch = "lancio", timeoutTicks = 200)
    public static void thrownPortalSendsTheTargetAway(GameTestHelper helper) {
        ServerPlayer player = dressed(helper, ModItems.costume("doctor_strange"));
        helper.getLevel().addFreshEntity(player);
        Husk husk = target(helper, player);
        Vec3 start = husk.position();
        Vec3 exit = helper.absoluteVec(new Vec3(1.5, 5.0, 1.5));
        PortalEntity.open(player, helper.getLevel(), exit);
        helper.runAfterDelay(20, () -> helper.assertTrue(Heroes.DOCTOR_STRANGE.throwPortal(player, husk.getId()), "Il portale non parte"));
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(husk.position().distanceTo(start) > 3.0 && husk.position().distanceTo(exit) < 4.0, "Il bersaglio non è stato spedito: " + husk.position().subtract(start));
            PortalEntity.close(player);
            finish(helper, player);
        });
    }

    /** Ogni incantesimo della ruota riesce con la sequenza giusta e fallisce con una lettera sbagliata. */
    @GameTest(template = EMPTY, batch = "ruota", timeoutTicks = 300)
    public static void everySpellNeedsItsCombination(GameTestHelper helper) {
        ServerPlayer player = dressed(helper, ModItems.costume("doctor_strange"));
        helper.getLevel().addFreshEntity(player);
        Husk husk = target(helper, player);
        helper.assertTrue(Arrays.stream(Spell.values()).map(Spell::combination).distinct().count() == Spell.values().length, "Due incantesimi con la stessa sequenza");
        for (Spell spell : Spell.values()) {
            husk.setHealth(husk.getMaxHealth());
            helper.assertFalse(Spells.cast(player, spell, spell.combination().substring(1) + "X"), spell + ": sequenza sbagliata accettata");
            helper.assertTrue(Spells.cast(player, spell, spell.combination()), spell + " non riesce");
            helper.assertFalse(Spells.cast(player, spell, spell.combination()), spell + " non si ricarica");
        }
        helper.assertTrue(SuitData.isCloaked(player.getItemBySlot(EquipmentSlot.CHEST)), "La nebbia deve nascondere");
        husk.setHealth(husk.getMaxHealth());
        // Il giocatore di prova è invulnerabile: si chiede direttamente allo specchio
        boolean reflected = Spells.reflects(player, player.damageSources().mobAttack(husk), 6.0F);
        helper.assertTrue(reflected && husk.getHealth() < husk.getMaxHealth(), "Lo specchio deve rimandare il colpo");
        helper.onEachTick(() -> Heroes.DOCTOR_STRANGE.serverTick(player));
        helper.runAfterDelay(260, () -> {
            helper.assertFalse(SuitData.isCloaked(player.getItemBySlot(EquipmentSlot.CHEST)), "La nebbia deve svanire");
            finish(helper, player);
        });
    }

    /** Evocate le proiezioni, il vero Strange finisce in un posto del cerchio diverso ogni volta. */
    @GameTest(template = EMPTY, batch = "ikonn")
    public static void illusionsHideTheRealOne(GameTestHelper helper) {
        ServerPlayer player = dressed(helper, ModItems.costume("doctor_strange"));
        Vec3 center = helper.absoluteVec(new Vec3(4.5, 5.0, 4.5));
        Set<Integer> places = new HashSet<>();
        player.setPos(center);
        for (int i = 0; i < 24; i++) {
            AbilityCooldowns.forget(player.getUUID());
            helper.assertTrue(Heroes.DOCTOR_STRANGE.useAbility(player, AbilityKey.C), "Le proiezioni non appaiono");
            int seat = Illusions.seatOf(player);
            helper.assertTrue(seat >= 0 && seat < Illusions.RING, "Il vero Strange deve stare sul bordo: " + seat);
            helper.assertTrue(Illusions.place(helper.getLevel(), center, seat, Illusions.CENTER, false).distanceTo(center) > 3.0, "Al centro ci va una proiezione");
            places.add(seat);
        }
        helper.assertTrue(places.size() >= 5, "Il posto deve cambiare: " + places);
        finish(helper, player);
    }

    @GameTest(template = EMPTY, batch = "hulk", timeoutTicks = 260)
    public static void bannerBecomesHulkAndBack(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        helper.assertFalse(Heroes.HULK.dressUp(player), "Senza siero gamma non ci si trasforma");
        Hangar.of(player).exposeToGamma();
        helper.assertTrue(SuitCommands.onCostumeKey(player) && Heroes.wornBy(player) == Heroes.HULK, "La trasformazione non parte");
        helper.assertTrue(Heroes.HULK.attack(player, false) == null, "Mentre cresce non attacca");
        helper.onEachTick(() -> {
            if (Heroes.HULK.isWornBy(player)) {
                Heroes.HULK.serverTick(player);
            }
        });
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(HulkHero.growth(player) == 100 && Heroes.HULK.scale(player) > 1.6F, "Crescita incompleta: " + HulkHero.growth(player));
            Husk husk = target(helper, player);
            float health = husk.getHealth();
            helper.assertTrue(Combat.fire(player, Heroes.HULK, Heroes.HULK.attack(player, true), 0.0F) && husk.getHealth() < health, "Battito non riuscito");
            husk.discard();
            for (AbilityKey key : new AbilityKey[]{AbilityKey.Z, AbilityKey.X, AbilityKey.V, AbilityKey.N}) {
                helper.assertTrue(Heroes.HULK.useAbility(player, key), key + " non funziona");
            }
            Husk loki = target(helper, player);
            helper.assertTrue(Heroes.HULK.useAbility(player, AbilityKey.C), "Il dio gracile non viene afferrato");
            PunyGod.forget(player);
            loki.discard();
            helper.assertTrue(SuitCommands.onCostumeKey(player), "Non si calma");
        });
        helper.runAfterDelay(170, () -> {
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(Items.DIAMOND_HELMET) && player.getItemBySlot(EquipmentSlot.CHEST).isEmpty(),
                    "Banner deve ritrovare i suoi vestiti");
            finish(helper, player);
        });
    }

    /** Due armature per riga: la quinta casella resta libera. */
    @GameTest(template = EMPTY)
    public static void creativeTabKeepsTheMiddleSlotFree(GameTestHelper helper) {
        var parameters = new CreativeModeTab.ItemDisplayParameters(helper.getLevel().enabledFeatures(), true, helper.getLevel().registryAccess());
        for (var tab : ModCreativeTabs.TABS.getEntries()) {
            tab.get().buildContents(parameters);
            helper.assertTrue(tab.get().getDisplayItems().size() > 9, tab.getId() + " è vuota");
        }
        List<ItemStack> armors = List.copyOf(ModCreativeTabs.ARMORS.get().getDisplayItems());
        for (int i = 0; i < armors.size(); i++) {
            if (i % 9 == 4 && armors.get(i).getItem() instanceof ArmorItem) {
                helper.fail("La casella centrale della riga " + (i / 9 + 1) + " è occupata");
            }
        }
        helper.succeed();
    }
}
