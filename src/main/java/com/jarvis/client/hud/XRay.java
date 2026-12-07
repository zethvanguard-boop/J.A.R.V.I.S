package com.jarvis.client.hud;

import com.jarvis.item.JarvisGlassesItem;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Glowing outlines for ores and mobs that show through walls while the glasses are worn. */
public final class XRay {
    public static boolean enabled = false;

    private static final int RADIUS = 20;       // ore scan radius in blocks
    private static final int MOB_RANGE = 48;    // mob scan range in blocks
    private static final int MAX_ORES = 3000;

    public record OreHit(BlockPos pos, int rgb, Block block) {}
    private record Draw(Box box, int rgb, float fillAlpha) {}

    private static final Map<Block, Integer> ORE_COLORS = new HashMap<>();
    private static List<OreHit> hits = new ArrayList<>();
    private static List<LivingEntity> mobs = new ArrayList<>();
    private static BlockPos lastScanPos = null;
    private static int ticks = 0;
    private static int lastScanTick = -100;

    private XRay() {}

    public static boolean isOn(MinecraftClient mc) {
        return enabled && mc.player != null && JarvisGlassesItem.isWearing(mc.player);
    }

    public static int oreCount() {
        return hits.size();
    }

    // ------------------------------------------------------------ scanning

    public static void tick(MinecraftClient mc) {
        if (!isOn(mc) || mc.world == null) {
            hits = new ArrayList<>();
            mobs = new ArrayList<>();
            lastScanPos = null;
            return;
        }
        ticks++;
        BlockPos p = mc.player.getBlockPos();
        boolean moved = lastScanPos == null || p.getSquaredDistance(lastScanPos) >= 9;
        int since = ticks - lastScanTick;
        if (since >= 10 && (moved || since >= 40)) {
            scanOres(mc);
            lastScanTick = ticks;
            lastScanPos = p;
        }
        if (ticks % 5 == 0) scanMobs(mc);
    }

    private static void scanOres(MinecraftClient mc) {
        hits = scanAround(mc, RADIUS, MAX_ORES);
    }

    /** Finds every ore block within the radius (loaded chunks only). */
    public static List<OreHit> scanAround(MinecraftClient mc, int radius, int cap) {
        if (ORE_COLORS.isEmpty()) buildOreColors();

        ClientWorld world = mc.world;
        BlockPos c = mc.player.getBlockPos();
        int minY = Math.max(world.getBottomY(), c.getY() - radius);
        int maxY = Math.min(world.getTopY() - 1, c.getY() + radius);

        List<OreHit> found = new ArrayList<>();
        BlockPos.Mutable m = new BlockPos.Mutable();

        outer:
        for (int x = c.getX() - radius; x <= c.getX() + radius; x++) {
            for (int z = c.getZ() - radius; z <= c.getZ() + radius; z++) {
                if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) continue;
                for (int y = minY; y <= maxY; y++) {
                    m.set(x, y, z);
                    BlockState state = world.getBlockState(m);
                    if (state.isAir()) continue;
                    Integer rgb = ORE_COLORS.get(state.getBlock());
                    if (rgb == null) continue;
                    found.add(new OreHit(m.toImmutable(), rgb, state.getBlock()));
                    if (found.size() >= cap) break outer;
                }
            }
        }
        return found;
    }

    /** Ore colour for a block, or null if it is not an ore. */
    static Integer oreColorOf(Block block) {
        if (ORE_COLORS.isEmpty()) buildOreColors();
        return ORE_COLORS.get(block);
    }

    /** "DIAMOND ORE" for both normal and deepslate variants. */
    static String oreName(Block block) {
        return block.getName().getString().toUpperCase(java.util.Locale.ROOT).replace("DEEPSLATE ", "");
    }

    private static void scanMobs(MinecraftClient mc) {
        mobs = new ArrayList<>(mc.world.getEntitiesByClass(LivingEntity.class,
                mc.player.getBoundingBox().expand(MOB_RANGE),
                e -> e != mc.player && e.isAlive()));
    }

    private static void buildOreColors() {
        for (Block block : Registries.BLOCK) {
            int rgb = oreColor(block.getDefaultState());
            if (rgb != 0) ORE_COLORS.put(block, rgb);
        }
    }

    private static int oreColor(BlockState s) {
        if (s.isIn(BlockTags.DIAMOND_ORES)) return 0x3DF5E8;
        if (s.isIn(BlockTags.EMERALD_ORES)) return 0x2EE86B;
        if (s.isIn(BlockTags.GOLD_ORES)) return 0xFCEE4B;
        if (s.isIn(BlockTags.IRON_ORES)) return 0xE8B796;
        if (s.isIn(BlockTags.COPPER_ORES)) return 0xE77C56;
        if (s.isIn(BlockTags.REDSTONE_ORES)) return 0xFF2A2A;
        if (s.isIn(BlockTags.LAPIS_ORES)) return 0x2F5BFF;
        if (s.isIn(BlockTags.COAL_ORES)) return 0xA0A0A0;
        if (s.isOf(Blocks.NETHER_QUARTZ_ORE)) return 0xF4F4F4;
        if (s.isOf(Blocks.ANCIENT_DEBRIS)) return 0xC8793F;
        return 0;
    }

    // ------------------------------------------------------------ rendering

    public static void render(WorldRenderContext context) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!isOn(mc) || mc.world == null) return;

        Vec3d cam = context.camera().getPos();
        float td = context.tickDelta();

        List<Draw> draws = new ArrayList<>();
        double maxDistSq = (RADIUS + 4.0) * (RADIUS + 4.0);
        for (OreHit h : hits) {
            BlockPos p = h.pos();
            if (cam.squaredDistanceTo(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) > maxDistSq) continue;
            Box box = new Box(p.getX(), p.getY(), p.getZ(), p.getX() + 1, p.getY() + 1, p.getZ() + 1);
            draws.add(new Draw(box.offset(-cam.x, -cam.y, -cam.z), h.rgb(), 0.28f));
        }
        for (LivingEntity e : mobs) {
            if (!e.isAlive()) continue;
            Vec3d shift = e.getLerpedPos(td).subtract(e.getPos());
            Box box = e.getBoundingBox().offset(shift).offset(-cam.x, -cam.y, -cam.z);
            draws.add(new Draw(box, JarvisHud.typeColor(e) & 0xFFFFFF, 0.15f));
        }
        if (draws.isEmpty()) return;

        Matrix4f mat = context.matrixStack().peek().getPositionMatrix();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();

        // translucent faces
        buf.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        for (Draw d : draws) fillBox(buf, mat, d.box(), d.rgb(), d.fillAlpha());
        tess.draw();

        // solid outlines
        RenderSystem.lineWidth(2.0f);
        buf.begin(VertexFormat.DrawMode.DEBUG_LINES, VertexFormats.POSITION_COLOR);
        for (Draw d : draws) outlineBox(buf, mat, d.box(), d.rgb());
        tess.draw();

        RenderSystem.lineWidth(1.0f);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void vtx(BufferBuilder b, Matrix4f m, double x, double y, double z, int rgb, float a) {
        b.vertex(m, (float) x, (float) y, (float) z)
                .color(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, a)
                .next();
    }

    private static void fillBox(BufferBuilder b, Matrix4f m, Box box, int rgb, float a) {
        double x1 = box.minX, y1 = box.minY, z1 = box.minZ;
        double x2 = box.maxX, y2 = box.maxY, z2 = box.maxZ;
        // bottom
        vtx(b, m, x1, y1, z1, rgb, a); vtx(b, m, x2, y1, z1, rgb, a); vtx(b, m, x2, y1, z2, rgb, a); vtx(b, m, x1, y1, z2, rgb, a);
        // top
        vtx(b, m, x1, y2, z1, rgb, a); vtx(b, m, x1, y2, z2, rgb, a); vtx(b, m, x2, y2, z2, rgb, a); vtx(b, m, x2, y2, z1, rgb, a);
        // north
        vtx(b, m, x1, y1, z1, rgb, a); vtx(b, m, x1, y2, z1, rgb, a); vtx(b, m, x2, y2, z1, rgb, a); vtx(b, m, x2, y1, z1, rgb, a);
        // south
        vtx(b, m, x1, y1, z2, rgb, a); vtx(b, m, x2, y1, z2, rgb, a); vtx(b, m, x2, y2, z2, rgb, a); vtx(b, m, x1, y2, z2, rgb, a);
        // west
        vtx(b, m, x1, y1, z1, rgb, a); vtx(b, m, x1, y1, z2, rgb, a); vtx(b, m, x1, y2, z2, rgb, a); vtx(b, m, x1, y2, z1, rgb, a);
        // east
        vtx(b, m, x2, y1, z1, rgb, a); vtx(b, m, x2, y2, z1, rgb, a); vtx(b, m, x2, y2, z2, rgb, a); vtx(b, m, x2, y1, z2, rgb, a);
    }

    private static void line(BufferBuilder b, Matrix4f m, double xa, double ya, double za,
                             double xb, double yb, double zb, int rgb) {
        vtx(b, m, xa, ya, za, rgb, 1f);
        vtx(b, m, xb, yb, zb, rgb, 1f);
    }

    private static void outlineBox(BufferBuilder b, Matrix4f m, Box box, int rgb) {
        double x1 = box.minX, y1 = box.minY, z1 = box.minZ;
        double x2 = box.maxX, y2 = box.maxY, z2 = box.maxZ;
        // bottom ring
        line(b, m, x1, y1, z1, x2, y1, z1, rgb); line(b, m, x2, y1, z1, x2, y1, z2, rgb);
        line(b, m, x2, y1, z2, x1, y1, z2, rgb); line(b, m, x1, y1, z2, x1, y1, z1, rgb);
        // top ring
        line(b, m, x1, y2, z1, x2, y2, z1, rgb); line(b, m, x2, y2, z1, x2, y2, z2, rgb);
        line(b, m, x2, y2, z2, x1, y2, z2, rgb); line(b, m, x1, y2, z2, x1, y2, z1, rgb);
        // pillars
        line(b, m, x1, y1, z1, x1, y2, z1, rgb); line(b, m, x2, y1, z1, x2, y2, z1, rgb);
        line(b, m, x2, y1, z2, x2, y2, z2, rgb); line(b, m, x1, y1, z2, x1, y2, z2, rgb);
    }
}
