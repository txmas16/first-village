package com.firstvillage;

import net.minecraft.client.Minecraft;

import java.util.concurrent.CompletableFuture;

public class ClientHandler {
    public static void onFrame() {
        CompletableFuture<Integer> choice = Bridge.choice;
        if (choice == null || choice.isDone()) return;
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isRunning()) {
            choice.complete(-1);
        } else if (mc.gui.screen() instanceof VillageScreen screen) {
            screen.pollMouse();
        } else {
            mc.gui.setScreen(new VillageScreen(Bridge.options));
        }
    }

    static void chosen(int index) {
        CompletableFuture<Integer> choice = Bridge.choice;
        if (choice != null) choice.complete(index);
    }
}
