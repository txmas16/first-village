package com.luca.eligealdea;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = EligeAldea.ID, value = Dist.CLIENT)
public class ClientHandler {
    private static Network.Options pending;

    public static void receive(Network.Options options) {
        pending = options;
        if (options.ready() && options.list().isEmpty()) {
            pending = null;
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen instanceof VillageScreen) mc.setScreen(null);
        }
    }

    // waits for the loading screen to close before showing ours
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || pending == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (mc.screen == null) {
            mc.setScreen(new VillageScreen(pending));
        } else if (mc.screen instanceof VillageScreen s && s.data != pending) {
            mc.setScreen(new VillageScreen(pending));
        }
    }

    static void chosen(int index) {
        pending = null;
        Network.choose(index);
        Minecraft.getInstance().setScreen(null);
    }

    @SubscribeEvent
    public static void onLeave(ClientPlayerNetworkEvent.LoggingOut e) {
        pending = null;
    }
}
