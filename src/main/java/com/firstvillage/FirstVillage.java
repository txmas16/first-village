package com.firstvillage;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;

import java.util.List;

@Mod(FirstVillage.ID)
public class FirstVillage {
    public static final String ID = "firstvillage";

    public static final ModConfigSpec CONFIG;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> KEYWORDS, EXTRA, EXCLUDED;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        KEYWORDS = b.comment("Structures whose path contains one of these words are offered")
                .defineListAllowEmpty("keywords", List.of("village", "castle"), () -> "", o -> o instanceof String);
        EXTRA = b.comment("Extra structure IDs, e.g. modid:structure_name")
                .defineListAllowEmpty("extraStructures", List.of(), () -> "", o -> o instanceof String);
        EXCLUDED = b.comment("Structure IDs that are never offered")
                .defineListAllowEmpty("excludedStructures", List.of(), () -> "", o -> o instanceof String);
        CONFIG = b.build();
    }

    public FirstVillage(ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, CONFIG);
        NeoForge.EVENT_BUS.register(VillagePicker.class);
    }
}
