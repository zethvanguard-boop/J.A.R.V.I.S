package com.jarvis.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.List;

/** Draws glowing lines that show through walls. Positions are camera-relative. */
final class Tracers {
    record Seg(Vec3d a, Vec3d b, int rgb, float alphaA, float alphaB) {}

    private Tracers() {}

    static String dir(double dx, double dz) {
        double ang = Math.toDegrees(Math.atan2(dx, -dz)); // 0 = north (-z), 90 = east (+x)
        if (ang < 0) ang += 360;
        String[] names = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        return names[(int) Math.round(ang / 45.0) % 8];
    }

    static void flush(WorldRenderContext ctx, List<Seg> segs) {
        if (segs.isEmpty()) return;
        Matrix4f m = ctx.matrixStack().peek().getPositionMatrix();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.lineWidth(2.0f);

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(VertexFormat.DrawMode.DEBUG_LINES, VertexFormats.POSITION_COLOR);
        for (Seg s : segs) {
            vtx(buf, m, s.a(), s.rgb(), s.alphaA());
            vtx(buf, m, s.b(), s.rgb(), s.alphaB());
        }
        tess.draw();

        RenderSystem.lineWidth(1.0f);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void vtx(BufferBuilder b, Matrix4f m, Vec3d p, int rgb, float a) {
        b.vertex(m, (float) p.x, (float) p.y, (float) p.z)
                .color(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, a)
                .next();
    }
}
