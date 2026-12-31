package com.firstvillage;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

import java.util.List;

@Mod(FirstVillage.ID)
public class FirstVillage {
    public static final String ID = "firstvillage";

    public static final ForgeConfigSpec CONFIG;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> KEYWORDS, EXTRA, EXCLUDED;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        KEYWORDS = b.comment("Structures whose path contains one of these words are offered")
                .defineList("keywords", List.of("village", "castle"), o -> o instanceof String);
        EXTRA = b.comment("Extra structure IDs, e.g. modid:structure_name")
                .defineList("extraStructures", List.of(), o -> o instanceof String);
        EXCLUDED = b.comment("Structure IDs that are never offered")
                .defineList("excludedStructures", List.of(), o -> o instanceof String);
        CONFIG = b.build();
    }

    public FirstVillage() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, CONFIG);
        MinecraftForge.EVENT_BUS.register(VillagePicker.class);
    }
}
