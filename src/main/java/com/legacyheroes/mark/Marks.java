package com.legacyheroes.mark;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.legacyheroes.hero.AbilityKey;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Carica una sola volta l'elenco delle armature, prima della registrazione degli oggetti. */
public final class Marks {
    private static final String FILE = "/legacyheroes/marks.json";
    private static final Map<Integer, Mark> BY_NUMBER = new TreeMap<>();
    private static final Map<Integer, Mark.Tier> TIERS = new HashMap<>();

    static {
        load();
    }

    private Marks() {
    }

    public static Collection<Mark> all() {
        return Collections.unmodifiableCollection(BY_NUMBER.values());
    }

    /** L'armatura con quel numero, oppure null: dalla 51 alla 84 non esistono nei film. */
    public static Mark get(int number) {
        return BY_NUMBER.get(number);
    }

    public static Mark.Tier tier(Mark mark) {
        return TIERS.get(mark.tier());
    }

    private static void load() {
        JsonObject root;
        try (InputStream stream = Marks.class.getResourceAsStream(FILE)) {
            if (stream == null) {
                throw new IllegalStateException("File mancante: " + FILE);
            }
            Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
            root = JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException exception) {
            throw new IllegalStateException("Impossibile leggere " + FILE, exception);
        }
        for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("tiers").entrySet()) {
            JsonObject tier = entry.getValue().getAsJsonObject();
            List<Mark.Cost> costs = new ArrayList<>();
            tier.getAsJsonObject("items").entrySet()
                    .forEach(cost -> costs.add(new Mark.Cost(cost.getKey(), cost.getValue().getAsInt())));
            TIERS.put(Integer.parseInt(entry.getKey()), new Mark.Tier(tier.get("energy").getAsInt(), List.copyOf(costs)));
        }
        JsonArray marks = root.getAsJsonArray("marks");
        for (JsonElement element : marks) {
            Mark mark = read(element.getAsJsonObject());
            BY_NUMBER.put(mark.number(), mark);
        }
    }

    private static Mark read(JsonObject json) {
        Set<Mark.Trait> traits = EnumSet.noneOf(Mark.Trait.class);
        json.getAsJsonArray("traits").forEach(trait ->
                traits.add(Mark.Trait.valueOf(trait.getAsString().toUpperCase(Locale.ROOT))));
        Map<AbilityKey, String> abilities = new EnumMap<>(AbilityKey.class);
        json.getAsJsonObject("abilities").entrySet().forEach(entry ->
                abilities.put(AbilityKey.values()[Integer.parseInt(entry.getKey()) - 1], entry.getValue().getAsString()));
        JsonObject look = json.getAsJsonObject("look");
        return new Mark(json.get("number").getAsInt(), json.get("name").getAsString(), json.get("film").getAsString(),
                Mark.Assembly.valueOf(json.get("assembly").getAsString().toUpperCase(Locale.ROOT)),
                json.get("tier").getAsInt(), json.get("requires").getAsInt(), json.get("capacity").getAsInt(),
                json.get("boost").getAsDouble(), json.get("power").getAsFloat(), json.get("defense").getAsInt(),
                json.get("scale").getAsFloat(), json.get("ai").getAsString(),
                Collections.unmodifiableSet(traits),
                json.get("light").getAsString(), json.get("heavy").getAsString(), Collections.unmodifiableMap(abilities),
                color(look, "primary"), color(look, "secondary"));
    }

    private static int color(JsonObject look, String key) {
        return Integer.parseInt(look.get(key).getAsString().substring(1), 16);
    }
}
