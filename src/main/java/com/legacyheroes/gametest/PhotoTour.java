package com.legacyheroes.gametest;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.screen.ArmoryScreen;
import com.legacyheroes.hero.AbilityKey;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.network.AbilityPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.suit.Hangar;
import com.legacyheroes.suit.SuitCommands;
import com.legacyheroes.suit.SuitPieces;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.decoration.ArmorStand;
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
        then(60, () -> {
            commands("gamerule sendCommandFeedback false", "gamerule announceAdvancements false", "gamerule doMobSpawning false",
                    "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "time set 4000", "kill @e[type=!player]",
                    "tp @p 0.5 -60 0.5 0 5", "setblock 5 -60 8 legacyheroes:suit_fabricator{Energy:900000,DisplayedMark:43}",
                    "setblock 7 -60 8 legacyheroes:arc_reactor[lit=true]"
                            + "{Fuel:{Size:1,Items:[{Slot:0,id:\"legacyheroes:palladium_ingot\",Count:12b}]},Energy:900000}", "recipe take @p *");
            onServer(player -> {
                var gantry = com.legacyheroes.registry.ModBlocks.SUIT_GANTRY.get();
                BlockPos center = new BlockPos(0, -60, 8);
                player.level().setBlockAndUpdate(center, gantry.defaultBlockState());
                gantry.setPlacedBy(player.level(), center, gantry.defaultBlockState(), player, net.minecraft.world.item.ItemStack.EMPTY);
                Hangar.Bay bay = Hangar.of(player);
                bay.installImplants();
                for (Mark mark : Marks.all()) {
                    if (mark.number() > 1 && mark.number() <= 44 && !mark.assembly().isPortable()) {
                        bay.store(mark, SuitPieces.createNew(mark), player.level().getGameTime());
                    }
                }
            });
            film(3.5, -57.2, 2.5, 3.8, -59.3, 8.5, 60);
        });
        photo(60, "01_macchinari");

        // Vestizione sulla piattaforma, dalla scansione all'ultimo pezzo
        then(5, () -> commands("tp @p 0.5 -59.75 8.5 180 0"));
        then(10, () -> {
            onServer(player -> SuitCommands.wear(player, Marks.get(3)));
            film(2.6, -57.6, 4.6, 0.5, -58.8, 8.5, 60);
        });
        for (int[] shot : new int[][]{{26, 2}, {26, 3}, {27, 4}, {25, 5}, {24, 6}, {50, 7}}) {
            then(1, () -> camera(CameraType.FIRST_PERSON, true, 60));
            photo(shot[0], "0" + shot[1] + "_piattaforma");
        }

        // Il fabbricatore stampa una Mark
        then(2, () -> {
            onServer(player -> ((com.legacyheroes.block.SuitFabricatorBlockEntity) player.level().getBlockEntity(new BlockPos(5, -60, 8)))
                    .showConstruction(46));
            film(4.0, -58.0, 5.6, 5.9, -58.6, 8.5, 55);
        });
        photo(55, "08_fabbricatore");

        // Richiamo con gli impianti, lontano dalla piattaforma
        then(2, () -> {
            undress();
            commands("tp @p 40.5 -60 0.5 0 0");
            film(43.2, -58.0, 5.4, 40.5, -58.7, 0.5, 70);
        });
        then(30, () -> onServer(player -> SuitCommands.wear(player, Marks.get(43))));
        photo(15, "09_richiamo");
        photo(12, "10_richiamo");
        photo(14, "11_richiamo");
        photo(40, "12_mark_43");

        // Naniti
        then(2, () -> {
            undress();
            commands("give @p legacyheroes:mark_85_capsule{Energy:8000000}");
            onServer(player -> Hangar.of(player).setSelected(85));
            film(41.6, -58.4, 3.4, 40.5, -58.9, 0.5, 60);
        });
        then(15, () -> press(AbilityKey.B));
        photo(18, "13_naniti");
        photo(9, "14_naniti");
        photo(9, "15_naniti");
        photo(9, "16_naniti");
        photo(35, "17_mark_85");
        then(2, () -> press(AbilityKey.N));
        photo(8, "18_casco_naniti");
        then(20, () -> press(AbilityKey.N));

        // Volo e atterraggio
        then(20, () -> {
            wear(3, 0.9F);
            commands("tp @p 40.5 -50 0.5 0 0");
            fly(true);
            filmFollowing(new Vec3(2.4, 0.2, 3.0), new Vec3(0.0, 0.7, 0.0), 60);
        });
        photo(25, "19_sospeso");
        then(1, () -> {
            MINECRAFT.options.keyUp.setDown(true);
            MINECRAFT.options.keySprint.setDown(true);
            filmFollowing(new Vec3(5.0, 1.2, -1.5), new Vec3(0.0, 0.8, 0.0), 60);
        });
        photo(25, "20_scatto");
        then(1, () -> {
            MINECRAFT.options.keyUp.setDown(false);
            MINECRAFT.options.keySprint.setDown(false);
            fly(false);
            commands("tp @p 40.5 -48 0.5 0 0");
            film(42.6, -59.0, 3.2, 40.5, -59.4, 0.7, 60);
        });
        then(10, () -> { });
        when(() -> MINECRAFT.player.onGround(), () -> { });
        photo(4, "21_atterraggio");
        then(1, () -> film(43.4, -58.9, 0.5, 40.5, -59.4, 0.7, 60));
        photo(6, "22_atterraggio");
        then(40, () -> press(AbilityKey.Z));
        photo(3, "23_repulsore");
        then(20, () -> press(AbilityKey.X));
        photo(4, "24_unibeam");

        // Dentro il casco, con i nomi dei poteri
        then(10, () -> {
            ownEyes(CameraType.FIRST_PERSON, false, 70);
            wear(46, 0.72F);
            commands("tp @p 40.5 -60 0.5 0 5", husk(40.5, 12.5), husk(46.5, 8.5));
        });
        photo(40, "25_hud");

        // Hulkbuster dall'alto e House Party
        then(2, () -> {
            undress();
            commands("kill @e[type=husk]");
            film(45.0, -56.5, 6.5, 40.5, -58.2, 0.5, 65);
        });
        then(10, () -> onServer(player -> SuitCommands.wear(player, Marks.get(44))));
        photo(33, "26_veronica");
        photo(55, "27_hulkbuster");
        then(2, () -> {
            wear(42, 1.0F);
            commands("kill @e[type=husk]", husk(46.5, 14.5), husk(34.5, 15.5));
            ownEyes(CameraType.THIRD_PERSON_BACK, true, 80);
        });
        then(10, () -> press(AbilityKey.V));
        photo(70, "28_house_party");

        // Thor: fulmine, sovraccarico, forza di Odino
        then(2, () -> {
            commands("kill @e[type=!player]", "time set 14500", "tp @p 40.5 -60 0.5 0 0");
            dressThor("mjolnir");
            film(44.5, -58.6, 7.0, 40.5, -57.6, 0.5, 70);
        });
        photo(30, "29_thor");
        then(1, () -> press(AbilityKey.N));
        photo(22, "30_carica");
        photo(26, "31_carica");
        photo(22, "32_carica");
        photo(9, "33_scarica");
        then(20, () -> film(42.4, -58.6, 3.0, 40.5, -58.7, 0.5, 60));
        photo(10, "34_forza_di_odino");
        then(5, () -> commands(husk(40.5, 9.5)));
        then(5, () -> {
            film(46.5, -58.0, 1.0, 40.5, -58.0, 7.0, 75);
            press(AbilityKey.Z);
        });
        photo(4, "35_fulmine_dorato");

        // Bifrost
        then(20, () -> {
            commands("kill @e[type=!player]", "time set 4000");
            dressThor("stormbreaker");
            ownEyes(CameraType.FIRST_PERSON, false, 70);
            onServer(player -> {
                com.legacyheroes.hero.BifrostTravel.editPlace(player, "Torre degli eroi", false);
                com.legacyheroes.hero.BifrostTravel.editPlace(player, "Nuova Asgard", false);
            });
        });
        photo(30, "36_bifrost_schermata");
        then(2, () -> {
            MINECRAFT.setScreen(null);
            film(49.0, -57.5, 9.0, 40.5, -56.5, 0.5, 75);
            ModNetwork.CHANNEL.sendToServer(new com.legacyheroes.network.BifrostTravelPacket(
                    new net.minecraft.resources.ResourceLocation("overworld"), 44.5, 0.0, 0.5, true));
        });
        photo(20, "37_bifrost_partenza");
        photo(18, "38_bifrost_arrivo");
        photo(50, "39_bifrost_rune");
        then(240, () -> {
            ownEyes(CameraType.THIRD_PERSON_FRONT, true, 80);
            ModNetwork.CHANNEL.sendToServer(new com.legacyheroes.network.BifrostTravelPacket(
                    new net.minecraft.resources.ResourceLocation("the_nether"), 0.5, 0.0, 0.5, true));
        });
        then(30, () -> { });
        when(() -> MINECRAFT.level.dimension() == net.minecraft.world.level.Level.NETHER && MINECRAFT.screen == null, () -> { });
        photo(14, "40_bifrost_nether");

        // Parata di tutte le Mark su tre file a gradoni
        then(60, () -> {
            undress();
            ownEyes(CameraType.FIRST_PERSON, true, 60);
            commands("fill 90 -60 14 118 -59 14 smooth_quartz", "fill 90 -60 16 118 -57 16 smooth_quartz", "gamemode spectator @p",
                    "execute in minecraft:overworld run tp @p 104.5 -58.4 -0.5 0 -1");
            List<Mark> marks = List.copyOf(Marks.all());
            for (int i = 0; i < marks.size(); i++) {
                int row = i / 17;
                double x = 117.0 - (i % 17) * 1.56;
                commands(stand(x, -60 + row * 2, 12.5 + row * 2, 180, marks.get(i).number()));
            }
        });
        photo(80, "41_tutte_le_mark");
        then(5, MINECRAFT::stop);
    }
}
