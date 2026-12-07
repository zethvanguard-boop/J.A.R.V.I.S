package com.jarvis.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.block.BlockState;
import net.minecraft.block.MapColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Heightmap;

/** North-up top-down map of the blocks around the player, drawn from a dynamic texture. */
public class Minimap {
    public static final int SIZE = 80; // blocks (and pixels) across

    private NativeImageBackedTexture texture;
    private Identifier textureId;
    private int ticks = 0;
    private int lastBuildTick = -100;
    private int lastX = Integer.MIN_VALUE;
    private int lastZ = Integer.MIN_VALUE;

    public void tick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) return;
        ticks++;
        if (texture == null) {
            texture = new NativeImageBackedTexture(new NativeImage(SIZE, SIZE, false));
            textureId = mc.getTextureManager().registerDynamicTexture("jarvis_minimap", texture);
        }
        int px = mc.player.getBlockX();
        int pz = mc.player.getBlockZ();
        boolean moved = Math.abs(px - lastX) >= 2 || Math.abs(pz - lastZ) >= 2;
        int since = ticks - lastBuildTick;
        if (since >= 3 && (moved || since >= 20)) {
            rebuild(mc);
            lastBuildTick = ticks;
            lastX = px;
            lastZ = pz;
        }
    }

    private void rebuild(MinecraftClient mc) {
        ClientWorld world = mc.world;
        PlayerEntity player = mc.player;
        NativeImage image = texture.getImage();
        if (image == null) return;

        int half = SIZE / 2;
        int cx = player.getBlockX();
        int cz = player.getBlockZ();
        boolean ceiling = world.getDimension().hasCeiling();
        int bottom = world.getBottomY();

        int[] heights = new int[SIZE * SIZE];
        MapColor[] colors = new MapColor[SIZE * SIZE];
        BlockPos.Mutable pos = new BlockPos.Mutable();

        for (int dz = 0; dz < SIZE; dz++) {
            for (int dx = 0; dx < SIZE; dx++) {
                int i = dz * SIZE + dx;
                int wx = cx - half + dx;
                int wz = cz - half + dz;
                heights[i] = Integer.MIN_VALUE;

                if (!world.getChunkManager().isChunkLoaded(wx >> 4, wz >> 4)) continue;

                int startY = world.getTopY(Heightmap.Type.WORLD_SURFACE, wx, wz) - 1;
                if (ceiling) startY = Math.min(startY, player.getBlockY() + 2);

                for (int y = startY; y >= bottom && y > startY - 80; y--) {
                    pos.set(wx, y, wz);
                    BlockState state = world.getBlockState(pos);
                    if (state.isAir()) continue;
                    MapColor color = state.getMapColor(world, pos);
                    if (color == MapColor.CLEAR) continue;
                    colors[i] = color;
                    heights[i] = y;
                    break;
                }
            }
        }

        for (int dz = 0; dz < SIZE; dz++) {
            for (int dx = 0; dx < SIZE; dx++) {
                int i = dz * SIZE + dx;
                if (colors[i] == null) {
                    image.setColor(dx, dz, 0xFF201810); // unloaded / empty (ABGR)
                    continue;
                }
                MapColor.Brightness brightness = MapColor.Brightness.NORMAL;
                if (colors[i] != MapColor.WATER_BLUE && dz > 0 && heights[i - SIZE] != Integer.MIN_VALUE) {
                    int north = heights[i - SIZE];
                    if (heights[i] > north) brightness = MapColor.Brightness.HIGH;
                    else if (heights[i] < north) brightness = MapColor.Brightness.LOW;
                }
                image.setColor(dx, dz, colors[i].getRenderColor(brightness));
            }
        }
        texture.upload();
    }

    public void draw(DrawContext ctx, MinecraftClient mc, int x, int y, float fade) {
        if (texture == null || mc.player == null || mc.world == null) return;

        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionTexProgram);
        RenderSystem.setShaderColor(1f, 1f, 1f, fade);
        ctx.drawTexture(textureId, x, y, SIZE, SIZE, 0f, 0f, SIZE, SIZE, SIZE, SIZE);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        PlayerEntity player = mc.player;
        int half = SIZE / 2;
        Box box = player.getBoundingBox().expand(half);
        for (LivingEntity e : mc.world.getEntitiesByClass(LivingEntity.class, box, en -> en != player && en.isAlive())) {
            int dx = half + (int) Math.floor(e.getX() - player.getX());
            int dz = half + (int) Math.floor(e.getZ() - player.getZ());
            if (dx < 1 || dz < 1 || dx > SIZE - 2 || dz > SIZE - 2) continue;
            ctx.fill(x + dx - 1, y + dz - 1, x + dx + 2, y + dz + 2, JarvisHud.fade(dotColor(e), fade));
        }

        // player marker
        ctx.fill(x + half - 1, y + half - 1, x + half + 2, y + half + 2, JarvisHud.fade(0xFFFFFFFF, fade));
        ctx.drawBorder(x, y, SIZE, SIZE, JarvisHud.fade(0xFF39E8F5, fade));
    }

    private static int dotColor(LivingEntity e) {
        switch (e.getType().getSpawnGroup()) {
            case MONSTER:
                return 0xFFFF4040; // hostile
            case MISC:
                return 0xFFFFD83A; // villagers, players, misc
            default:
                return 0xFF4DA6FF; // animals / water / ambient
        }
    }
}
