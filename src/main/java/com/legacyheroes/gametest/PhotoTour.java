package com.legacyheroes.gametest;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.block.SuitCaseBlockEntity;
import com.legacyheroes.block.SuitGantryBlockEntity;
import com.legacyheroes.client.ModKeys;
import com.legacyheroes.client.SpellCombo;
import com.legacyheroes.client.screen.ArmoryScreen;
import com.legacyheroes.client.screen.SpellWheelScreen;
import com.legacyheroes.hero.AbilityKey;
import com.legacyheroes.hero.BifrostTravel;
import com.legacyheroes.hero.Profile;
import com.legacyheroes.hero.Reactor;
import com.legacyheroes.hero.Spell;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
import org.lwjgl.glfw.GLFW;

/** Giro fotografico automatico: gradlew runClient -Pfoto. Immagini in run-photo/screenshots. Escluso dal jar finale. */
@Mod.EventBusSubscriber(modid = LegacyHeroes.MOD_ID, value = Dist.CLIENT)
public final class PhotoTour {
    private static final boolean ENABLED = System.getProperty("legacyheroes.photo") != null;
    private static final BlockPos FABRICATOR = new BlockPos(2, -60, 4);
    private static final Queue<Step> STEPS = new ArrayDeque<>();
    private static final Minecraft MINECRAFT = Minecraft.getInstance();
    private static boolean started;
    private static int wait;

    private record Step(int delay, BooleanSupplier ready, Runnable action) {
    }

    /** Cinepresa libera: un supporto per armature che esiste solo sul client. */
    private static ArmorStand cameraman;
    private static boolean filming;
    private static Vec3 followOffset;
    private static Vec3 followTarget;

    private PhotoTour() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ENABLED) {
            return;
        }
        if (event.phase == TickEvent.Phase.START) {
            // Durante il tick il giocatore dev'essere quello inquadrato, altrimenti non si muove; la cinepresa serve solo a disegnare
            if (MINECRAFT.player != null && MINECRAFT.getCameraEntity() == cameraman && cameraman != null) {
                filming = true;
                MINECRAFT.setCameraEntity(MINECRAFT.player);
            }
            return;
        }
        if (filming) {
            filming = false;
            MINECRAFT.setCameraEntity(cameraman);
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
        onServer(player -> com.legacyheroes.hero.Profile.of(player).setValor(100));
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

    /** Le scene disponibili: gradlew runClient -Pfoto=armatura,hulk ne scatta solo alcune. */
    private static void plan() {
        Map<String, Runnable> scenes = new LinkedHashMap<>();
        scenes.put("piattaforma", PhotoTour::workshop);
        scenes.put("teche", PhotoTour::displayCases);
        scenes.put("armatura", PhotoTour::suitArrival);
        scenes.put("iron_man", PhotoTour::ironMan);
        scenes.put("pezzi", PhotoTour::partialSuit);
        scenes.put("atterraggi", PhotoTour::landings);
        scenes.put("spider_man", PhotoTour::spiderMan);
        scenes.put("strange", PhotoTour::doctorStrange);
        scenes.put("portali", PhotoTour::portals);
        scenes.put("incantesimi", PhotoTour::spells);
        scenes.put("hulk", PhotoTour::hulk);
        scenes.put("salto", PhotoTour::hulkJump);
        scenes.put("thor", PhotoTour::thor);
        scenes.put("schianto", PhotoTour::skySlam);
        scenes.put("unibeam", PhotoTour::unibeam);
        scenes.put("acqua", PhotoTour::overWater);
        scenes.put("scalata", PhotoTour::climbing);
        scenes.put("martello", PhotoTour::worthy);
        scenes.put("spazio", PhotoTour::space);
        scenes.put("crepe", PhotoTour::hardLandings);
        scenes.put("schede", PhotoTour::creativeTabs);
        scenes.put("parata", PhotoTour::parade);
        scenes.put("ritratti", PhotoTour::portraits);
        List<String> wanted = List.of(System.getProperty("legacyheroes.photo").split(","));
        prepare();
        scenes.forEach((name, scene) -> {
            if (wanted.contains("tutto") || wanted.contains(name)) {
                scene.run();
            }
        });
        then(5, MINECRAFT::stop);
    }

    private static void prepare() {
        then(60, () -> {
            commands("gamerule sendCommandFeedback false", "gamerule announceAdvancements false", "gamerule doMobSpawning false",
                    "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "time set 4000", "kill @e[type=!player]",
                    "tp @p 0.5 -60 0.5 0 5", "recipe take @p *");
            onServer(player -> {
                Hangar.Bay bay = Hangar.of(player);
                bay.installImplants();
                Profile.of(player).setReactor(Reactor.PALLADIUM);
                Profile.broadcast(player);
                for (Mark mark : Marks.all()) {
                    if (mark.number() > 1 && mark.number() <= 49 && !mark.assembly().isPortable()) {
                        bay.store(mark, SuitPieces.createNew(mark), player.level().getGameTime());
                    }
                }
            });
        });
    }

    /** L'armatura che arriva intera: esce dalla teca, decolla, si posa davanti, si apre e avvolge il pilota. */
    private static void suitArrival() {
        then(2, () -> {
            undress();
            commands("kill @e[type=!player]", "tp @p 300.5 -60 0.5 0 0");
            onServer(player -> {
                BlockPos pos = new BlockPos(300, -60, 13);
                var state = ModBlocks.SUIT_CASE.get().defaultBlockState();
                player.level().setBlockAndUpdate(pos, state);
                state.getBlock().setPlacedBy(player.level(), pos, state, player, ItemStack.EMPTY);
                ((SuitCaseBlockEntity) player.level().getBlockEntity(pos)).assign(player, Marks.get(17));
            });
            film(303.2, -58.4, 9.4, 300.5, -58.9, 12.8, 60);
        });
        photo(45, "a01_reattore_e_teca");
        then(1, () -> onServer(player -> SuitCommands.wear(player, Marks.get(17))));
        photo(8, "a02_vetro");
        photo(8, "a03_esce");
        then(1, () -> film(307.0, -57.0, 6.0, 300.5, -58.0, 8.0, 65));
        photo(8, "a04_decollo");
        photo(7, "a05_volo");
        photo(6, "a06_volo");
        then(1, () -> film(302.3, -57.6, -1.9, 300.5, -59.0, 1.1, 55));
        for (int i = 0; i < 10; i++) {
            photo(4, String.format("a%02d_si_apre", 7 + i));
        }
        photo(40, "a17_indossata");
        then(1, () -> check(SuitPieces.completeMark(MINECRAFT.player) == Marks.get(17), "la Mark XVII avvolge il pilota"));
        then(1, () -> press(AbilityKey.B));
        for (int i = 0; i < 5; i++) {
            photo(5, String.format("a%02d_uscita", 18 + i));
        }
        then(25, () -> film(304.5, -58.0, 8.4, 300.5, -58.9, 12.4, 60));
        for (int i = 0; i < 6; i++) {
            photo(9, String.format("a%02d_rientro", 23 + i));
        }
        // In caduta: deve raggiungerlo prima di terra
        then(40, () -> {
            onServer(player -> check(Hangar.of(player).hasSuit(17), "la Mark XVII torna nella teca"));
            commands("tp @p 300.5 60 0.5 0 0", "gamemode survival @p");
        });
        then(8, () -> onServer(player -> SuitCommands.wear(player, Marks.get(42))));
        // Con la cinepresa libera il server non riceve la posizione: qui serve la visuale vera
        then(1, () -> ownEyes(CameraType.THIRD_PERSON_FRONT, true, 80));
        photo(14, "a29_caduta");
        photo(10, "a30_caduta");
        when(() -> MINECRAFT.player.onGround(), () -> { });
        photo(6, "a31_atterrato");
        then(1, () -> {
            check(SuitPieces.completeMark(MINECRAFT.player) == Marks.get(42) && MINECRAFT.player.isAlive(), "la Mark XLII arriva in tempo durante la caduta");
            commands("gamemode creative @p");
        });
    }

    private static void filmFollowingLater(Vec3 offset, Vec3 target) {
        then(1, () -> filmFollowing(offset, target, 65));
    }

    private static void platform(ServerPlayer player, BlockPos center) {
        var gantry = ModBlocks.SUIT_GANTRY.get();
        player.level().setBlockAndUpdate(center, gantry.defaultBlockState());
        gantry.setPlacedBy(player.level(), center, gantry.defaultBlockState(), player, ItemStack.EMPTY);
    }

    private static void workshop() {
        then(60, () -> {
            commands("setblock 8 -60 12 legacyheroes:suit_fabricator{Energy:900000,DisplayedMark:43}",
                    "setblock 10 -60 12 legacyheroes:arc_reactor[lit=true]"
                            + "{Fuel:{Size:1,Items:[{Slot:0,id:\"legacyheroes:palladium_ingot\",Count:12b}]},Energy:900000}");
            onServer(player -> {
                for (int i = 0; i < 4; i++) {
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
        then(15, () -> onServer(player -> com.legacyheroes.hero.Heroes.SPIDER_MAN.dressUp(player)));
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
        then(3, () -> hold(MINECRAFT.options.keyUse, true));
        photo(9, "45_dondolio");
        photo(9, "46_dondolio");
        then(1, () -> hold(MINECRAFT.options.keyUse, false));
    }

    private static void doctorStrange() {
        then(30, () -> {
            stage(80.5, 90, 0);
            commands("time set 12700");
            costume("doctor_strange");
            film(77.4, -58.4, 2.6, 80.5, -58.8, 0.5, 60);
        });
        then(15, () -> onServer(player -> com.legacyheroes.hero.Heroes.DOCTOR_STRANGE.dressUp(player)));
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

    private static void typeKey(KeyMapping mapping) {
        MINECRAFT.keyboardHandler.keyPress(MINECRAFT.getWindow().getWindow(), mapping.getKey().getValue(), 0, GLFW.GLFW_PRESS, 0);
        MINECRAFT.keyboardHandler.keyPress(MINECRAFT.getWindow().getWindow(), mapping.getKey().getValue(), 0, GLFW.GLFW_RELEASE, 0);
    }

    private static void pointAt(double x, double y) {
        GLFW.glfwSetCursorPos(MINECRAFT.getWindow().getWindow(), MINECRAFT.getWindow().getScreenWidth() * x, MINECRAFT.getWindow().getScreenHeight() * y);
    }

    private static void strangeAt(double x, int yaw, int time) {
        then(20, () -> {
            stage(x, yaw, 0);
            commands("time set " + time);
            costume("doctor_strange");
        });
        then(15, () -> onServer(player -> com.legacyheroes.hero.Heroes.DOCTOR_STRANGE.dressUp(player)));
        then(30, () -> { });
    }

    private static void openPortalTo(String dimension, double x, double z) {
        ModNetwork.CHANNEL.sendToServer(new com.legacyheroes.network.BifrostTravelPacket(new net.minecraft.resources.ResourceLocation(dimension), x, 0.0, z, true));
    }

    /** L'altra parte vista attraverso il portale, la schermata delle mete e il lancio contro un bersaglio. */
    private static void portals() {
        strangeAt(80.5, 90, 6000);
        then(1, () -> commands("forceload add 180 180 220 220", "fill 190 -60 192 197 -56 199 oak_planks hollow", "fill 189 -55 191 198 -55 200 dark_oak_slab",
                "fill 193 -60 199 194 -59 199 air", "setblock 191 -58 199 glass_pane", "setblock 196 -58 199 glass_pane", "fill 203 -60 192 203 -56 192 oak_log",
                "fill 201 -57 190 205 -55 194 oak_leaves keep", "fill 199 -61 204 206 -61 209 water", "setblock 198 -60 203 lantern"));
        then(20, () -> commands("summon villager 197.5 -60 203.5", "summon cow 200.5 -60 202.5", "summon iron_golem 193.5 -60 205.5 {PersistenceRequired:1b}", "summon sheep 203.5 -60 201.5",
                "summon armor_stand 200.5 -60 199.5 {ShowArms:1b}"));
        then(10, () -> {
            ownEyes(CameraType.FIRST_PERSON, false, 70);
            press(AbilityKey.V);
        });
        photo(20, "p01_schermata");
        then(1, () -> {
            onServer(player -> {
                for (String name : new String[]{"Santuario", "Kamar-Taj", "Torre Stark", "Asgard"}) {
                    BifrostTravel.editPlace(player, name, false);
                }
            });
            pointAt(0.5, 0.52);
        });
        photo(20, "p02_schermata");
        then(1, () -> {
            MINECRAFT.setScreen(null);
            openPortalTo("overworld", 208.5, 201.5);
        });
        // L'uscita guarda verso la casa: chi sta davanti al portale vede il giardino
        photo(30, "p03_attraverso");
        photo(12, "p04_attraverso");
        then(1, () -> film(82.5, -58.2, 2.6, 77.9, -58.7, 0.5, 65));
        photo(6, "p05_di_lato");
        then(1, () -> press(AbilityKey.V));
        photo(8, "p06_si_chiude");
        then(20, () -> {
            onServer(player -> check(!com.legacyheroes.entity.PortalEntity.hasOpen(player), "V richiude il portale"));
            ownEyes(CameraType.FIRST_PERSON, false, 70);
            openPortalTo("the_nether", 0.5, 0.5);
        });
        photo(50, "p07_nether");
        then(1, () -> press(AbilityKey.V));
        then(30, () -> {
            openPortalTo("overworld", 208.5, 201.5);
            commands("summon husk 68.5 -60 0.5 {Silent:1b,NoAI:1b,PersistenceRequired:1b}", "summon creeper 70.5 -60 5.5 {NoAI:1b,PersistenceRequired:1b}", "summon zombie 69.5 -60 -4.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b}");
        });
        then(20, () -> hold(MINECRAFT.options.keyShift, true));
        photo(14, "p08_bersaglio");
        then(1, () -> check(com.legacyheroes.client.PortalAim.target() != null, "con Maiusc si evidenzia un bersaglio"));
        then(1, () -> typeKey(ModKeys.ABILITIES.get(AbilityKey.V)));
        photo(7, "p09_lanciato");
        photo(5, "p10_lanciato");
        then(20, () -> {
            hold(MINECRAFT.options.keyShift, false);
            check(MINECRAFT.level.getEntitiesOfClass(Husk.class, MINECRAFT.player.getBoundingBox().inflate(30.0)).size() < 1, "il bersaglio è stato spedito via");
        });
        photo(1, "p11_spedito");
        then(40, () -> onServer(player -> com.legacyheroes.entity.PortalEntity.close(player)));
    }

    private static void castSpell(Spell spell) {
        ModNetwork.CHANNEL.sendToServer(new com.legacyheroes.network.CastSpellPacket(spell, spell.combination()));
    }

    private static void spells() {
        strangeAt(80.5, 90, 13200);
        then(1, () -> {
            ownEyes(CameraType.FIRST_PERSON, false, 70);
            commands(husk(70.5, 0.5), husk(71.5, 4.5), husk(72.5, -3.5));
            // Senza un dito vero sul tasto la ruota si chiuderebbe subito
            MINECRAFT.setScreen(new SpellWheelScreen() {
                @Override
                protected boolean isKeyHeld() {
                    return true;
                }
            });
            pointAt(0.62, 0.5);
        });
        photo(20, "m01_ruota");
        then(1, () -> {
            MINECRAFT.setScreen(null);
            SpellCombo.begin(Spell.BUTTERFLIES);
        });
        then(8, () -> typeKey(MINECRAFT.options.keyLeft));
        then(4, () -> typeKey(MINECRAFT.options.keyDown));
        then(4, () -> typeKey(MINECRAFT.options.keyDown));
        photo(3, "m02_combinazione");
        then(4, () -> typeKey(MINECRAFT.options.keyRight));
        then(4, () -> typeKey(MINECRAFT.options.keyUp));
        photo(6, "m03_riuscito");
        then(1, () -> film(76.0, -57.4, 6.0, 76.5, -58.4, 0.5, 75));
        photo(24, "m04_farfalle");
        then(20, () -> {
            ownEyes(CameraType.FIRST_PERSON, false, 70);
            SpellCombo.begin(Spell.MIRROR);
        });
        then(5, () -> typeKey(MINECRAFT.options.keyDown));
        then(5, () -> typeKey(MINECRAFT.options.keyUp));
        photo(4, "m05_sbagliato");
        then(20, () -> {
            film(76.0, -57.0, 6.0, 77.5, -58.6, 0.5, 75);
            castSpell(Spell.FLAME_WHIPS);
        });
        photo(18, "m06_fruste");
        photo(12, "m07_fruste");
        then(60, () -> castSpell(Spell.WATOOMB));
        photo(14, "m08_vento");
        photo(14, "m09_vento");
        then(50, () -> {
            commands("kill @e[type=husk]", husk(70.5, 0.5), husk(71.5, 4.5));
            film(80.0, -53.0, 14.0, 72.0, -54.0, 0.5, 80);
            castSpell(Spell.FALTINE);
        });
        photo(26, "m10_faltine");
        photo(14, "m11_faltine");
        then(50, () -> {
            film(77.0, -58.0, 3.2, 80.5, -58.8, 0.5, 65);
            castSpell(Spell.MIRROR);
        });
        photo(18, "m12_specchio");
        then(20, () -> {
            commands(husk(68.5, 0.5));
            film(78.5, -57.4, 6.5, 75.0, -58.6, 0.5, 75);
            castSpell(Spell.BALTHAKK);
        });
        photo(5, "m13_balthakk");
        then(30, () -> {
            film(72.0, -54.4, 8.5, 80.5, -58.8, 0.5, 65);
            press(AbilityKey.C);
        });
        photo(4, "m14_ikonn");
        photo(20, "m15_ikonn");
        then(1, () -> hold(ModKeys.AIM, true));
        then(1, () -> hold(MINECRAFT.options.keyUse, true));
        photo(24, "m16_ikonn_carica");
        then(1, () -> hold(MINECRAFT.options.keyUse, false));
        photo(3, "m17_ikonn_attacca");
        then(20, () -> hold(ModKeys.AIM, false));
    }

    private static void hulkJump() {
        then(10, () -> {
            undress();
            stage(120.5, 90, 0);
            onServer(player -> Hangar.of(player).exposeToGamma());
        });
        then(30, () -> onServer(player -> com.legacyheroes.hero.Heroes.HULK.dressUp(player)));
        then(80, () -> {
            MINECRAFT.options.keyUp.setDown(true);
            filmFollowing(new Vec3(-1.5, 1.6, 6.5), new Vec3(0.0, 1.4, 0.0), 60);
        });
        for (int i = 0; i < 6; i++) {
            photo(4, "h0" + (1 + i) + "_camminata");
        }
        then(1, () -> MINECRAFT.options.keySprint.setDown(true));
        for (int i = 0; i < 4; i++) {
            photo(4, "h0" + (7 + i) + "_corsa");
        }
        then(1, () -> {
            ownEyes(CameraType.THIRD_PERSON_BACK, false, 70);
            MINECRAFT.options.keyJump.setDown(true);
        });
        photo(22, "h11_barra_salto");
        then(12, () -> MINECRAFT.options.keyJump.setDown(false));
        photo(6, "h12_salto");
        photo(10, "h13_salto");
        then(1, () -> {
            MINECRAFT.options.keyUp.setDown(false);
            MINECRAFT.options.keySprint.setDown(false);
        });
        when(() -> MINECRAFT.player.onGround(), () -> { });
        photo(3, "h14_atterra");
        then(20, () -> {
            stage(120.5, 90, 0);
            commands(husk(117.6, 0.5));
            film(118.0, -57.0, 8.0, 119.5, -58.0, 0.5, 65);
        });
        then(20, () -> press(AbilityKey.C));
        for (int i = 0; i < 5; i++) {
            photo(4, "h" + (15 + i) + "_dio_gracile");
        }
        then(40, () -> onServer(player -> SuitCommands.onCostumeKey(player)));
        then(60, () -> { });
    }

    private static void skySlam() {
        then(2, () -> {
            commands("time set 13800");
            stage(140.5, 90, 0);
            dressThor("mjolnir");
            commands("item replace entity @p weapon.offhand with legacyheroes:stormbreaker", husk(132.5, 0.5), husk(130.5, 5.5), husk(134.5, -6.5));
            film(134.0, -58.0, 5.0, 139.5, -58.6, 0.5, 60);
        });
        then(30, () -> hold(ModKeys.AIM, true));
        then(2, () -> hold(MINECRAFT.options.keyUse, true));
        photo(26, "t01_carica_due_armi");
        then(1, () -> hold(MINECRAFT.options.keyUse, false));
        photo(3, "t02_colpo");
        then(20, () -> {
            hold(ModKeys.AIM, false);
            ownEyes(CameraType.THIRD_PERSON_BACK, true, 80);
            press(AbilityKey.Z);
        });
        photo(14, "t03_sale");
        photo(14, "t04_fulmini");
        photo(12, "t05_fulmini");
        then(8, () -> film(146.0, -54.0, 12.0, 137.0, -59.0, 0.5, 80));
        for (int i = 0; i < 5; i++) {
            photo(3, "t0" + (6 + i) + "_onda");
        }
        then(40, () -> {
            commands("item replace entity @p weapon.offhand with air", "tp @p 140.5 -54 0.5 90 0");
            fly(true);
            filmFollowing(new Vec3(-3.4, 1.0, 2.0), new Vec3(0.0, 1.2, 0.0), 60);
        });
        photo(24, "t12_martello_gira");
        photo(3, "t13_martello_gira");
        then(1, () -> fly(false));
    }

    private static void unibeam() {
        then(20, () -> {
            stage(40.5, 90, 0);
            commands("time set 13200", husk(28.5, 0.5));
            wear(50, 1.0F);
            film(36.0, -58.0, 3.4, 40.0, -58.7, 0.5, 60);
        });
        then(30, () -> hold(ModKeys.ABILITIES.get(AbilityKey.C), true));
        photo(14, "u01_carica");
        photo(26, "u02_carica");
        photo(26, "u03_carica");
        then(1, () -> hold(ModKeys.ABILITIES.get(AbilityKey.C), false));
        photo(5, "u04_raggio");
        then(1, () -> film(42.5, -56.5, 7.0, 34.0, -58.8, 0.5, 75));
        photo(8, "u05_raggio");
        photo(20, "u06_raggio");
        then(60, () -> {
            wear(3, 1.0F);
            film(36.6, -58.2, 2.6, 40.0, -58.6, 0.5, 60);
        });
        then(20, () -> hold(ModKeys.AIM, true));
        then(2, () -> hold(MINECRAFT.options.keyUse, true));
        photo(24, "u07_palmi");
        then(1, () -> {
            hold(MINECRAFT.options.keyUse, false);
            hold(ModKeys.AIM, false);
        });
        then(10, () -> { });
    }

    private static void overWater() {
        then(20, () -> {
            commands("time set 5000", "kill @e[type=!player]", "forceload add 150 -20 270 20");
            wear(3, 1.0F);
        });
        then(20, () -> {
            commands("fill 150 -61 -20 270 -61 20 water", "tp @p 260.5 -59 0.5 90 0");
            fly(true);
        });
        then(25, () -> {
            commands("tp @p 260.5 -59.4 0.5 90 0");
            fly(true);
        });
        then(4, () -> {
            fly(true);
            MINECRAFT.options.keyUp.setDown(true);
            MINECRAFT.options.keySprint.setDown(true);
            filmFollowing(new Vec3(-5.0, 2.6, 5.0), new Vec3(3.0, 0.0, 0.0), 75);
        });
        photo(16, "w01_acqua");
        photo(8, "w02_acqua");
        then(1, () -> {
            MINECRAFT.options.keyUp.setDown(false);
            MINECRAFT.options.keySprint.setDown(false);
            fly(false);
        });
    }

    private static void visit(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> world, double x, double y, double z) {
        onServer(player -> {
            var level = player.server.getLevel(world);
            com.legacyheroes.hero.SpaceTravel.prepare(level);
            player.teleportTo(level, x, y, z, 180.0F, 0.0F);
        });
    }

    private static void space() {
        then(10, () -> {
            undress();
            commands("time set 5000");
            dressThor("mjolnir");
        });
        then(20, () -> {
            MINECRAFT.options.renderDistance().set(12);
            visit(com.legacyheroes.hero.SpaceTravel.ORBIT, 0.5, 119.0, 0.5);
        });
        then(100, () -> film(-30.0, 150.0, 70.0, 10.0, 130.0, -20.0, 80));
        photo(80, "s01_orbita");
        then(1, () -> film(4.0, 126.0, -35.0, 6.0, 140.0, -92.0, 70));
        photo(60, "s02_stella");
        then(1, () -> film(35.0, 142.0, 30.0, 84.0, 132.0, 10.0, 70));
        photo(60, "s03_vetria_da_fuori");
        then(1, () -> visit(com.legacyheroes.hero.SpaceTravel.VETRIA, 0.5, 72.0, 8.5));
        then(100, () -> film(20.0, 88.0, 30.0, -6.0, 68.0, -6.0, 75));
        photo(60, "s04_vetria");
        then(1, () -> visit(com.legacyheroes.hero.SpaceTravel.FERRALTO, 0.5, 72.0, 8.5));
        then(100, () -> film(-14.0, 86.0, 30.0, 6.0, 66.0, 0.0, 75));
        photo(60, "s05_ferralto");
        then(1, () -> visit(com.legacyheroes.hero.SpaceTravel.FORGE, 1.5, 65.0, -1.5));
        then(80, () -> film(9.0, 73.0, 9.0, 0.0, 67.0, -8.0, 70));
        photo(40, "s06_officina");
        then(1, () -> onServer(player -> {
            player.getInventory().add(new ItemStack(com.legacyheroes.registry.ModItems.URU_INGOT.get(), 9));
            com.legacyheroes.hero.ForgeScene.ask(player, com.legacyheroes.hero.ForgeScene.HALL);
        }));
        then(1, () -> film(5.5, 68.5, 1.5, 0.5, 67.0, -9.0, 75));
        photo(75, "s07_paratie");
        photo(40, "s08_luce");
        then(1, () -> film(4.0, 67.0, -2.0, 0.5, 66.5, -8.0, 60));
        photo(20, "s09_forgia");
        then(60, () -> film(4.5, 67.2, -5.5, 0.4, 66.2, -4.5, 65));
        photo(18, "s10_sale");
        photo(14, "s11_sale");
        photo(12, "s12_vola_alla_mano");
        photo(25, "s13_stormbreaker");
        then(1, () -> check(MINECRAFT.player.getInventory().contains(new ItemStack(com.legacyheroes.registry.ModItems.STORMBREAKER.get())), "la forgia consegna Stormbreaker"));
        then(1, () -> commands("execute in minecraft:overworld run tp @p 0.5 -60 0.5"));
        then(60, () -> { });
    }

    private static void worthy() {
        then(10, () -> {
            undress();
            commands("kill @e[type=!player]", "time set 13000", "weather thunder", "tp @p 160.5 -60 0.5 90 0");
            onServer(player -> com.legacyheroes.entity.MjolnirEntity.plant(player.serverLevel(), new Vec3(156.5, -30.0, 0.5),
                    new ItemStack(com.legacyheroes.registry.ModItems.MJOLNIR.get()), true));
            film(162.0, -57.0, 6.0, 156.5, -58.0, 0.5, 70);
        });
        photo(10, "d01_cade");
        photo(10, "d02_impatto");
        photo(20, "d03_a_terra");
        then(1, () -> film(157.6, -59.0, 1.6, 156.5, -59.7, 0.5, 60));
        photo(10, "d04_capovolto");
        then(1, () -> {
            commands("tp @p 157.8 -60 0.5 90 20");
            onServer(player -> com.legacyheroes.hero.Worthiness.award(player, 100));
        });
        then(10, () -> onServer(player -> player.level().getEntitiesOfClass(com.legacyheroes.entity.MjolnirEntity.class, player.getBoundingBox().inflate(6.0))
                .forEach(hammer -> hammer.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND))));
        then(1, () -> film(160.5, -58.0, 3.6, 157.8, -58.6, 0.5, 60));
        photo(6, "d05_degno");
        photo(20, "d06_thor");
        then(1, () -> commands("weather clear"));
    }

    private static void climbing() {
        then(10, () -> {
            stage(62.5, 90, 0);
            commands("time set 5000", "fill 56 -60 -4 58 -30 4 stone_bricks");
            costume("spider_man");
        });
        then(15, () -> onServer(player -> com.legacyheroes.hero.Heroes.SPIDER_MAN.dressUp(player)));
        then(30, () -> {
            MINECRAFT.options.keyUp.setDown(true);
            filmFollowing(new Vec3(3.0, 1.4, 3.2), new Vec3(0.0, 0.9, 0.0), 55);
        });
        then(18, () -> MINECRAFT.player.jumpFromGround());
        for (int i = 0; i < 5; i++) {
            photo(i == 0 ? 10 : 4, "c0" + (1 + i) + "_scalata");
        }
        then(1, () -> MINECRAFT.options.keyUp.setDown(false));
        then(1, () -> hold(ModKeys.AIM, true));
        then(1, () -> hold(MINECRAFT.options.keyUse, true));
        photo(14, "c06_carica");
        then(1, () -> {
            hold(MINECRAFT.options.keyUse, false);
            hold(ModKeys.AIM, false);
        });
        then(20, () -> { });
    }

    private static void hardLanding(String name, double x) {
        then(30, () -> {
            commands("kill @e[type=!player]", "tp @p " + x + " -20 0.5 90 0", husk(x - 3.0, 2.5), husk(x + 2.0, -3.5));
            fly(false);
            film(x - 5.0, -56.0, 6.0, x, -59.6, 0.5, 65);
        });
        when(() -> MINECRAFT.player.onGround(), () -> { });
        photo(3, "r_" + name + "_1");
        photo(6, "r_" + name + "_2");
        photo(20, "r_" + name + "_3");
    }

    private static void hardLandings() {
        then(10, () -> {
            commands("time set 5000");
            stage(20.5, 90, 0);
            wear(3, 1.0F);
        });
        hardLanding("iron_man", 20.5);
        then(30, () -> dressThor("mjolnir"));
        hardLanding("thor", 0.5);
        then(30, () -> costume("doctor_strange"));
        then(10, () -> onServer(player -> com.legacyheroes.hero.Heroes.DOCTOR_STRANGE.dressUp(player)));
        hardLanding("strange", -20.5);
    }

    private static void hulk() {
        then(10, () -> {
            undress();
            stage(120.5, 90, 0);
            film(115.4, -58.0, 3.4, 120.5, -58.4, 0.5, 60);
            onServer(player -> {
                Hangar.of(player).exposeToGamma();
                Profile.of(player).setReactor(Reactor.NONE);
                Profile.broadcast(player);
            });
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
        then(20, () -> onServer(player -> SuitCommands.onCostumeKey(player)));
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

    private static void portraits() {
        then(5, () -> {
            undress();
            commands("kill @e[type=!player]", "time set 3000", "tp @p 0.5 -60 -30.5 0 0");
            int[] numbers = {2, 3, 7, 46, 50, 85};
            for (int i = 0; i < numbers.length; i++) {
                commands(stand(4.5 - i * 1.7, -60, -24.5, 180 + (i % 2 == 0 ? 25 : -25), numbers[i]));
            }
            film(3.6, -58.6, -28.0, 3.6, -58.9, -24.5, 50);
        });
        photo(60, "q1");
        then(1, () -> film(0.2, -58.6, -28.0, 0.2, -58.9, -24.5, 50));
        photo(5, "q2");
        then(1, () -> film(-3.2, -58.6, -28.0, -3.2, -58.9, -24.5, 50));
        photo(5, "q3");
        then(1, () -> film(0.2, -58.4, -21.6, 0.2, -58.9, -24.5, 60));
        photo(5, "q4_retro");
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
