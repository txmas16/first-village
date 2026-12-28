package com.luca.eligealdea;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.concurrent.CompletableFuture;

@Mod.EventBusSubscriber(modid = EligeAldea.ID, value = Dist.CLIENT)
public class ClientHandler {
    // render tick: normal client ticks don't run while the world is loading
    @SubscribeEvent
    public static void onRender(TickEvent.RenderTickEvent e) {
        CompletableFuture<Integer> choice = Bridge.choice;
        if (e.phase != TickEvent.Phase.START || choice == null || choice.isDone()) return;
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
