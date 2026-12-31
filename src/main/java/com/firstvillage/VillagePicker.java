package com.firstvillage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class VillagePicker {
    public record Option(ResourceLocation id, BlockPos pos, ResourceLocation biome) {}

    private static class State extends SavedData {
        boolean done, move;
        BlockPos spawn = BlockPos.ZERO;
        static State load(CompoundTag t, HolderLookup.Provider registries) {
            State s = new State();
            s.done = t.getBoolean("done");
            s.move = t.getBoolean("move");
            s.spawn = BlockPos.of(t.getLong("spawn"));
            return s;
        }
        @Override public CompoundTag save(CompoundTag t, HolderLookup.Provider registries) {
            t.putBoolean("done", done);
            t.putBoolean("move", move);
            t.putLong("spawn", spawn.asLong());
            return t;
        }
    }

    private static State state(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(State::new, State::load), FirstVillage.ID);
    }

    // runs while the loading screen is still up, before the player joins
    @SubscribeEvent
    public static void onStarted(ServerStartedEvent e) {
        MinecraftServer server = e.getServer();
        if (server.isDedicatedServer()) return;
        ServerLevel level = server.overworld();
        State s = state(level);
        if (s.done || level.getGameTime() > 200) return;
        if (!server.getWorldData().worldGenOptions().generateStructures()) return;

        List<Option> found = find(level);
        if (found.isEmpty()) return;

        CompletableFuture<Integer> choice = new CompletableFuture<>();
        Bridge.options = found;
        Bridge.choice = choice;
        int index = -1;
        try {
            while (server.isRunning()) {
                try {
                    index = choice.get(100, TimeUnit.MILLISECONDS);
                    break;
                } catch (TimeoutException waiting) {
                    // keep waiting for the click
                }
            }
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        } finally {
            Bridge.choice = null;
        }
        if (index == Bridge.NORMAL_SPAWN) {
            s.done = true; // keep the vanilla spawn and don't ask again
            s.setDirty();
            return;
        }
        if (index < 0 || index >= found.size()) return;

        BlockPos pos = safeSpot(level, found.get(index).pos());
        level.setDefaultSpawnPos(pos, 0);
        level.getGameRules().getRule(GameRules.RULE_SPAWN_RADIUS).set(0, server);
        s.spawn = pos;
        s.done = true;
        s.move = true;
        s.setDirty();
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer player)) return;
        ServerLevel level = player.server.overworld();
        State s = state(level);
        if (!s.move) return;
        player.teleportTo(level, s.spawn.getX() + 0.5, s.spawn.getY(), s.spawn.getZ() + 0.5,
                player.getYRot(), 0);
        s.move = false;
        s.setDirty();
    }

    private static boolean wanted(Holder<Structure> h) {
        return h.unwrapKey().map(key -> {
            ResourceLocation id = key.location();
            boolean match = h.is(StructureTags.VILLAGE)
                    || FirstVillage.KEYWORDS.get().stream().anyMatch(k -> id.getPath().contains(k))
                    || FirstVillage.EXTRA.get().contains(id.toString());
            return match && !FirstVillage.EXCLUDED.get().contains(id.toString());
        }).orElse(false);
    }

    // uses the placement grid to know where structures go, without loading any chunk
    private static List<Option> find(ServerLevel level) {
        ChunkGeneratorStructureState gen = level.getChunkSource().getGeneratorState();
        List<StructureSet> sets = new ArrayList<>();
        for (Holder<StructureSet> h : gen.possibleStructureSets()) {
            StructureSet set = h.value();
            if (set.placement() instanceof RandomSpreadStructurePlacement
                    && set.structures().stream().anyMatch(x -> wanted(x.structure()))) {
                sets.add(set);
            }
        }
        List<Option> found = new ArrayList<>();
        Set<ResourceLocation> used = new HashSet<>();
        Random random = new Random();
        ChunkPos center = new ChunkPos(level.getSharedSpawnPos());
        long end = System.currentTimeMillis() + 8000;
        for (int pass = 0; pass < 3 && found.size() < 3; pass++) {
            Collections.shuffle(sets);
            for (StructureSet set : sets) {
                if (found.size() >= 3 || System.currentTimeMillis() > end) break;
                RandomSpreadStructurePlacement p = (RandomSpreadStructurePlacement) set.placement();
                for (int attempt = 0; attempt < 80 && System.currentTimeMillis() < end; attempt++) {
                    int range = p.spacing() * 6;
                    ChunkPos chunk = p.getPotentialStructureChunk(gen.getLevelSeed(),
                            center.x + random.nextInt(range * 2 + 1) - range,
                            center.z + random.nextInt(range * 2 + 1) - range);
                    if (!p.isStructureChunk(gen, chunk.x, chunk.z)) continue;
                    Holder<Structure> s = generated(level, gen, set, chunk);
                    if (s == null || !wanted(s)) continue;
                    ResourceLocation id = s.unwrapKey().orElseThrow().location();
                    if (!used.add(id)) continue;
                    BlockPos pos = chunk.getMiddleBlockPosition(0);
                    found.add(new Option(id, pos, biomeAt(level, pos)));
                    break;
                }
            }
        }
        return found;
    }

    // surface biome, computed from the generator without loading the chunk
    private static ResourceLocation biomeAt(ServerLevel level, BlockPos pos) {
        var source = level.getChunkSource();
        int y = source.getGenerator().getBaseHeight(pos.getX(), pos.getZ(),
                Heightmap.Types.WORLD_SURFACE_WG, level, source.randomState());
        return source.getGenerator().getBiomeSource()
                .getNoiseBiome(pos.getX() >> 2, y >> 2, pos.getZ() >> 2, source.randomState().sampler())
                .unwrapKey().map(key -> key.location())
                .orElse(ResourceLocation.withDefaultNamespace("plains"));
    }

    // same weighted pick that world generation does for this chunk
    private static Holder<Structure> generated(ServerLevel level, ChunkGeneratorStructureState gen,
                                               StructureSet set, ChunkPos chunk) {
        List<StructureSet.StructureSelectionEntry> list = new ArrayList<>(set.structures());
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureSeed(gen.getLevelSeed(), chunk.x, chunk.z);
        int total = 0;
        for (StructureSet.StructureSelectionEntry entry : list) total += entry.weight();
        boolean single = list.size() == 1;
        while (!list.isEmpty()) {
            int index = 0;
            if (!single) {
                int roll = random.nextInt(total);
                for (StructureSet.StructureSelectionEntry entry : list) {
                    roll -= entry.weight();
                    if (roll < 0) break;
                    index++;
                }
            }
            StructureSet.StructureSelectionEntry entry = list.remove(index);
            total -= entry.weight();
            Structure structure = entry.structure().value();
            if (structure.generate(level.registryAccess(), level.getChunkSource().getGenerator(),
                    level.getChunkSource().getGenerator().getBiomeSource(),
                    level.getChunkSource().randomState(), level.getStructureManager(),
                    gen.getLevelSeed(), chunk, 0, level, structure.biomes()::contains).isValid()) {
                return entry.structure();
            }
        }
        return null;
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
}
