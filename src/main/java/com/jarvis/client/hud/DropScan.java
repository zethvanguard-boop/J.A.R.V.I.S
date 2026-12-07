package com.jarvis.client.hud;

import com.jarvis.item.JarvisGlassesItem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Automatically scans fresh item drops (for example rotten flesh after killing a zombie). */
public final class DropScan {
    private static List<ItemEntity> drops = new ArrayList<>();
    private static int ticks = 0;

    private static class Group {
        int count;
        boolean food;
        ItemEntity nearest;
        double nearestSq = Double.MAX_VALUE;
    }

    private DropScan() {}

    public static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null || !JarvisGlassesItem.isWearing(mc.player)) {
            drops = new ArrayList<>();
            return;
        }
        ticks++;
        if (ticks % 5 != 0) return;
        ClientPlayerEntity p = mc.player;
        // only fresh drops (under 10 seconds old) within 16 blocks
        drops = new ArrayList<>(mc.world.getEntitiesByClass(ItemEntity.class,
                p.getBoundingBox().expand(16), e -> e.isAlive() && e.age < 200));
    }

    public static void drawPanel(DrawContext ctx, TextRenderer tr, MinecraftClient mc, int sw, float f) {
        if (drops.isEmpty() || mc.player == null) return;
        ClientPlayerEntity p = mc.player;

        Map<String, Group> groups = new LinkedHashMap<>();
        for (ItemEntity e : drops) {
            if (!e.isAlive()) continue;
            ItemStack s = e.getStack();
            String name = s.getName().getString().toUpperCase(Locale.ROOT);
            Group g = groups.computeIfAbsent(name, k -> new Group());
            g.count += s.getCount();
            g.food = s.isFood();
            double d = p.squaredDistanceTo(e);
            if (d < g.nearestSq) {
                g.nearestSq = d;
                g.nearest = e;
            }
        }
        if (groups.isEmpty()) return;

        List<JarvisHud.Line> ls = new ArrayList<>();
        ls.add(new JarvisHud.Line("DROP SCAN", JarvisHud.TITLE));
        int shown = 0;
        for (Map.Entry<String, Group> en : groups.entrySet()) {
            if (shown++ >= 4) break;
            Group g = en.getValue();
            double dx = g.nearest.getX() - p.getX();
            double dz = g.nearest.getZ() - p.getZ();
            long dist = Math.round(Math.sqrt(g.nearestSq));
            ls.add(new JarvisHud.Line(en.getKey() + " x" + g.count + (g.food ? " [FOOD] " : " ")
                    + dist + "m " + Tracers.dir(dx, dz), g.food ? JarvisHud.GOOD : JarvisHud.TEXT));
        }
        if (groups.size() > 4) ls.add(new JarvisHud.Line("+" + (groups.size() - 4) + " MORE", JarvisHud.TEXT));

        int w = 150;
        JarvisHud.drawPanel(ctx, tr, (sw - w) / 2, 6, w, ls, f);
    }

    public static void render(WorldRenderContext context) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (drops.isEmpty() || mc.player == null || !JarvisGlassesItem.isWearing(mc.player)) return;

        float td = context.tickDelta();
        Vec3d cam = context.camera().getPos();
        Vec3d from = mc.player.getRotationVec(td).multiply(0.8).add(0, -0.3, 0);

        List<Tracers.Seg> segs = new ArrayList<>();
        int n = 0;
        for (ItemEntity e : drops) {
            if (!e.isAlive()) continue;
            if (n++ >= 10) break;
            Vec3d to = e.getLerpedPos(td).add(0, 0.25, 0).subtract(cam);
            segs.add(new Tracers.Seg(from, to, 0xFFFFFF, 0.7f, 0.3f));
        }
        Tracers.flush(context, segs);
    }
}
