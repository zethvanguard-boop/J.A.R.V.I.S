package com.jarvis.client.hud;

import com.jarvis.JarvisMod;
import com.jarvis.item.JarvisGlassesItem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.mob.Angerable;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Press B: voice line, mob counts, villager/pillager finder, ores, drops, biomes, and tracer lines. */
public final class PerimeterScan {
    private static final int DURATION = 300; // ticks the scan stays on screen (15 s)
    private static final int RANGE = 64;

    public static boolean active = false;
    private static int age = 0;

    private static int total, hostile, neutral, passive;
    private static LivingEntity villager, pillager, nearestHostile;
    private static List<ItemEntity> drops = new ArrayList<>();
    private static List<OreGroup> ores = new ArrayList<>();
    private static List<BiomeHit> biomes = new ArrayList<>();

    private record OreGroup(String name, int count, XRay.OreHit nearest) {}
    private record BiomeHit(String name, BlockPos pos) {}

    private PerimeterScan() {}

    // ------------------------------------------------------------ start / tick

    public static void start(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        ClientWorld w = mc.world;
        if (p == null || w == null) return;

        mc.getSoundManager().play(PositionedSoundInstance.master(JarvisMod.JARVIS_SCAN_SOUND, 1.0f, 1.0f));

        total = hostile = neutral = passive = 0;
        villager = pillager = nearestHostile = null;
        double vd = Double.MAX_VALUE, pd = Double.MAX_VALUE, hd = Double.MAX_VALUE;

        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class,
                p.getBoundingBox().expand(RANGE), en -> en != p && en.isAlive())) {
            total++;
            boolean monster = e.getType().getSpawnGroup() == SpawnGroup.MONSTER;
            if (monster) hostile++;
            else if (e instanceof Angerable) neutral++;
            else passive++;

            double d = p.squaredDistanceTo(e);
            if (e instanceof VillagerEntity && d < vd) { vd = d; villager = e; }
            if (e instanceof PillagerEntity && d < pd) { pd = d; pillager = e; }
            if (monster && d < hd) { hd = d; nearestHostile = e; }
        }

        drops = new ArrayList<>(w.getEntitiesByClass(ItemEntity.class,
                p.getBoundingBox().expand(32), ie -> ie.isAlive()));

        // ores (all types, 24 blocks)
        Map<String, Integer> counts = new HashMap<>();
        Map<String, XRay.OreHit> near = new HashMap<>();
        Map<String, Double> nearDist = new HashMap<>();
        for (XRay.OreHit h : XRay.scanAround(mc, 24, 4000)) {
            String name = XRay.oreName(h.block());
            counts.merge(name, 1, Integer::sum);
            double dx = h.pos().getX() + 0.5 - p.getX();
            double dy = h.pos().getY() + 0.5 - p.getY();
            double dz = h.pos().getZ() + 0.5 - p.getZ();
            double d = dx * dx + dy * dy + dz * dz;
            if (d < nearDist.getOrDefault(name, Double.MAX_VALUE)) {
                nearDist.put(name, d);
                near.put(name, h);
            }
        }
        ores = new ArrayList<>();
        for (String name : counts.keySet()) ores.add(new OreGroup(name, counts.get(name), near.get(name)));
        ores.sort(Comparator.comparingDouble(g -> nearDist.get(g.name())));

        // biomes (sampled every 16 blocks inside loaded chunks)
        int radius = Math.min(mc.options.getViewDistance().getValue() * 16, 192);
        Map<String, BlockPos> bPos = new HashMap<>();
        Map<String, Double> bDist = new HashMap<>();
        for (int dx = -radius; dx <= radius; dx += 16) {
            for (int dz = -radius; dz <= radius; dz += 16) {
                BlockPos s = new BlockPos(p.getBlockX() + dx, p.getBlockY(), p.getBlockZ() + dz);
                if (!w.getChunkManager().isChunkLoaded(s.getX() >> 4, s.getZ() >> 4)) continue;
                String name = w.getBiome(s).getKey()
                        .map(k -> k.getValue().getPath().replace('_', ' ').toUpperCase(Locale.ROOT))
                        .orElse("UNKNOWN");
                double d = (double) dx * dx + (double) dz * dz;
                if (d < bDist.getOrDefault(name, Double.MAX_VALUE)) {
                    bDist.put(name, d);
                    bPos.put(name, s);
                }
            }
        }
        biomes = new ArrayList<>();
        for (String name : bPos.keySet()) biomes.add(new BiomeHit(name, bPos.get(name)));
        biomes.sort(Comparator.comparingDouble(b -> bDist.get(b.name())));

        active = true;
        age = 0;
    }

    public static void tick(MinecraftClient mc) {
        if (!active) return;
        if (mc.player == null || mc.world == null || !JarvisGlassesItem.isWearing(mc.player)) {
            active = false;
            return;
        }
        age++;
        if (age >= DURATION) active = false;
    }

    // ------------------------------------------------------------ HUD panel

    public static void drawPanel(DrawContext ctx, TextRenderer tr, MinecraftClient mc, int sw, int sh, float f) {
        if (!active || mc.player == null) return;
        float a = f * MathHelper.clamp((DURATION - age) / 40f, 0f, 1f);
        if (a < 0.1f) return;

        ClientPlayerEntity p = mc.player;
        List<JarvisHud.Line> ls = new ArrayList<>();
        ls.add(new JarvisHud.Line("PERIMETER SCAN", JarvisHud.TITLE));
        ls.add(new JarvisHud.Line("MOBS: " + total + " (H" + hostile + " N" + neutral + " P" + passive + ")", JarvisHud.TEXT));
        ls.add(entityLine("VILLAGER", villager, p, 0xFFFFD83A));
        ls.add(entityLine("PILLAGER", pillager, p, JarvisHud.BAD));
        ls.add(entityLine("HOSTILE", nearestHostile, p, JarvisHud.BAD));

        int items = 0;
        for (ItemEntity ie : drops) if (ie.isAlive()) items += ie.getStack().getCount();
        ls.add(new JarvisHud.Line("DROPS: " + items + " ITEMS", JarvisHud.TEXT));

        ls.add(new JarvisHud.Line("ORES: " + (ores.isEmpty() ? "NONE" : ores.size() + " TYPES"), JarvisHud.TEXT));
        for (int i = 0; i < Math.min(4, ores.size()); i++) {
            OreGroup g = ores.get(i);
            BlockPos bp = g.nearest().pos();
            ls.add(new JarvisHud.Line(" " + g.name() + " x" + g.count() + " " + distDir(p, bp.getX() + 0.5, bp.getZ() + 0.5, bp.getY() + 0.5),
                    0xFF000000 | g.nearest().rgb()));
        }

        ls.add(new JarvisHud.Line("BIOMES:", JarvisHud.TEXT));
        for (int i = 0; i < Math.min(4, biomes.size()); i++) {
            BiomeHit b = biomes.get(i);
            ls.add(new JarvisHud.Line(" " + b.name() + " " + distDir(p, b.pos().getX() + 0.5, b.pos().getZ() + 0.5, p.getY()),
                    JarvisHud.TEXT));
        }

        int w = 142;
        int h = ls.size() * 8 + 8;
        JarvisHud.drawPanel(ctx, tr, sw - 6 - w, sh - h - 6, w, ls, a);
    }

    private static JarvisHud.Line entityLine(String label, LivingEntity e, ClientPlayerEntity p, int color) {
        if (e == null || !e.isAlive()) return new JarvisHud.Line(label + ": NOT FOUND", JarvisHud.TEXT);
        return new JarvisHud.Line(label + ": " + distDir(p, e.getX(), e.getZ(), e.getY()), color);
    }

    private static String distDir(ClientPlayerEntity p, double x, double z, double y) {
        double dx = x - p.getX();
        double dz = z - p.getZ();
        double dy = y - p.getY();
        long dist = Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz));
        return dist + "m " + Tracers.dir(dx, dz);
    }

    // ------------------------------------------------------------ world lines

    public static void render(WorldRenderContext context) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!active || mc.player == null || !JarvisGlassesItem.isWearing(mc.player)) return;

        float td = context.tickDelta();
        Vec3d cam = context.camera().getPos();
        ClientPlayerEntity p = mc.player;
        float fade = MathHelper.clamp((DURATION - age) / 40f, 0f, 1f);

        Vec3d from = p.getRotationVec(td).multiply(0.8).add(0, -0.3, 0); // camera-relative start
        List<Tracers.Seg> segs = new ArrayList<>();

        addEntity(segs, villager, from, cam, td, 0xFFD83A, fade);
        addEntity(segs, pillager, from, cam, td, 0xFF4040, fade);
        addEntity(segs, nearestHostile, from, cam, td, 0xFF8A33, fade);

        int n = 0;
        for (ItemEntity ie : drops) {
            if (!ie.isAlive()) continue;
            if (n++ >= 10) break;
            addEntity(segs, ie, from, cam, td, 0xFFFFFF, fade * 0.8f);
        }
        for (int i = 0; i < Math.min(6, ores.size()); i++) {
            XRay.OreHit h = ores.get(i).nearest();
            Vec3d to = new Vec3d(h.pos().getX() + 0.5, h.pos().getY() + 0.5, h.pos().getZ() + 0.5).subtract(cam);
            segs.add(new Tracers.Seg(from, to, h.rgb(), fade, fade * 0.6f));
        }

        // expanding pulse ring at the start of the scan
        if (age < 50) {
            Vec3d c = p.getLerpedPos(td).add(0, 0.1, 0).subtract(cam);
            double r = 1 + age / 50.0 * 40.0;
            float a = 1f - age / 50f;
            int steps = 48;
            for (int i = 0; i < steps; i++) {
                double a1 = Math.PI * 2 * i / steps;
                double a2 = Math.PI * 2 * (i + 1) / steps;
                Vec3d p1 = c.add(Math.cos(a1) * r, 0, Math.sin(a1) * r);
                Vec3d p2 = c.add(Math.cos(a2) * r, 0, Math.sin(a2) * r);
                segs.add(new Tracers.Seg(p1, p2, 0x39E8F5, a, a));
            }
        }
        Tracers.flush(context, segs);
    }

    private static void addEntity(List<Tracers.Seg> segs, Entity e, Vec3d from, Vec3d cam,
                                  float td, int rgb, float alpha) {
        if (e == null || !e.isAlive()) return;
        Vec3d to = e.getLerpedPos(td).add(0, e.getHeight() * 0.5, 0).subtract(cam);
        segs.add(new Tracers.Seg(from, to, rgb, alpha, alpha * 0.6f));
    }
}
