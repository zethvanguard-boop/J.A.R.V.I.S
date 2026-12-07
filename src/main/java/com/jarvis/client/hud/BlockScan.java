package com.jarvis.client.hud;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Always-on scan status for the ore or tree you are looking at. */
final class BlockScan {
    private static final int VEIN_LIMIT = 64;
    private static final int TREE_LIMIT = 600;

    private static BlockPos cachedPos = null;
    private static long cachedTime = -1000;
    private static List<JarvisHud.Line> cachedLines = null;

    private BlockScan() {}

    /** Panel lines for the targeted block, or null if it is not an ore or a tree. */
    static List<JarvisHud.Line> lines(MinecraftClient mc, float tickDelta) {
        ClientPlayerEntity p = mc.player;
        ClientWorld w = mc.world;
        if (p == null || w == null) return null;

        HitResult hit = p.raycast(24.0, tickDelta, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            cachedPos = null;
            return null;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();

        long now = w.getTime();
        if (!pos.equals(cachedPos) || now - cachedTime > 40) {
            cachedLines = compute(w, pos);
            cachedPos = pos;
            cachedTime = now;
        }
        if (cachedLines == null) return null;

        List<JarvisHud.Line> out = new ArrayList<>(cachedLines);
        double dx = pos.getX() + 0.5 - p.getX();
        double dy = pos.getY() + 0.5 - p.getY();
        double dz = pos.getZ() + 0.5 - p.getZ();
        out.add(new JarvisHud.Line(String.format(Locale.ROOT, "DISTANCE: %.0fm",
                Math.sqrt(dx * dx + dy * dy + dz * dz)), JarvisHud.TEXT));
        out.add(new JarvisHud.Line("COORD: X:" + pos.getX() + " Y:" + pos.getY() + " Z:" + pos.getZ(), JarvisHud.TEXT));
        return out;
    }

    private static List<JarvisHud.Line> compute(ClientWorld w, BlockPos pos) {
        BlockState state = w.getBlockState(pos);
        Block block = state.getBlock();

        Integer oreRgb = XRay.oreColorOf(block);
        if (oreRgb != null) {
            int vein = countConnected(w, pos, block);
            List<JarvisHud.Line> ls = new ArrayList<>();
            ls.add(new JarvisHud.Line("ORE SCAN", JarvisHud.TITLE));
            ls.add(new JarvisHud.Line("TYPE: " + XRay.oreName(block), 0xFF000000 | oreRgb));
            ls.add(new JarvisHud.Line("VEIN SIZE: " + vein + (vein >= VEIN_LIMIT ? "+" : ""), JarvisHud.TEXT));
            return ls;
        }

        if (state.isIn(BlockTags.LOGS) || state.isIn(BlockTags.LEAVES)) {
            return scanTree(w, pos);
        }
        return null;
    }

    private static int countConnected(ClientWorld w, BlockPos start, Block block) {
        Set<Long> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start.asLong());
        int count = 0;
        while (!queue.isEmpty() && count < VEIN_LIMIT) {
            BlockPos cur = queue.poll();
            count++;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos n = cur.add(dx, dy, dz);
                        if (!seen.add(n.asLong())) continue;
                        if (w.getBlockState(n).isOf(block)) queue.add(n);
                    }
                }
            }
        }
        return count;
    }

    private static List<JarvisHud.Line> scanTree(ClientWorld w, BlockPos start) {
        Set<Long> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start.asLong());

        int logs = 0, leaves = 0, visited = 0;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        Block species = null;

        while (!queue.isEmpty() && visited < TREE_LIMIT) {
            BlockPos cur = queue.poll();
            visited++;
            BlockState s = w.getBlockState(cur);
            if (s.isIn(BlockTags.LOGS)) {
                logs++;
                if (species == null) species = s.getBlock();
                minY = Math.min(minY, cur.getY());
                maxY = Math.max(maxY, cur.getY());
            } else {
                leaves++;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos n = cur.add(dx, dy, dz);
                        if (!seen.add(n.asLong())) continue;
                        BlockState ns = w.getBlockState(n);
                        if (ns.isIn(BlockTags.LOGS) || ns.isIn(BlockTags.LEAVES)) queue.add(n);
                    }
                }
            }
        }

        String name = "UNKNOWN";
        if (species != null) {
            name = Registries.BLOCK.getId(species).getPath()
                    .replace("stripped_", "").replace("_log", "").replace("_wood", "")
                    .replace("_stem", "").replace("_hyphae", "").replace('_', ' ')
                    .toUpperCase(Locale.ROOT);
        }
        String more = visited >= TREE_LIMIT ? "+" : "";
        List<JarvisHud.Line> ls = new ArrayList<>();
        ls.add(new JarvisHud.Line("TREE SCAN", JarvisHud.TITLE));
        ls.add(new JarvisHud.Line("SPECIES: " + name, JarvisHud.GOOD));
        if (logs > 0) {
            ls.add(new JarvisHud.Line("HEIGHT: " + (maxY - minY + 1) + "  LOGS: " + logs + more, JarvisHud.TEXT));
        } else {
            ls.add(new JarvisHud.Line("LOGS: NONE FOUND", JarvisHud.TEXT));
        }
        ls.add(new JarvisHud.Line("LEAVES: " + leaves + more, JarvisHud.TEXT));
        return ls;
    }
}
