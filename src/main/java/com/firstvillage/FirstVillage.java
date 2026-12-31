package com.firstvillage;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

public class FirstVillage implements ClientModInitializer {
    public static final String ID = "firstvillage";

    static List<String> keywords, extra, excluded;
    static int searchSeconds;

    @Override public void onInitializeClient() {
        loadConfig();
        ServerLifecycleEvents.SERVER_STARTED.register(VillagePicker::onStarted);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                server.execute(() -> VillagePicker.onJoin(server, handler.getPlayer())));
    }

    // config/firstvillage.properties
    private static void loadConfig() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("firstvillage.properties");
        Properties p = new Properties();
        p.setProperty("keywords", "village,castle");
        p.setProperty("extraStructures", "");
        p.setProperty("excludedStructures", "");
        p.setProperty("searchSeconds", "15");
        try {
            if (Files.exists(file)) {
                try (Reader in = Files.newBufferedReader(file)) { p.load(in); }
            } else {
                try (Writer out = Files.newBufferedWriter(file)) {
                    p.store(out, "Lists are separated by commas. searchSeconds: 3 to 120");
                }
            }
        } catch (IOException e) {
            System.err.println("[First Village] Could not read config: " + e);
        }
        keywords = list(p.getProperty("keywords"));
        extra = list(p.getProperty("extraStructures"));
        excluded = list(p.getProperty("excludedStructures"));
        try {
            searchSeconds = Math.max(3, Math.min(120, Integer.parseInt(p.getProperty("searchSeconds").trim())));
        } catch (NumberFormatException e) {
            searchSeconds = 15;
        }
    }

    private static List<String> list(String value) {
        return Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
}
