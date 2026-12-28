package com.legacyheroes.gametest;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.client.screen.ArmoryScreen;
import com.legacyheroes.hero.AbilityKey;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import com.legacyheroes.network.AbilityPacket;
import com.legacyheroes.network.ArmoryPacket;
import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.suit.Hangar;
import com.legacyheroes.suit.SuitCommands;
import com.legacyheroes.suit.SuitPieces;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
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
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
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

    private record Step(int delay, Runnable action) {
    }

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
        if (++wait >= STEPS.peek().delay()) {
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
        STEPS.add(new Step(delay, action));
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
            camera(CameraType.FIRST_PERSON, false, 70);
            commands("gamerule sendCommandFeedback false", "gamerule announceAdvancements false", "gamerule doMobSpawning false",
                    "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "time set 4000", "kill @e[type=!player]",
                    "tp @p 0.5 -60 0.5 0 5", "setblock 2 -60 4 legacyheroes:suit_fabricator", "setblock 3 -60 4 legacyheroes:arc_reactor[lit=true]"
                            + "{Fuel:{Size:1,Items:[{Slot:0,id:\"legacyheroes:palladium_ingot\",Count:12b}]},Energy:900000}",
                    "setblock -2 -60 4 legacyheroes:suit_gantry", "recipe take @p *");
            onServer(player -> {
                Hangar.Bay bay = Hangar.of(player);
                bay.installImplants();
                for (Mark mark : Marks.all()) {
                    if (mark.number() > 1 && mark.number() <= 33 && !mark.assembly().isPortable()) {
                        bay.store(mark, SuitPieces.createNew(mark), player.level().getGameTime());
                    }
                }
                bay.store(Marks.get(43), SuitPieces.createNew(Marks.get(43)), player.level().getGameTime());
            });
        });
        photo(60, "01_macchinari");
        then(2, () -> onServer(player -> SuitCommands.sendArmory(player, ArmoryPacket.Mode.FABRICATOR, FABRICATOR, true)));
        then(15, () -> select(46));
        photo(15, "02_fabbricatore");
        then(2, () -> MINECRAFT.player.closeContainer());
        then(5, () -> onServer(player -> SuitCommands.sendArmory(player, ArmoryPacket.Mode.HANGAR, player.blockPosition(), true)));
        then(15, () -> select(33));
        photo(15, "03_sala_armature");
        then(2, () -> MINECRAFT.setScreen(null));

        // Vestizione sulla piattaforma
        then(5, () -> {
            camera(CameraType.THIRD_PERSON_FRONT, true, 50);
            commands("tp @p -1.5 -59.8 4.5 180 8");
        });
        then(15, () -> onServer(player -> SuitCommands.wear(player, Marks.get(3))));
        photo(40, "04_piattaforma");
        then(50, () -> {
            undress();
            commands("tp @p 0.5 -60 0.5 0 5");
        });

        // Richiamo con gli impianti
        then(10, () -> {
            camera(CameraType.THIRD_PERSON_FRONT, true, 90);
            onServer(player -> SuitCommands.wear(player, Marks.get(43)));
        });
        photo(22, "05_richiamo_impianti");
        photo(70, "06_mark_43");

        // Dentro il casco
        then(2, () -> {
            camera(CameraType.FIRST_PERSON, false, 70);
            wear(46, 0.72F);
            commands(husk(0.5, 12.5), husk(6.5, 8.5), husk(-9.5, -6.5));
        });
        photo(30, "07_hud");
        then(2, () -> press(AbilityKey.C));
        photo(9, "08_missili");
        then(20, () -> press(AbilityKey.V));
        photo(3, "09_laser");
        then(20, () -> {
            commands("kill @e[type=husk]", "tp @p 0.5 -10 0.5 60 -8");
            fly(true);
        });
        then(10, () -> {
            MINECRAFT.options.keyUp.setDown(true);
            MINECRAFT.options.keySprint.setDown(true);
        });
        photo(25, "10_hud_volo");
        then(1, () -> {
            MINECRAFT.options.keyUp.setDown(false);
            MINECRAFT.options.keySprint.setDown(false);
            fly(false);
            wear(1, 0.6F);
            commands("tp @p 0.5 -60 0.5 0 0", husk(0.5, 6.5));
        });
        then(30, () -> press(AbilityKey.Z));
        photo(4, "11_mark_1");

        // Naniti
        then(5, () -> {
            undress();
            commands("kill @e[type=husk]", "give @p legacyheroes:mark_85_capsule{Energy:8000000}");
            camera(CameraType.THIRD_PERSON_FRONT, true, 50);
        });
        then(10, () -> press(AbilityKey.N));
        photo(13, "12_naniti");
        photo(40, "13_mark_85");
        then(2, () -> {
            commands(husk(3.5, 6.5), husk(-2.5, 7.5), husk(0.5, 9.5));
            camera(CameraType.THIRD_PERSON_BACK, true, 70);
        });
        then(10, () -> press(AbilityKey.C));
        photo(3, "14_fulmini_naniti");

        // Hulkbuster e protocollo House Party
        then(20, () -> {
            wear(44, 1.0F);
            commands("kill @e[type=husk]", husk(2.5, 1.5));
            camera(CameraType.THIRD_PERSON_FRONT, true, 70);
        });
        photo(30, "15_hulkbuster");
        then(2, () -> {
            wear(42, 1.0F);
            commands("kill @e[type=husk]", husk(6.5, 14.5), husk(-5.5, 15.5));
            camera(CameraType.THIRD_PERSON_BACK, false, 80);
        });
        then(10, () -> press(AbilityKey.V));
        photo(70, "16_house_party");

        // Thor
        then(2, () -> {
            undress();
            commands("kill @e[type=!player]", "item replace entity @p armor.head with legacyheroes:thor_helmet",
                    "item replace entity @p armor.chest with legacyheroes:thor_chestplate",
                    "item replace entity @p armor.legs with legacyheroes:thor_leggings",
                    "item replace entity @p armor.feet with legacyheroes:thor_boots",
                    "item replace entity @p weapon.mainhand with legacyheroes:stormbreaker", "tp @p 0.5 -60 0.5 0 12");
            camera(CameraType.THIRD_PERSON_FRONT, false, 60);
        });
        photo(40, "17_thor_stormbreaker");
        then(2, () -> camera(CameraType.THIRD_PERSON_BACK, false, 70));
        then(5, () -> press(AbilityKey.V));
        photo(5, "18_bifrost");

        // Parata di tutte le Mark su tre file a gradoni
        then(30, () -> {
            undress();
            camera(CameraType.FIRST_PERSON, true, 60);
            commands("fill 90 -60 14 118 -59 14 smooth_quartz", "fill 90 -60 16 118 -57 16 smooth_quartz",
                    "gamemode spectator @p", "tp @p 104.5 -58.4 -0.5 0 -1");
            List<Mark> marks = List.copyOf(Marks.all());
            for (int i = 0; i < marks.size(); i++) {
                int row = i / 17;
                double x = 117.0 - (i % 17) * 1.56;
                commands(stand(x, -60 + row * 2, 12.5 + row * 2, 180, marks.get(i).number()));
            }
        });
        photo(60, "19_tutte_le_mark");
        then(2, () -> commands("time set 18000"));
        photo(30, "20_tutte_le_mark_notte");
        then(5, MINECRAFT::stop);
    }
}
