package com.legacyheroes.gametest;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.block.SuitCaseBlockEntity;
import com.legacyheroes.block.SuitGantryBlockEntity;
import com.legacyheroes.client.ModKeys;
import com.legacyheroes.client.screen.ArmoryScreen;
import com.legacyheroes.hero.AbilityKey;
import com.legacyheroes.item.SuitData;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.network.AbilityPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.registry.ModBlocks;
import com.legacyheroes.registry.ModCreativeTabs;
import com.legacyheroes.registry.ModItems;
import com.legacyheroes.suit.GantryControl;
import com.legacyheroes.suit.Hangar;
import com.legacyheroes.suit.SuitCommands;
import com.legacyheroes.suit.SuitPieces;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Giro fotografico automatico: gradlew runClient -Pfoto. Immagini in run-photo/screenshots. Escluso dal jar finale. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class PhotoTour {
    private static final boolean ENABLED = Boolean.getBoolean("legacyheroes.photo");
    private static final BlockPos FABRICATOR = new BlockPos(2, -60, 4);
    private static final Queue<Step> STEPS = new ArrayDeque<>();
    private static final Minecraft MINECRAFT = Minecraft.getInstance();
    private static boolean started;
    private static int wait;

    private record Step(int delay, BooleanSupplier ready, Runnable action) {
    }

    /** Cinepresa libera: un supporto per armature che esiste solo sul client. */
    private static ArmorStand cameraman;
    private static Vec3 followOffset;
    private static Vec3 followTarget;

    private PhotoTour() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ENABLED || event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!started) {
            if (MINECRAFT.screen instanceof TitleScreen) {
                started = true;
                MINECRAFT.getWindow().setWindowed(1280, 720);
                createWorld();
                plan();
            }
            return;
        }
        if (MINECRAFT.player == null || MINECRAFT.getSingleplayerServer() == null || STEPS.isEmpty()) {
            return;
        }
        follow();
        if (++wait >= STEPS.peek().delay() && STEPS.peek().ready().getAsBoolean()) {
            wait = 0;
            STEPS.poll().action().run();
        }
    }

    private static void createWorld() {
        LevelSettings settings = new LevelSettings("Foto " + System.currentTimeMillis(), GameType.CREATIVE, false,
                Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
        MINECRAFT.createWorldOpenFlows().createFreshLevel(settings.levelName(), settings, new WorldOptions(1L, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions());
    }

    // ------------------------------------------------------------ Strumenti

    private static void then(int delay, Runnable action) {
        STEPS.add(new Step(delay, () -> true, action));
    }

    private static void when(BooleanSupplier ready, Runnable action) {
        STEPS.add(new Step(1, ready, action));
    }

    /** Inquadra un punto da un altro, indipendentemente da dove guarda il giocatore. */
    private static void film(double x, double y, double z, double targetX, double targetY, double targetZ, int fov) {
        followOffset = null;
        placeCamera(new Vec3(x, y, z), new Vec3(targetX, targetY, targetZ));
        camera(CameraType.FIRST_PERSON, true, fov);
    }

    /** Come film, ma segue il giocatore. */
    private static void filmFollowing(Vec3 offset, Vec3 target, int fov) {
        followOffset = offset;
        followTarget = target;
        follow();
        camera(CameraType.FIRST_PERSON, true, fov);
    }

    private static void follow() {
        if (followOffset != null) {
            placeCamera(MINECRAFT.player.position().add(followOffset), MINECRAFT.player.position().add(followTarget));
        }
    }

    private static void placeCamera(Vec3 position, Vec3 target) {
        if (cameraman == null || cameraman.level() != MINECRAFT.level) {
            cameraman = new ArmorStand(MINECRAFT.level, 0.0, 0.0, 0.0);
        }
        Vec3 look = target.subtract(position);
        cameraman.setPos(position.x, position.y - cameraman.getEyeHeight(), position.z);
        cameraman.setYRot((float) Math.toDegrees(Math.atan2(-look.x, look.z)));
        cameraman.setXRot((float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
        cameraman.yHeadRot = cameraman.getYRot();
        cameraman.yHeadRotO = cameraman.getYRot();
        cameraman.setOldPosAndRot();
        MINECRAFT.setCameraEntity(cameraman);
    }

    private static void ownEyes(CameraType type, boolean hideGui, int fov) {
        followOffset = null;
        MINECRAFT.setCameraEntity(MINECRAFT.player);
        camera(type, hideGui, fov);
    }

    private static void dressThor(String weapon) {
        undress();
        commands("item replace entity @p armor.head with legacyheroes:thor_helmet",
                "item replace entity @p armor.chest with legacyheroes:thor_chestplate",
                "item replace entity @p armor.legs with legacyheroes:thor_leggings",
                "item replace entity @p armor.feet with legacyheroes:thor_boots",
                "item replace entity @p weapon.mainhand with legacyheroes:" + weapon);
    }

    private static void photo(int delay, String name) {
        then(delay, () -> Screenshot.grab(MINECRAFT.gameDirectory, name + ".png", MINECRAFT.getMainRenderTarget(), message -> { }));
    }

    private static void onServer(Consumer<ServerPlayer> action) {
        IntegratedServer server = MINECRAFT.getSingleplayerServer();
        server.execute(() -> action.accept(server.getPlayerList().getPlayers().get(0)));
    }

    private static void commands(String... commands) {
        onServer(player -> {
            for (String command : commands) {
                player.server.getCommands().performPrefixedCommand(player.server.createCommandSourceStack(), command);
            }
        });
    }

    private static void wear(int number, float charge) {
        onServer(player -> SuitPieces.createNew(Marks.get(number)).forEach((slot, stack) -> {
            com.legacyheroes.item.SuitData.setEnergy(stack, Math.round(Marks.get(number).capacity() * charge));
            player.setItemSlot(slot, stack);
        }));
    }

    private static void undress() {
        commands("item replace entity @p armor.head with air", "item replace entity @p armor.chest with air",
                "item replace entity @p armor.legs with air", "item replace entity @p armor.feet with air", "clear @p");
    }

    private static void press(AbilityKey key) {
        ModNetwork.CHANNEL.sendToServer(new AbilityPacket(key));
    }

    private static void hold(KeyMapping key, boolean down) {
        key.setDown(down);
    }

    /** Come Minecraft quando un tasto resta giù: un clic ripetuto di continuo. */
    private static void holdWithRepeats(AbilityKey key, int ticks) {
        KeyMapping mapping = ModKeys.ABILITIES.get(key);
        for (int i = 0; i < ticks; i++) {
            then(1, () -> {
                KeyMapping.set(mapping.getKey(), true);
                KeyMapping.click(mapping.getKey());
            });
        }
        then(1, () -> KeyMapping.set(mapping.getKey(), false));
    }

    private static void check(boolean condition, String message) {
        com.mojang.logging.LogUtils.getLogger().info("[PhotoTour] {}: {}", condition ? "OK" : "ERRORE", message);
    }

    private static void costume(String hero) {
        undress();
        onServer(player -> {
            for (var piece : ModItems.costume(hero)) {
                player.getInventory().add(piece.getDefaultInstance());
            }
        });
    }

    /** Guarda verso +X, così la scena si riprende bene di lato. */
    private static void stage(double x, int yaw, int pitch) {
        commands("kill @e[type=!player]", "tp @p " + x + " -60 0.5 " + yaw + " " + pitch);
    }

    private static void camera(CameraType type, boolean hideGui, int fov) {
        MINECRAFT.options.setCameraType(type);
        MINECRAFT.options.hideGui = hideGui;
        MINECRAFT.options.fov().set(fov);
    }

    private static void fly(boolean flying) {
        MINECRAFT.player.getAbilities().flying = flying;
        MINECRAFT.player.onUpdateAbilities();
    }

    private static void select(int number) {
        if (MINECRAFT.screen instanceof ArmoryScreen screen) {
            screen.select(Marks.get(number));
        }
    }

    private static String husk(double x, double z) {
        return "summon husk " + x + " -60 " + z + " {NoAI:1b,Silent:1b,PersistenceRequired:1b}";
    }

    private static String stand(double x, double y, double z, int yaw, int number) {
        StringBuilder armor = new StringBuilder();
        for (String piece : new String[]{"boots", "leggings", "chestplate", "helmet"}) {
            armor.append(armor.isEmpty() ? "" : ",").append("{id:\"legacyheroes:mark_").append(number).append('_').append(piece)
                    .append("\",Count:1b}");
        }
        return "summon armor_stand " + x + " " + y + " " + z + " {NoBasePlate:1b,ShowArms:1b,Rotation:[" + yaw
                + "f,0f],ArmorItems:[" + armor + "]}";
    }

    // ------------------------------------------------------------ Sequenza

    private static void plan() {
        workshop();
        displayCases();
        ironMan();
        partialSuit();
        landings();
        spiderMan();
        doctorStrange();
        hulk();
        thor();
        creativeTabs();
        parade();
        then(5, MINECRAFT::stop);
    }

    private static void platform(ServerPlayer player, BlockPos center) {
        var gantry = ModBlocks.SUIT_GANTRY.get();
        player.level().setBlockAndUpdate(center, gantry.defaultBlockState());
        gantry.setPlacedBy(player.level(), center, gantry.defaultBlockState(), player, ItemStack.EMPTY);
    }

    private static void workshop() {
        then(60, () -> {
            commands("gamerule sendCommandFeedback false", "gamerule announceAdvancements false", "gamerule doMobSpawning false",
                    "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "time set 4000", "kill @e[type=!player]",
                    "tp @p 0.5 -60 0.5 0 5", "setblock 8 -60 12 legacyheroes:suit_fabricator{Energy:900000,DisplayedMark:43}",
                    "setblock 10 -60 12 legacyheroes:arc_reactor[lit=true]"
                            + "{Fuel:{Size:1,Items:[{Slot:0,id:\"legacyheroes:palladium_ingot\",Count:12b}]},Energy:900000}", "recipe take @p *");
            onServer(player -> {
                Hangar.Bay bay = Hangar.of(player);
                bay.installImplants();
                for (Mark mark : Marks.all()) {
                    if (mark.number() > 1 && mark.number() <= 49 && !mark.assembly().isPortable()) {
                        bay.store(mark, SuitPieces.createNew(mark), player.level().getGameTime());
                    }
                }
                for (int i = 0; i < 3; i++) {
                    platform(player, new BlockPos(0, -60, 8 + i * 3));
                }
                SuitGantryBlockEntity gantry = (SuitGantryBlockEntity) player.level().getBlockEntity(new BlockPos(0, -60, 8));
                for (int number : new int[]{2, 4, 3}) {
                    gantry.add(player.getUUID(), Marks.get(number));
                }
            });
            film(5.0, -56.4, 3.5, 0.8, -59.6, 11.0, 60);
        });
        photo(60, "01_passerella");
        then(2, () -> {
            ownEyes(CameraType.FIRST_PERSON, false, 70);
            onServer(player -> GantryControl.openScreen(player, new BlockPos(0, -60, 8)));
        });
        photo(30, "02_menu_piattaforma");
        then(2, () -> {
            MINECRAFT.setScreen(null);
            // Basta salire: i bracci partono da soli
            commands("tp @p 0.5 -59.75 8.5 180 0");
            film(2.7, -57.7, 4.7, 0.5, -58.8, 8.5, 60);
        });
        for (int shot = 3; shot <= 7; shot++) {
            photo(shot == 3 ? 22 : 17, "0" + shot + "_bracci");
        }
        then(1, () -> {
            commands("tp @p 0.5 -59.75 11.5 180 0");
            film(3.4, -57.4, 7.0, 0.5, -58.9, 11.5, 60);
        });
        photo(8, "08_seconda_piattaforma");
        then(40, () -> film(0.9, -58.3, 14.6, 0.5, -58.7, 11.5, 60));
        photo(4, "09_montata");
        then(1, () -> check(SuitPieces.completeMark(MINECRAFT.player) == Marks.get(3), "la vestizione automatica finisce sulla passerella"));
    }

    private static void displayCases() {
        then(2, () -> {
            undress();
            commands("tp @p 24.5 -60 0.5 0 0");
            onServer(player -> {
                int[] numbers = {17, 38, 43, 46};
                for (int i = 0; i < numbers.length; i++) {
                    BlockPos pos = new BlockPos(20 + i * 2, -60, 12);
                    var state = ModBlocks.SUIT_CASE.get().defaultBlockState();
                    player.level().setBlockAndUpdate(pos, state);
                    state.getBlock().setPlacedBy(player.level(), pos, state, player, ItemStack.EMPTY);
                    ((SuitCaseBlockEntity) player.level().getBlockEntity(pos)).assign(player, Marks.get(numbers[i]));
                }
            });
            commands("fill 22 -60 6 26 -58 6 stone_bricks");
            film(21.2, -58.4, 7.4, 23.4, -58.9, 12.4, 60);
        });
        photo(40, "10_teche");
        then(2, () -> {
            onServer(player -> SuitCommands.wear(player, Marks.get(43)));
            film(28.5, -57.2, 6.5, 24.5, -58.9, 10.5, 65);
        });
        photo(9, "11_esce_dalla_teca");
        photo(8, "12_esce_dalla_teca");
        then(1, () -> film(29.0, -56.5, 4.0, 24.5, -58.5, 4.5, 70));
        photo(6, "13_schiva_il_muro");
        photo(8, "14_schiva_il_muro");
        then(1, () -> film(27.0, -58.2, 3.4, 24.5, -58.9, 0.8, 60));
        photo(12, "15_si_apre");
        photo(14, "16_si_infila");
        photo(60, "17_mark_43");
        then(1, () -> check(SuitPieces.completeMark(MINECRAFT.player) == Marks.get(43), "l'armatura chiamata dalla teca viene indossata"));
        then(2, () -> press(AbilityKey.N));
        photo(9, "18_uscita");
        photo(40, "19_in_piedi");
        then(1, () -> {
            ownEyes(CameraType.FIRST_PERSON, false, 70);
            press(AbilityKey.N);
        });
        photo(25, "20_ordini");
        then(2, () -> MINECRAFT.setScreen(null));
    }

    private static void ironMan() {
        then(2, () -> {
            stage(40.5, 90, 0);
            wear(3, 0.8F);
            ownEyes(CameraType.FIRST_PERSON, false, 70);
            commands(husk(30.5, 0.5), husk(29.5, 5.5));
        });
        photo(45, "21_hud");
        then(2, () -> {
            hold(ModKeys.AIM, true);
            hold(MINECRAFT.options.keyAttack, true);
        });
        photo(18, "22_carica");
        then(1, () -> hold(MINECRAFT.options.keyAttack, false));
        photo(3, "23_repulsore");
        then(20, () -> {
            film(37.0, -58.4, 3.6, 39.8, -58.8, 0.5, 60);
            hold(MINECRAFT.options.keyUse, true);
        });
        photo(25, "24_guardia_pesante");
        then(1, () -> hold(MINECRAFT.options.keyUse, false));
        photo(3, "25_colpo_pesante");
        then(10, () -> {
            hold(ModKeys.AIM, false);
            film(38.0, -58.2, 1.6, 40.4, -58.3, 0.5, 50);
        });
        // La visiera: il tasto resta giù mezzo secondo e deve contare una volta sola
        holdWithRepeats(AbilityKey.V, 12);
        photo(20, "26_visiera_aperta");
        then(1, () -> check(SuitData.isVisorOpen(MINECRAFT.player.getItemBySlot(EquipmentSlot.HEAD)), "la visiera resta aperta"));
        holdWithRepeats(AbilityKey.V, 9);
        then(20, () -> check(!SuitData.isVisorOpen(MINECRAFT.player.getItemBySlot(EquipmentSlot.HEAD)), "la visiera si richiude"));
        photo(2, "27_visiera_chiusa");
        then(2, () -> {
            undress();
            commands("give @p legacyheroes:mark_85_capsule{Energy:8000000}");
            onServer(player -> Hangar.of(player).setSelected(85));
            film(37.0, -58.4, 1.8, 40.5, -58.9, 0.5, 60);
        });
        then(15, () -> press(AbilityKey.B));
        photo(24, "28_naniti");
    }

    private static void partialSuit() {
        then(60, () -> {
            undress();
            onServer(player -> {
                var pieces = SuitPieces.createNew(Marks.get(42));
                player.setItemSlot(EquipmentSlot.FEET, pieces.get(EquipmentSlot.FEET));
                player.setItemSlot(EquipmentSlot.LEGS, pieces.get(EquipmentSlot.LEGS));
            });
            commands("kill @e[type=!player]", "tp @p 40.5 -54 0.5 90 0");
            fly(true);
            filmFollowing(new Vec3(-2.8, 0.6, 2.4), new Vec3(0.0, 0.9, 0.0), 60);
        });
        photo(25, "29_solo_stivali");
        photo(9, "30_solo_stivali");
        then(2, () -> {
            fly(false);
            undress();
            commands("tp @p 40.5 -60 0.5 90 0");
            film(37.5, -58.2, 3.0, 40.5, -58.8, 0.5, 60);
        });
        then(12, () -> onServer(player -> SuitCommands.wear(player, Marks.get(42))));
        photo(30, "31_pezzi_in_arrivo");
        photo(14, "32_pezzi_in_arrivo");
    }

    /** Gli angoli dopo molti giri su sé stessi: era il caso in cui la testa ruotava su sé stessa. */
    private static void landing(String name, int first) {
        then(1, () -> {
            MINECRAFT.player.setYRot(MINECRAFT.player.getYRot() + 1080.0F);
            fly(false);
            commands("tp @p 40.5 -50 0.5");
            film(38.0, -58.8, 2.4, 40.5, -59.3, 0.5, 60);
        });
        then(8, () -> { });
        when(() -> MINECRAFT.player.onGround(), () -> { });
        for (int i = 0; i < 4; i++) {
            photo(4, (first + i) + "_atterraggio_" + name);
        }
        then(30, () -> { });
    }

    private static void landings() {
        then(50, () -> wear(3, 0.9F));
        landing("iron_man", 33);
        then(1, () -> dressThor("mjolnir"));
        then(30, () -> { });
        landing("thor", 37);
    }

    private static void spiderMan() {
        then(2, () -> {
            stage(60.5, 90, 0);
            costume("spider_man");
            commands("fill 40 -60 -8 44 -30 10 stone_bricks", husk(52.5, 0.5), husk(50.5, 4.5));
            film(57.5, -58.4, 2.6, 60.5, -58.9, 0.5, 60);
        });
        then(15, () -> press(AbilityKey.B));
        photo(9, "41_spider_man_si_veste");
        photo(30, "42_spider_man");
        then(1, () -> {
            film(58.0, -57.6, 5.0, 55.5, -59.0, 0.5, 70);
            hold(ModKeys.AIM, true);
            hold(MINECRAFT.options.keyAttack, true);
        });
        then(10, () -> hold(MINECRAFT.options.keyAttack, false));
        photo(3, "43_ragnatela");
        then(12, () -> {
            hold(ModKeys.AIM, false);
            press(AbilityKey.C);
        });
        photo(5, "44_granata");
        then(10, () -> {
            commands("kill @e[type=husk]", "tp @p 70.5 -44 0.5 90 -30");
            filmFollowing(new Vec3(4.0, 1.0, 5.0), new Vec3(-1.5, 1.4, 0.0), 75);
        });
        then(3, () -> hold(ModKeys.ABILITIES.get(AbilityKey.Z), true));
        photo(9, "45_dondolio");
        photo(9, "46_dondolio");
        then(1, () -> hold(ModKeys.ABILITIES.get(AbilityKey.Z), false));
    }

    private static void doctorStrange() {
        then(30, () -> {
            stage(80.5, 90, 0);
            commands("time set 12700");
            costume("doctor_strange");
            film(77.4, -58.4, 2.6, 80.5, -58.8, 0.5, 60);
        });
        then(15, () -> press(AbilityKey.B));
        photo(10, "47_strange_si_veste");
        photo(30, "48_strange");
        then(1, () -> {
            commands(husk(70.5, 0.5), husk(69.5, 4.5), husk(68.5, -3.5));
            film(76.0, -57.4, 6.0, 76.0, -58.6, 0.5, 75);
            hold(ModKeys.AIM, true);
            hold(MINECRAFT.options.keyUse, true);
        });
        photo(30, "49_carica_mistica");
        then(1, () -> hold(MINECRAFT.options.keyUse, false));
        photo(3, "50_esplosione_mistica");
        photo(5, "51_esplosione_mistica");
        then(15, () -> {
            hold(ModKeys.AIM, false);
            film(77.0, -58.2, 2.8, 80.5, -58.8, 0.5, 65);
            press(AbilityKey.Z);
        });
        photo(18, "52_serafini");
        then(10, () -> {
            commands(husk(73.5, 0.5));
            film(78.0, -57.6, 5.4, 75.5, -58.8, 0.5, 70);
        });
        then(8, () -> press(AbilityKey.X));
        photo(14, "53_cyttorak");
        then(20, () -> {
            film(73.0, -56.4, 6.5, 80.0, -58.6, 0.5, 70);
            press(AbilityKey.C);
        });
        photo(28, "54_ikonn");
        then(160, () -> {
            commands("kill @e[type=husk]", husk(73.5, 0.5), husk(75.5, -5.5));
            film(70.5, -55.0, 8.5, 80.0, -58.4, 0.5, 75);
        });
        then(6, () -> press(AbilityKey.N));
        photo(22, "55_gemma_del_tempo");
        photo(30, "56_gemma_del_tempo");
        then(130, () -> {
            commands("kill @e[type=!player]", "tp @p 80.5 -60 0.5 90 0");
            film(81.5, -57.6, 5.5, 78.0, -58.4, 0.5, 70);
            ModNetwork.CHANNEL.sendToServer(new com.legacyheroes.network.BifrostTravelPacket(
                    new net.minecraft.resources.ResourceLocation("the_nether"), 0.5, 0.0, 0.5, true));
        });
        photo(14, "57_portale");
        photo(24, "58_portale");
        then(1, () -> {
            commands("time set 4000");
            fly(true);
            MINECRAFT.options.keyUp.setDown(true);
            MINECRAFT.options.keySprint.setDown(true);
            commands("tp @p 100.5 -50 0.5 90 0");
            filmFollowing(new Vec3(3.5, 1.8, 3.5), new Vec3(0.0, 0.8, 0.0), 65);
        });
        photo(20, "59_mantello");
        then(1, () -> {
            MINECRAFT.options.keyUp.setDown(false);
            MINECRAFT.options.keySprint.setDown(false);
            fly(false);
        });
    }

    private static void hulk() {
        then(10, () -> {
            undress();
            stage(120.5, 90, 0);
            film(115.4, -58.0, 3.4, 120.5, -58.4, 0.5, 60);
            onServer(player -> Hangar.of(player).exposeToGamma());
        });
        then(30, () -> onServer(player -> com.legacyheroes.hero.Heroes.HULK.dressUp(player)));
        photo(14, "60_trasformazione");
        photo(14, "61_trasformazione");
        photo(13, "62_trasformazione");
        photo(10, "63_trasformazione");
        photo(35, "64_hulk");
        then(1, () -> {
            commands(husk(114.5, 0.5), husk(115.5, 3.5));
            film(118.5, -56.6, 8.0, 117.5, -58.6, 0.5, 70);
            hold(ModKeys.AIM, true);
            hold(MINECRAFT.options.keyUse, true);
        });
        then(20, () -> hold(MINECRAFT.options.keyUse, false));
        photo(5, "65_battito");
        then(20, () -> {
            hold(ModKeys.AIM, false);
            press(AbilityKey.Z);
        });
        photo(5, "66_spacca");
        photo(6, "67_spacca");
        then(20, () -> {
            press(AbilityKey.X);
            film(120.0, -57.0, 8.0, 115.0, -57.5, 0.5, 75);
        });
        photo(9, "68_masso");
        then(20, () -> {
            press(AbilityKey.N);
            film(110.5, -55.0, 8.0, 120.5, -58.0, 0.5, 70);
        });
        photo(8, "69_worldbreaker");
        then(20, () -> onServer(player -> SuitCommands.onSuitKey(player)));
        then(60, () -> { });
    }

    private static void thor() {
        then(2, () -> {
            commands("time set 13000");
            stage(140.5, 90, 0);
            dressThor("mjolnir");
            commands(husk(132.5, 0.5), husk(130.5, 3.5));
            film(138.5, -57.8, 5.5, 136.5, -58.8, 0.5, 70);
        });
        then(30, () -> {
            hold(ModKeys.AIM, true);
            hold(MINECRAFT.options.keyAttack, true);
        });
        photo(16, "70_thor_carica");
        then(1, () -> hold(MINECRAFT.options.keyAttack, false));
        photo(3, "71_saetta");
        then(15, () -> hold(MINECRAFT.options.keyUse, true));
        then(12, () -> hold(MINECRAFT.options.keyUse, false));
        photo(3, "72_fulmine");
        then(10, () -> {
            hold(ModKeys.AIM, false);
            ownEyes(CameraType.FIRST_PERSON, false, 70);
        });
        photo(20, "73_barra_poteri");
    }

    private static void openTab(CreativeModeTab tab, float scroll) {
        CreativeModeInventoryScreen screen = new CreativeModeInventoryScreen(MINECRAFT.player, MINECRAFT.level.enabledFeatures(), true);
        MINECRAFT.setScreen(screen);
        for (var method : CreativeModeInventoryScreen.class.getDeclaredMethods()) {
            // Il nome cambia fra sviluppo e produzione: si riconosce dalla firma
            if (method.getReturnType() == void.class && method.getParameterCount() == 1 && method.getParameterTypes()[0] == CreativeModeTab.class) {
                method.setAccessible(true);
                try {
                    method.invoke(screen, tab);
                } catch (ReflectiveOperationException exception) {
                    throw new IllegalStateException(exception);
                }
            }
        }
        screen.getMenu().scrollTo(scroll);
    }

    private static void creativeTabs() {
        then(2, () -> {
            undress();
            commands("time set 4000", "clear @p");
            openTab(ModCreativeTabs.MAIN.get(), 0.0F);
        });
        photo(20, "74_scheda_oggetti");
        then(1, () -> openTab(ModCreativeTabs.ARMORS.get(), 0.0F));
        photo(20, "75_scheda_armature");
        then(1, () -> openTab(ModCreativeTabs.ARMORS.get(), 1.0F));
        photo(20, "76_scheda_armature");
        then(1, () -> MINECRAFT.setScreen(null));
    }

    private static void parade() {
        then(5, () -> {
            undress();
            ownEyes(CameraType.FIRST_PERSON, true, 60);
            commands("kill @e[type=!player]", "fill 190 -60 14 218 -59 14 smooth_quartz", "fill 190 -60 16 218 -57 16 smooth_quartz", "gamemode spectator @p",
                    "execute in minecraft:overworld run tp @p 204.5 -58.4 -0.5 0 -1");
            List<Mark> marks = List.copyOf(Marks.all());
            for (int i = 0; i < marks.size(); i++) {
                int row = i / 17;
                double x = 217.0 - (i % 17) * 1.56;
                commands(stand(x, -60 + row * 2, 12.5 + row * 2, 180, marks.get(i).number()));
            }
        });
        photo(80, "77_tutte_le_mark");
    }
}
