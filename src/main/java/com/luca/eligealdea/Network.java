package com.luca.eligealdea;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.List;

public class Network {
    public record Options(List<VillagePicker.Option> list, boolean ready) {}
    public record Choice(int index) {}

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(EligeAldea.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    public static void register() {
        CHANNEL.registerMessage(0, Options.class,
                (m, buf) -> {
                    buf.writeBoolean(m.ready());
                    buf.writeCollection(m.list(), (b, o) -> {
                        b.writeResourceLocation(o.id());
                        b.writeBlockPos(o.pos());
                    });
                },
                buf -> {
                    boolean ready = buf.readBoolean();
                    List<VillagePicker.Option> list = buf.readList(b ->
                            new VillagePicker.Option(b.readResourceLocation(), b.readBlockPos()));
                    return new Options(list, ready);
                },
                (m, ctx) -> {
                    ctx.get().enqueueWork(() ->
                            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandler.receive(m)));
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(1, Choice.class,
                (m, buf) -> buf.writeVarInt(m.index()),
                (FriendlyByteBuf buf) -> new Choice(buf.readVarInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        ServerPlayer p = ctx.get().getSender();
                        if (p != null) VillagePicker.choose(p, m.index());
                    });
                    ctx.get().setPacketHandled(true);
                });
    }

    public static void sendOptions(ServerPlayer player, List<VillagePicker.Option> list, boolean ready) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Options(List.copyOf(list), ready));
    }

    public static void choose(int index) {
        CHANNEL.sendToServer(new Choice(index));
    }
}
