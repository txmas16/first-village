package com.luca.eligealdea;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.*;

public class VillagePicker {
    public record Option(ResourceLocation id, BlockPos pos) {}

    private static class State extends SavedData {
        boolean done, pending;
        static State load(CompoundTag t) {
            State s = new State();
            s.done = t.getBoolean("done");
            s.pending = t.getBoolean("pending");
            return s;
        }
        @Override public CompoundTag save(CompoundTag t) {
            t.putBoolean("done", done);
            t.putBoolean("pending", pending);
            return t;
        }
    }

    private static class Search {
        UUID player;
        Deque<Holder<Structure>> queue = new ArrayDeque<>();
        List<Option> found = new ArrayList<>();
        int wait = 20;
        boolean sent;
    }

    private static Search search;

    private static State state(ServerLevel level) {
        return level.getServer().overworld().getDataStorage()
                .computeIfAbsent(State::load, State::new, EligeAldea.ID);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer player)) return;
        ServerLevel level = player.server.overworld();
        State s = state(level);
        if (s.done || search != null) return;
        // only brand new worlds (or a choice that was left unfinished)
        if (!s.pending && level.getGameTime() > 200) return;
        s.pending = true;
        s.setDirty();

        player.setInvulnerable(true);
        search = new Search();
        search.player = player.getUUID();
        search.queue.addAll(candidates(level));
        Network.sendOptions(player, List.of(), false);
    }

    private static List<Holder<Structure>> candidates(ServerLevel level) {
        if (!level.getServer().getWorldData().worldGenOptions().generateStructures()) return List.of();
        Set<Holder<Biome>> biomes = level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes();
        List<Holder<Structure>> list = new ArrayList<>();
        level.registryAccess().registryOrThrow(Registries.STRUCTURE).holders().forEach(h -> {
            ResourceLocation id = h.key().location();
            boolean match = h.is(StructureTags.VILLAGE)
                    || EligeAldea.KEYWORDS.get().stream().anyMatch(k -> id.getPath().contains(k))
                    || EligeAldea.EXTRA.get().contains(id.toString());
            if (match && !EligeAldea.EXCLUDED.get().contains(id.toString())
                    && h.value().biomes().stream().anyMatch(biomes::contains)) {
                list.add(h);
            }
        });
        Collections.shuffle(list);
        return list;
    }

    // one structure every few ticks so the game doesn't freeze all at once
    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || search == null || search.sent) return;
        if (--search.wait > 0) return;
        search.wait = 5;
        ServerPlayer player = e.getServer().getPlayerList().getPlayer(search.player);
        if (player == null) return;
        ServerLevel level = e.getServer().overworld();

        Holder<Structure> next = search.queue.poll();
        if (next != null) {
            Random r = new Random();
            BlockPos from = level.getSharedSpawnPos().offset(r.nextInt(4001) - 2000, 0, r.nextInt(4001) - 2000);
            Pair<BlockPos, Holder<Structure>> hit = level.getChunkSource().getGenerator()
                    .findNearestMapStructure(level, HolderSet.direct(next), from, EligeAldea.RADIUS.get(), false);
            if (hit != null) {
                next.unwrapKey().ifPresent(k -> search.found.add(new Option(k.location(), hit.getFirst())));
            }
        }
        if (search.found.size() >= 3 || search.queue.isEmpty()) {
            search.sent = true;
            Network.sendOptions(player, search.found, true);
            if (search.found.isEmpty()) finish(player);
        }
    }

    public static void choose(ServerPlayer player, int index) {
        if (search == null || !search.sent || !search.player.equals(player.getUUID())) return;
        if (index < 0 || index >= search.found.size()) return;
        ServerLevel level = player.server.overworld();
        BlockPos pos = safeSpot(level, search.found.get(index).pos());
        level.setDefaultSpawnPos(pos, 0);
        level.getGameRules().getRule(GameRules.RULE_SPAWN_RADIUS).set(0, player.server);
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), 0);
        finish(player);
    }

    // looks around the target for ground that isn't leaves, logs or liquid
    private static BlockPos safeSpot(ServerLevel level, BlockPos center) {
        BlockPos fallback = null;
        for (int ring = 0; ring <= 24; ring += 4) {
            for (int dx = -ring; dx <= ring; dx += 4) {
                for (int dz = -ring; dz <= ring; dz += 4) {
                    int x = center.getX() + dx, z = center.getZ() + dz;
                    level.getChunk(x >> 4, z >> 4);
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    BlockPos pos = new BlockPos(x, y, z);
                    if (fallback == null) fallback = pos;
                    BlockState below = level.getBlockState(pos.below());
                    if (!below.is(BlockTags.LOGS) && !below.is(BlockTags.LEAVES)
                            && below.getFluidState().isEmpty()) return pos;
                }
            }
        }
        return fallback;
    }

    private static void finish(ServerPlayer player) {
        State s = state(player.server.overworld());
        s.done = true;
        s.pending = false;
        s.setDirty();
        player.setInvulnerable(player.isCreative());
        search = null;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (search != null && search.player.equals(e.getEntity().getUUID())) search = null;
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent e) {
        search = null;
    }
}
