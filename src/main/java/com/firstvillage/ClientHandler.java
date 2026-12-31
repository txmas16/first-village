package com.firstvillage;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import java.util.concurrent.CompletableFuture;

@EventBusSubscriber(modid = FirstVillage.ID, value = Dist.CLIENT)
public class ClientHandler {
    // render frame: normal client ticks don't run while the world is loading
    @SubscribeEvent
    public static void onRender(RenderFrameEvent.Pre e) {
        CompletableFuture<Integer> choice = Bridge.choice;
        if (choice == null || choice.isDone()) return;
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isRunning()) {
            choice.complete(-1);
        } else if (!(mc.screen instanceof VillageScreen)) {
            mc.setScreen(new VillageScreen(Bridge.options));
        }
    }

    static void chosen(int index) {
        CompletableFuture<Integer> choice = Bridge.choice;
        if (choice != null) choice.complete(index);
    }
}
