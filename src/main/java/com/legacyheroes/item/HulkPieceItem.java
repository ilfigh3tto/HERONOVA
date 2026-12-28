package com.legacyheroes.item;

import com.legacyheroes.hero.Heroes;
import com.legacyheroes.hero.HulkHero;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.property.Properties;

/** Una parte del corpo di Hulk. La rabbia, cioè la durata della trasformazione, sta nel petto. */
public class HulkPieceItem extends HeroSuitItem implements PoweredItem {
    public HulkPieceItem(Type type, Properties properties) {
        super(Heroes.HULK, SuitMaterial.GAMMA, type, properties);
    }

    @Override
    public int energyCapacity() {
        return getType() == Type.CHESTPLATE ? HulkHero.MAX_RAGE : 0;
    }

    /** Porta la maledizione del legame, ma non deve luccicare. */
    @Override
    public boolean isFoil(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }
}
