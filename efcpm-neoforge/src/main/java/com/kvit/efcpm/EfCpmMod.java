package com.kvit.efcpm;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

/**
 * Epic Fight x Custom Player Models fix.
 * Вся работа выполняется миксинами (см. пакет mixin) и классами пакета compat.
 */
@Mod(value = EfCpmMod.MODID, dist = Dist.CLIENT)
public final class EfCpmMod {
    public static final String MODID = "efcpm";

    public EfCpmMod() {
    }
}
