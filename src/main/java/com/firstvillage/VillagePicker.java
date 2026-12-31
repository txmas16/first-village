package com.firstvillage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class VillagePicker {
    public record Option(Identifier id, BlockPos pos, Identifier biome) {}

    // one small file in the world folder: "done", or the pending spawn position
    private static Path marker(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("firstvillage.txt");
    }

    private static void mark(MinecraftServer server, String text) {
        try {
            Files.writeString(marker(server), text);
        } catch (IOException e) {
            System.err.println("[First Village] Could not save: " + e);
        }
    }

    static void onStarted(MinecraftServer server) {
        if (server.isDedicatedServer()) return;
        ServerLevel level = server.overworld();
        if (Files.exists(marker(server)) || level.getGameTime() > 200) return;
        if (!level.structureManager().shouldGenerateStructures()) return;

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
            mark(server, "done"); // keep the vanilla spawn and don't ask again
            return;
        }
        if (index < 0 || index >= found.size()) return;

        BlockPos pos = safeSpot(level, found.get(index).pos());
        level.setRespawnData(LevelData.RespawnData.of(level.dimension(), pos, 0, 0));
        level.getGameRules().set(GameRules.RESPAWN_RADIUS, 0, server);
        mark(server, Long.toString(pos.asLong()));
    }

    static void onJoin(MinecraftServer server, ServerPlayer player) {
        try {
            if (!Files.exists(marker(server))) return;
            String text = Files.readString(marker(server)).trim();
            if (text.equals("done")) return;
            BlockPos spawn = BlockPos.of(Long.parseLong(text));
            player.teleportTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5);
            mark(server, "done");
        } catch (IOException | NumberFormatException e) {
            System.err.println("[First Village] Could not move the player: " + e);
        }
    }

    private static boolean wanted(Holder<Structure> h) {
        return h.unwrapKey().map(key -> {
            Identifier id = key.identifier();
            boolean match = h.is(StructureTags.VILLAGE)
                    || FirstVillage.keywords.stream().anyMatch(k -> id.getPath().contains(k))
                    || FirstVillage.extra.contains(id.toString());
            return match && !FirstVillage.excluded.contains(id.toString());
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
        Random random = new Random();
        ChunkPos center = ChunkPos.containing(level.getRespawnData().pos());
        long end = System.currentTimeMillis() + FirstVillage.searchSeconds * 1000L;
        // keeps trying until there are 3 or time runs out
        for (int pass = 0; !sets.isEmpty() && found.size() < 3 && System.currentTimeMillis() < end; pass++) {
            boolean allowRepeat = pass >= 3; // a repeated type is better than a missing card
            Collections.shuffle(sets);
            for (StructureSet set : sets) {
                if (found.size() >= 3 || System.currentTimeMillis() > end) break;
                RandomSpreadStructurePlacement p = (RandomSpreadStructurePlacement) set.placement();
                for (int attempt = 0; attempt < 80 && System.currentTimeMillis() < end; attempt++) {
                    int range = p.spacing() * 6;
                    ChunkPos chunk = p.getPotentialStructureChunk(gen.getLevelSeed(),
                            center.x() + random.nextInt(range * 2 + 1) - range,
                            center.z() + random.nextInt(range * 2 + 1) - range);
                    if (!p.isStructureChunk(gen, chunk.x(), chunk.z())) continue;
                    BlockPos pos = chunk.getMiddleBlockPosition(0);
                    if (found.stream().anyMatch(o -> o.pos().equals(pos))) continue;
                    Holder<Structure> s = generated(level, gen, set, chunk);
                    if (s == null || !wanted(s)) continue;
                    Identifier id = s.unwrapKey().orElseThrow().identifier();
                    if (!allowRepeat && found.stream().anyMatch(o -> o.id().equals(id))) continue;
                    found.add(new Option(id, pos, biomeAt(level, pos)));
                    break;
                }
            }
        }
        return found;
    }

    // surface biome, computed from the generator without loading the chunk
    private static Identifier biomeAt(ServerLevel level, BlockPos pos) {
        var source = level.getChunkSource();
        int y = source.getGenerator().getBaseHeight(pos.getX(), pos.getZ(),
                Heightmap.Types.WORLD_SURFACE_WG, level, source.randomState());
        return level.getUncachedNoiseBiome(pos.getX() >> 2, y >> 2, pos.getZ() >> 2)
                .unwrapKey().map(key -> key.identifier())
                .orElse(Identifier.withDefaultNamespace("plains"));
    }

    // same weighted pick that world generation does for this chunk
    private static Holder<Structure> generated(ServerLevel level, ChunkGeneratorStructureState gen,
                                               StructureSet set, ChunkPos chunk) {
        List<StructureSet.StructureSelectionEntry> list = new ArrayList<>(set.structures());
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureSeed(gen.getLevelSeed(), chunk.x(), chunk.z());
        int total = 0;
        for (StructureSet.StructureSelectionEntry entry : list) total += entry.weight();
        boolean single = list.size() == 1;
        // 26.3 needs a climate sampler to check the biome of a structure
        var sampler = level.getChunkSource().randomState().createClimateSampler(
                net.minecraft.world.level.levelgen.densityfunction.SamplerContext.builder().enableCaches().build());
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
            if (structure.generate(entry.structure(), level.dimension(), level.registryAccess(), level.getChunkSource().getGenerator(),
                    level.getChunkSource().getGenerator().getBiomeSource(),
                    sampler, level.getChunkSource().randomState(), level.getStructureTemplateManager(),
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
