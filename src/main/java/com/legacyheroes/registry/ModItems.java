package com.legacyheroes.registry;

import com.legacyheroes.LegacyHeroes;
import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.Reactor;
import com.legacyheroes.item.ChlorophyllItem;
import com.legacyheroes.item.GammaSerumItem;
import com.legacyheroes.item.HeroSuitItem;
import com.legacyheroes.item.HulkPieceItem;
import com.legacyheroes.item.ImplantsItem;
import com.legacyheroes.item.MarkArmorItem;
import com.legacyheroes.item.MjolnirItem;
import com.legacyheroes.item.ReactorItem;
import com.legacyheroes.item.SuitCapsuleItem;
import com.legacyheroes.item.SuitMaterial;
import com.legacyheroes.mark.Mark;
import com.legacyheroes.mark.Marks;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, LegacyHeroes.MOD_ID);

    // Materiali
    public static final RegistryObject<Item> RAW_PALLADIUM = simple("raw_palladium");
    public static final RegistryObject<Item> PALLADIUM_INGOT = simple("palladium_ingot");
    public static final RegistryObject<Item> RAW_TITANIUM = simple("raw_titanium");
    public static final RegistryObject<Item> TITANIUM_INGOT = simple("titanium_ingot");
    public static final RegistryObject<Item> GOLD_TITANIUM_INGOT = simple("gold_titanium_ingot");
    public static final RegistryObject<Item> RAW_URU = simple("raw_uru");
    public static final RegistryObject<Item> URU_INGOT = simple("uru_ingot");

    // Tecnologia
    public static final RegistryObject<Item> STARK_CIRCUIT = simple("stark_circuit");
    public static final RegistryObject<Item> REPULSOR = simple("repulsor");
    public static final RegistryObject<Item> MICRO_MISSILE = simple("micro_missile");
    public static final RegistryObject<Item> CAVE_REACTOR = reactor("cave_reactor", Reactor.CAVE);
    public static final RegistryObject<Item> MINI_ARC_REACTOR = reactor("mini_arc_reactor", Reactor.PALLADIUM);
    public static final RegistryObject<Item> NEW_ELEMENT_CORE = reactor("new_element_core", Reactor.NEW_ELEMENT);
    public static final RegistryObject<Item> CHLOROPHYLL = ITEMS.register("chlorophyll",
            () -> new ChlorophyllItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> NANITES = rare("nanites");
    public static final RegistryObject<Item> BRACELETS = ITEMS.register("bracelets",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
    public static final RegistryObject<Item> SUBDERMAL_IMPLANTS = ITEMS.register("subdermal_implants",
            () -> new ImplantsItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));

    // Thor
    public static final RegistryObject<Item> THOR_HELMET = thor("thor_helmet", ArmorItem.Type.HELMET);
    public static final RegistryObject<Item> THOR_CHESTPLATE = thor("thor_chestplate", ArmorItem.Type.CHESTPLATE);
    public static final RegistryObject<Item> THOR_LEGGINGS = thor("thor_leggings", ArmorItem.Type.LEGGINGS);
    public static final RegistryObject<Item> THOR_BOOTS = thor("thor_boots", ArmorItem.Type.BOOTS);
    public static final RegistryObject<Item> MJOLNIR = ITEMS.register("mjolnir",
            () -> new MjolnirItem(11.0, -2.8, 14.0F, "tooltip.legacyheroes.mjolnir", epic()));
    public static final RegistryObject<Item> STORMBREAKER = ITEMS.register("stormbreaker",
            () -> new MjolnirItem(24.0, -2.9, 34.0F, "tooltip.legacyheroes.stormbreaker", epic()));

    // Spider-Man, Doctor Strange e Hulk
    public static final RegistryObject<Item> WEB_SHOOTER = rare("web_shooter");
    public static final RegistryObject<Item> SLING_RING = rare("sling_ring");
    public static final RegistryObject<Item> EYE_OF_AGAMOTTO = rare("eye_of_agamotto");
    public static final RegistryObject<Item> GAMMA_SERUM = ITEMS.register("gamma_serum",
            () -> new GammaSerumItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));
    private static final Map<String, Map<ArmorItem.Type, RegistryObject<Item>>> COSTUMES = new HashMap<>();

    static {
        costume("spider_man", type -> new HeroSuitItem(Heroes.SPIDER_MAN, SuitMaterial.WEB_WEAVE, type, epic()));
        costume("doctor_strange", type -> new HeroSuitItem(Heroes.DOCTOR_STRANGE, SuitMaterial.MYSTIC, type, epic()));
        costume("hulk", type -> new HulkPieceItem(type, epic()));
    }

    // Le armature di Iron Man, generate da marks.json
    private static final Map<Integer, Map<ArmorItem.Type, RegistryObject<Item>>> MARK_PIECES = new TreeMap<>();
    private static final Map<Integer, RegistryObject<Item>> CAPSULES = new TreeMap<>();

    static {
        for (Mark mark : Marks.all()) {
            Map<ArmorItem.Type, RegistryObject<Item>> pieces = new EnumMap<>(ArmorItem.Type.class);
            for (ArmorItem.Type type : ArmorItem.Type.values()) {
                pieces.put(type, ITEMS.register(mark.modelId() + "_" + type.getName(),
                        () -> new MarkArmorItem(mark, type, epic())));
            }
            MARK_PIECES.put(mark.number(), pieces);
            if (mark.assembly().isPortable()) {
                CAPSULES.put(mark.number(), ITEMS.register(mark.modelId() + "_capsule",
                        () -> new SuitCapsuleItem(mark, epic())));
            }
        }
    }

    private ModItems() {
    }

    public static Item markPiece(Mark mark, ArmorItem.Type type) {
        return MARK_PIECES.get(mark.number()).get(type).get();
    }

    /** La valigetta o il reattore a naniti; esiste solo per le Mark portatili. */
    public static Item capsule(Mark mark) {
        return CAPSULES.get(mark.number()).get();
    }

    public static Collection<RegistryObject<Item>> capsules() {
        return CAPSULES.values();
    }

    private static void costume(String hero, Function<ArmorItem.Type, Item> factory) {
        Map<ArmorItem.Type, RegistryObject<Item>> pieces = new EnumMap<>(ArmorItem.Type.class);
        for (ArmorItem.Type type : ArmorItem.Type.values()) {
            pieces.put(type, ITEMS.register(hero + "_" + type.getName(), () -> factory.apply(type)));
        }
        COSTUMES.put(hero, pieces);
    }

    /** I quattro pezzi di un costume di stoffa, dalla testa ai piedi. */
    public static List<Item> costume(String hero) {
        return Arrays.stream(ArmorItem.Type.values()).map(type -> COSTUMES.get(hero).get(type).get()).toList();
    }

    public static Collection<RegistryObject<Item>> hulkPieces() {
        return COSTUMES.get("hulk").values();
    }

    private static RegistryObject<Item> simple(String name) {
        return ITEMS.register(name, () -> new Item(new Item.Properties()));
    }

    private static RegistryObject<Item> reactor(String name, Reactor reactor) {
        return ITEMS.register(name, () -> new ReactorItem(reactor, new Item.Properties().rarity(Rarity.RARE)));
    }

    private static RegistryObject<Item> rare(String name) {
        return ITEMS.register(name, () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    }

    private static Item.Properties epic() {
        return new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC);
    }

    private static RegistryObject<Item> thor(String name, ArmorItem.Type type) {
        return ITEMS.register(name, () -> new HeroSuitItem(Heroes.THOR, SuitMaterial.ASGARDIAN, type, epic()));
    }
}
