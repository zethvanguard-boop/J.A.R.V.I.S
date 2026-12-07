package com.jarvis.client.hud;

import com.jarvis.JarvisMod;
import com.jarvis.item.JarvisGlassesItem;
import com.jarvis.client.JarvisClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.Angerable;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Draws the J.A.R.V.I.S overlay while the glasses are worn. */
public final class JarvisHud {
    static final int BG = 0xB0071A24;
    static final int BORDER = 0xFF39E8F5;
    static final int TITLE = 0xFF8EF6FF;
    static final int TEXT = 0xFFC8F7FB;
    static final int GOOD = 0xFF55FF77;
    static final int WARN = 0xFFFFCC33;
    static final int BAD = 0xFFFF5555;

    private static final float S = 0.75f; // text scale
    private static final int LH = 8;      // line height

    private static final Minimap MINIMAP = new Minimap();
    private static int bootTicks = 0;
    private static int tickCount = 0;
    private static LivingEntity nearest = null;

    record Line(String text, int color) {}

    private JarvisHud() {}

    // ------------------------------------------------------------ state

    public static boolean isActive(MinecraftClient mc) {
        return mc.player != null && mc.world != null
                && JarvisClient.hudEnabled
                && JarvisGlassesItem.isWearing(mc.player);
    }

    public static void tick(MinecraftClient mc) {
        if (!isActive(mc)) {
            bootTicks = 0;
            nearest = null;
            return;
        }
        bootTicks++;
        if (bootTicks == 1) {
            mc.getSoundManager().play(PositionedSoundInstance.master(JarvisMod.JARVIS_ONLINE_SOUND, 1.0f, 1.0f));
        }
        tickCount++;
        MINIMAP.tick(mc);
        if (tickCount % 5 == 0) nearest = findNearest(mc);
    }

    // ------------------------------------------------------------ render

    public static void render(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!isActive(mc) || mc.options.hudHidden) return;

        TextRenderer tr = mc.textRenderer;
        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();

        if (bootTicks < 45) drawBoot(ctx, tr, sw);

        float f = MathHelper.clamp((bootTicks - 10) / 25f, 0f, 1f);
        if (f < 0.2f) return;

        int leftBottom = drawTerrain(ctx, tr, mc, 6, 6, f);
        drawEnvironment(ctx, tr, mc, 6, leftBottom + 4, f);
        drawStatus(ctx, tr, mc, sw, f);
        DropScan.drawPanel(ctx, tr, mc, sw, f);
        PerimeterScan.drawPanel(ctx, tr, mc, sw, sh, f);
        drawTarget(ctx, tr, mc, sw, sh, tickDelta, f);
    }

    private static void drawBoot(DrawContext ctx, TextRenderer tr, int sw) {
        String full = "J.A.R.V.I.S ONLINE";
        int shown = Math.min(full.length(), (int) (bootTicks / 1.5f));
        float alpha = bootTicks < 30 ? 1f : (45 - bootTicks) / 15f;
        if (alpha < 0.1f) return;
        float scale = 1.5f;
        float w = tr.getWidth(full) * scale;
        text(ctx, tr, full.substring(0, shown), (sw - w) / 2f, 24, fade(TITLE, alpha), scale);
    }

    private static int drawTerrain(DrawContext ctx, TextRenderer tr, MinecraftClient mc, int x, int y, float f) {
        ClientPlayerEntity p = mc.player;
        int w = Minimap.SIZE + 16;
        int h = Minimap.SIZE + 38;

        ctx.fill(x, y, x + w, y + h, fade(BG, f));
        ctx.drawBorder(x, y, w, h, fade(BORDER, f));

        String label = "TERRAIN SCAN: ";
        text(ctx, tr, label, x + 4, y + 4, fade(TITLE, f), S);
        text(ctx, tr, "ACTIVE", x + 4 + tr.getWidth(label) * S, y + 4, fade(GOOD, f), S);
        String biome = biomeName(mc) + " (" + p.getHorizontalFacing().name().charAt(0) + ")";
        text(ctx, tr, tr.trimToWidth(biome, (int) ((w - 8) / S)), x + 4, y + 12, fade(TEXT, f), S);

        MINIMAP.draw(ctx, mc, x + 8, y + 22, f);

        String coords = String.format(Locale.ROOT, "X:%d Y:%d Z:%d", p.getBlockX(), p.getBlockY(), p.getBlockZ());
        text(ctx, tr, coords, x + 4, y + 22 + Minimap.SIZE + 4, fade(TITLE, f), S);
        return y + h;
    }

    private static void drawEnvironment(DrawContext ctx, TextRenderer tr, MinecraftClient mc, int x, int y, float f) {
        ClientPlayerEntity p = mc.player;
        int light = mc.world.getLightLevel(p.getBlockPos());
        boolean day = mc.world.getTimeOfDay() % 24000L < 12500L;

        List<Line> lines = new ArrayList<>();
        lines.add(new Line("ENVIRONMENT SCAN", TITLE));
        lines.add(new Line("LIGHT: " + light + (day ? " (DAY)" : " (NIGHT)"), TEXT));
        lines.add(new Line("BIOME: " + biomeName(mc), TEXT));
        lines.add(new Line("NEAREST MOB:", TEXT));
        if (nearest != null && nearest.isAlive()) {
            String name = nearest.getName().getString().toUpperCase(Locale.ROOT);
            lines.add(new Line(" " + name + " @ " + Math.round(p.distanceTo(nearest)) + "m", WARN));
        } else {
            lines.add(new Line(" NONE", TEXT));
        }
        drawPanel(ctx, tr, x, y, Minimap.SIZE + 16, lines, f);
    }

    private static void drawStatus(DrawContext ctx, TextRenderer tr, MinecraftClient mc, int sw, float f) {
        ClientPlayerEntity p = mc.player;
        List<Line> lines = new ArrayList<>();
        lines.add(new Line("PLAYER STATUS", TITLE));
        lines.add(new Line("ARMOR: " + p.getArmor(), TEXT));
        boolean xray = XRay.isOn(mc);
        lines.add(new Line(xray ? "X-RAY: ON (" + XRay.oreCount() + " ORES)" : "X-RAY: OFF [X]", xray ? GOOD : TEXT));

        lines.add(new Line("POTION EFFECTS:", TEXT));
        List<StatusEffectInstance> effects = new ArrayList<>(p.getStatusEffects());
        if (effects.isEmpty()) {
            lines.add(new Line(" NONE", TEXT));
        } else {
            for (int i = 0; i < Math.min(3, effects.size()); i++) {
                StatusEffectInstance e = effects.get(i);
                String name = e.getEffectType().getName().getString().toUpperCase(Locale.ROOT);
                int secs = e.getDuration() / 20;
                lines.add(new Line(String.format(Locale.ROOT, " %s %d (%d:%02d)",
                        name, e.getAmplifier() + 1, secs / 60, secs % 60), GOOD));
            }
            if (effects.size() > 3) lines.add(new Line(" +" + (effects.size() - 3) + " MORE", TEXT));
        }

        lines.add(new Line("HOTBAR:", TEXT));
        boolean any = false;
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.getInventory().getStack(i);
            if (s.isEmpty()) continue;
            any = true;
            String n = s.getName().getString().toUpperCase(Locale.ROOT);
            lines.add(new Line(" " + n + (s.getCount() > 1 ? " x" + s.getCount() : ""), TEXT));
        }
        if (!any) lines.add(new Line(" EMPTY", TEXT));

        int w = 112;
        drawPanel(ctx, tr, sw - 6 - w, 6, w, lines, f);
    }

    private static void drawTarget(DrawContext ctx, TextRenderer tr, MinecraftClient mc,
                                   int sw, int sh, float tickDelta, float f) {
        int cx = sw / 2;
        int cy = sh / 2;
        LivingEntity t = findTarget(mc, tickDelta);

        int c = t == null ? fade(BORDER, f * 0.5f) : fade(typeColor(t), f);
        int r = t == null ? 12 : 22;
        int len = t == null ? 4 : 7;

        // corner brackets
        ctx.fill(cx - r, cy - r, cx - r + len, cy - r + 1, c);
        ctx.fill(cx - r, cy - r, cx - r + 1, cy - r + len, c);
        ctx.fill(cx + r - len, cy - r, cx + r, cy - r + 1, c);
        ctx.fill(cx + r - 1, cy - r, cx + r, cy - r + len, c);
        ctx.fill(cx - r, cy + r - 1, cx - r + len, cy + r, c);
        ctx.fill(cx - r, cy + r - len, cx - r + 1, cy + r, c);
        ctx.fill(cx + r - len, cy + r - 1, cx + r, cy + r, c);
        ctx.fill(cx + r - 1, cy + r - len, cx + r, cy + r, c);

        // scan lines either side of the crosshair
        int lc = fade(BORDER, f * 0.45f);
        ctx.fill(cx - 90, cy, cx - 30, cy + 1, lc);
        ctx.fill(cx + 30, cy, cx + 90, cy + 1, lc);

        if (t == null) {
            List<Line> bl = BlockScan.lines(mc, tickDelta);
            if (bl != null) drawPanel(ctx, tr, cx - 66, cy + r + 10, 132, bl, f);
            return;
        }

        ClientPlayerEntity p = mc.player;
        float hp = t.getHealth();
        float max = t.getMaxHealth();
        float ratio = max <= 0 ? 0 : hp / max;
        int hc = ratio > 0.6f ? GOOD : ratio > 0.3f ? WARN : BAD;

        List<Line> lines = new ArrayList<>();
        lines.add(new Line("TARGET: " + t.getName().getString().toUpperCase(Locale.ROOT), TITLE));
        lines.add(new Line("TYPE: " + typeName(t), typeColor(t)));
        lines.add(new Line(String.format(Locale.ROOT, "HEALTH: %.0f/%.0f HP", hp, max), hc));
        lines.add(new Line(String.format(Locale.ROOT, "DISTANCE: %.0fm", p.distanceTo(t)), TEXT));
        lines.add(new Line(String.format(Locale.ROOT, "COORD: X:%d Y:%d Z:%d",
                t.getBlockX(), t.getBlockY(), t.getBlockZ()), TEXT));
        drawPanel(ctx, tr, cx - 66, cy + r + 10, 132, lines, f);
    }

    // ------------------------------------------------------------ helpers

    private static LivingEntity findTarget(MinecraftClient mc, float tickDelta) {
        ClientPlayerEntity p = mc.player;
        double range = 64.0;
        Vec3d start = p.getCameraPosVec(tickDelta);
        Vec3d dir = p.getRotationVec(tickDelta);
        Vec3d end = start.add(dir.multiply(range));

        double limitSq = range * range;
        HitResult blockHit = p.raycast(range, tickDelta, false);
        if (blockHit.getType() != HitResult.Type.MISS) {
            limitSq = blockHit.getPos().squaredDistanceTo(start);
        }

        Box box = p.getBoundingBox().stretch(dir.multiply(range)).expand(1.0);
        EntityHitResult hit = ProjectileUtil.raycast(p, start, end, box,
                (Entity e) -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator(), limitSq);
        if (hit != null && hit.getEntity() instanceof LivingEntity living) return living;
        return null;
    }

    private static LivingEntity findNearest(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        LivingEntity best = null;
        double bestSq = Double.MAX_VALUE;
        for (LivingEntity e : mc.world.getEntitiesByClass(LivingEntity.class,
                p.getBoundingBox().expand(64), en -> en != p && en.isAlive())) {
            double d = p.squaredDistanceTo(e);
            if (d < bestSq) {
                bestSq = d;
                best = e;
            }
        }
        return best;
    }

    private static String typeName(LivingEntity e) {
        if (e.getType().getSpawnGroup() == SpawnGroup.MONSTER) return "HOSTILE";
        if (e instanceof Angerable) return "NEUTRAL";
        return "PASSIVE";
    }

    public static int typeColor(LivingEntity e) {
        return switch (typeName(e)) {
            case "HOSTILE" -> BAD;
            case "NEUTRAL" -> WARN;
            default -> GOOD;
        };
    }

    private static String biomeName(MinecraftClient mc) {
        BlockPos pos = mc.player.getBlockPos();
        return mc.world.getBiome(pos).getKey()
                .map(k -> k.getValue().getPath().replace('_', ' ').toUpperCase(Locale.ROOT))
                .orElse("UNKNOWN");
    }

    static int drawPanel(DrawContext ctx, TextRenderer tr, int x, int y, int w, List<Line> lines, float f) {
        int h = lines.size() * LH + 8;
        ctx.fill(x, y, x + w, y + h, fade(BG, f));
        ctx.drawBorder(x, y, w, h, fade(BORDER, f));
        int ty = y + 4;
        for (Line l : lines) {
            text(ctx, tr, tr.trimToWidth(l.text(), (int) ((w - 8) / S)), x + 4, ty, fade(l.color(), f), S);
            ty += LH;
        }
        return h;
    }

    private static void text(DrawContext ctx, TextRenderer tr, String s, float x, float y, int color, float scale) {
        MatrixStack m = ctx.getMatrices();
        m.push();
        m.translate(x, y, 0);
        m.scale(scale, scale, 1f);
        ctx.drawText(tr, s, 0, 0, color, false);
        m.pop();
    }

    /** Multiplies the alpha channel of an ARGB colour by f (0..1). */
    public static int fade(int argb, float f) {
        int a = Math.round(((argb >>> 24) & 0xFF) * MathHelper.clamp(f, 0f, 1f));
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
