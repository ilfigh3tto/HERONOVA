package com.legacyheroes.hero;

import com.legacyheroes.LegacyHeroes;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * @param id            nome usato nella traduzione "ability.legacyheroes.(id)" e nell'icona textures/gui/ability/(id).png
 * @param cooldownTicks attesa prima del prossimo uso (20 tick = 1 secondo)
 * @param energyCost    energia (FE) consumata; 0 se l'eroe non usa energia
 * @param action        esegue l'abilità sul server; false = non riuscita, niente attesa né consumo
 */
public record Ability(String id, int cooldownTicks, int energyCost, Predicate<ServerPlayer> action) {
    public String translationKey() {
        return LegacyHeroes.MOD_ID + ".ability." + id;
    }

    public ResourceLocation icon() {
        return LegacyHeroes.id("textures/gui/ability/" + id + ".png");
    }
}
