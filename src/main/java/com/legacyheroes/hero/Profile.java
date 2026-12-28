package com.legacyheroes.hero;

import com.legacyheroes.network.ModNetwork;
import com.legacyheroes.network.ProfilePacket;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.saveddata.SavedData;

/** Chi è diventato il giocatore: reattore nel petto, avvelenamento, valore e poteri conquistati. Salvato con il mondo. */
public final class Profile {
    /** I poteri che non dipendono da un oggetto indossato. */
    public enum Power { SPIDER, MYSTIC }

    public static final int MAX_VALOR = 100;

    private final Runnable onChange;
    private Reactor reactor = Reactor.NONE;
    private float toxicity;
    private int valor;
    private final Set<Power> powers = EnumSet.noneOf(Power.class);
    /** Progressi con i maestri e altre note, liberamente estendibili. */
    private CompoundTag notes = new CompoundTag();

    private Profile(Runnable onChange) {
        this.onChange = onChange;
    }

    public static Profile of(ServerPlayer player) {
        return Data.get(player.server).profile(player.getUUID());
    }

    public Reactor reactor() {
        return reactor;
    }

    public void setReactor(Reactor reactor) {
        this.reactor = reactor;
        onChange.run();
    }

    /** Avvelenamento da palladio, da 0 a 100. */
    public float toxicity() {
        return toxicity;
    }

    public void setToxicity(float toxicity) {
        this.toxicity = Mth.clamp(toxicity, 0.0F, 100.0F);
        onChange.run();
    }

    public int valor() {
        return valor;
    }

    public void setValor(int valor) {
        this.valor = Mth.clamp(valor, 0, MAX_VALOR);
        onChange.run();
    }

    public boolean isWorthy() {
        return valor >= MAX_VALOR;
    }

    public boolean has(Power power) {
        return powers.contains(power);
    }

    public void grant(Power power) {
        powers.add(power);
        onChange.run();
    }

    public CompoundTag notes() {
        return notes;
    }

    public void saveNotes() {
        onChange.run();
    }

    private CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Reactor", reactor.name());
        tag.putFloat("Toxicity", toxicity);
        tag.putInt("Valor", valor);
        ListTag list = new ListTag();
        powers.forEach(power -> list.add(StringTag.valueOf(power.name())));
        tag.put("Powers", list);
        tag.put("Notes", notes);
        return tag;
    }

    private void load(CompoundTag tag) {
        reactor = Reactor.valueOf(tag.getString("Reactor"));
        toxicity = tag.getFloat("Toxicity");
        valor = tag.getInt("Valor");
        for (Tag power : tag.getList("Powers", Tag.TAG_STRING)) {
            powers.add(Power.valueOf(power.getAsString()));
        }
        notes = tag.getCompound("Notes");
    }

    // ------------------------------------------------------------ Client

    /** Ciò che i client devono sapere di un giocatore per disegnarlo e per mostrare i tasti giusti. */
    public void send(ServerPlayer player, ServerPlayer receiver) {
        ModNetwork.sendTo(receiver, ProfilePacket.of(player));
    }

    /** A chi lo vede e a lui stesso. */
    public static void broadcast(ServerPlayer player) {
        ModNetwork.sendToTracking(player, ProfilePacket.of(player));
    }

    private static final class Data extends SavedData {
        private static final String FILE_NAME = "legacyheroes_profiles";
        private final Map<UUID, Profile> profiles = new HashMap<>();

        private static Data get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(Data::read, Data::new, FILE_NAME);
        }

        private Profile profile(UUID player) {
            return profiles.computeIfAbsent(player, id -> new Profile(this::setDirty));
        }

        private static Data read(CompoundTag tag) {
            Data data = new Data();
            for (String key : tag.getAllKeys()) {
                data.profile(UUID.fromString(key)).load(tag.getCompound(key));
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            profiles.forEach((player, profile) -> tag.put(player.toString(), profile.save()));
            return tag;
        }
    }
}
