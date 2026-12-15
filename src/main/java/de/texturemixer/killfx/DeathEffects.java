package de.texturemixer.killfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class DeathEffects {
    public static final String[] NAMES = {"AUS", "Blitz", "Seelen-Aufstieg", "Lichtsäule",
            "Schockwelle", "Spirale", "Feuerwerk", "Grabstein", "Splitter",
            "Stern", "Fontäne", "Flügel", "Käfig", "Heiligenschein"};
    private static final List<Death> DEATHS = new ArrayList<>();

    private record Death(Vec3 pos, long start, int style, long seed, String name, boolean pop, boolean[] thunder) {
        float seconds() {
            return pop ? KillFx.ringSeconds : KillFx.boltSeconds;
        }
    }

    /** Startet alle in der Maske angehakten Effekte gleichzeitig. */
    public static void add(Vec3 pos, String name, boolean pop) {
        int mask = pop ? KillFx.popMask : KillFx.deathMask;
        for (int style = 1; style < NAMES.length; style++) {
            if ((mask & (1 << style)) == 0) continue;
            // Blitz (Stil 1) kann mehrmals einschlagen, wie bei einem Gewitter
            int count = style == 1 ? KillFx.boltCount : 1;
            long start = System.currentTimeMillis();
            for (int i = 0; i < count; i++) {
                if (i > 0) start += 120 + (long) (Math.random() * 280); // alle an der gleichen Stelle
                // der erste Donner kommt schon vom Kill-Sound
                boolean extraThunder = i > 0 && !pop && KillFx.killSound == 1;
                DEATHS.add(new Death(pos, start, style, System.nanoTime() + i * 7919L, name, pop,
                        new boolean[] {extraThunder}));
            }
        }
    }

    public static void clear() {
        DEATHS.clear();
    }

    public static void render(LevelRenderContext ctx) {
        long now = System.currentTimeMillis();
        DEATHS.removeIf(d -> now - d.start() >= (long) (d.seconds() * 1000));

        Vec3 cam = ctx.levelState().cameraRenderState.pos;
        PoseStack stack = ctx.poseStack();
        for (Death d : DEATHS) {
            if (now < d.start()) continue; // dieser Blitz kommt erst noch
            if (d.thunder()[0]) {
                d.thunder()[0] = false;
                KillFx.playKillSound(d.pos());
            }
            float t = (now - d.start()) / (d.seconds() * 1000);
            Vec3 p = d.pos().subtract(cam);
            int color = d.pop() ? KillFx.popColors[d.style()] : KillFx.deathColors[d.style()];
            ctx.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.lightning(),
                    (pose, buf) -> draw(new Pen(buf, pose.pose(), color), d, p, t, now));
            if (d.style() == 7) drawName(ctx, d.name(), p.add(0, 1.9, 0), color);
        }
    }

    private static void draw(Pen pen, Death d, Vec3 p, float t, long now) {
        float fade = t < 0.6f ? 1f : (1 - t) / 0.4f;
        Random random = new Random(d.seed()); // gleiche Form in jedem Bild
        switch (d.style()) {
            case 1 -> { // Blitz
                float alpha = fade * ((now / 60) % 3 == 0 ? 0.5f : 1f);
                Vec3 last = p;
                for (int i = 1; i < 16; i++) {
                    Vec3 next = p.add((random.nextDouble() - 0.5) * 1.6, i * 2, (random.nextDouble() - 0.5) * 1.6);
                    pen.beam(last, next, 0.25f, alpha * 0.35f);
                    pen.beam(last, next, 0.07f, alpha);
                    last = next;
                }
            }
            case 2 -> { // Seele steigt auf
                Vec3 c = p.add(Math.sin(t * 9) * 0.2, 1 + t * 4, 0);
                pen.orb(c, 0.2f, fade);
                pen.orb(c, 0.4f, fade * 0.3f);
                for (int i = 1; i <= 4; i++) {
                    pen.orb(c.add(Math.sin(t * 9 - i) * 0.1, -i * 0.3, 0), 0.18f - i * 0.03f, fade * 0.4f);
                }
            }
            case 3 -> { // Lichtsaeule
                Vec3 top = p.add(0, Math.min(1, t * 5) * 60, 0);
                pen.beam(p, top, 0.15f, fade);
                pen.beam(p, top, 0.45f, fade * 0.3f);
            }
            case 4 -> { // Schockwelle
                for (int i = 0; i < 4; i++) {
                    float w = (t - i * 0.15f) / 0.55f;
                    if (w > 0 && w < 1) pen.circle(p.add(0, 0.05, 0), w * 4, 0.12f, 1 - w);
                }
            }
            case 5 -> { // Spirale
                for (int strand = 0; strand < 2; strand++) {
                    Vec3 last = null;
                    for (int i = 0; i <= 60; i++) {
                        double h = i / 60.0;
                        if (h > t * 1.6) break;
                        double a = h * Math.PI * 5 + t * 6 + strand * Math.PI;
                        Vec3 next = p.add(Math.cos(a) * 0.8, h * 3, Math.sin(a) * 0.8);
                        if (last != null) pen.beam(last, next, 0.07f, fade);
                        last = next;
                    }
                }
            }
            case 6 -> { // Feuerwerk
                Vec3 center = p.add(0, 2.5, 0);
                for (int i = 0; i < 70; i++) {
                    Vec3 dir = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
                    double far = 3 * (1 - (1 - t) * (1 - t));
                    Vec3 spark = center.add(dir.scale(far)).add(0, -t * t * 1.5, 0);
                    pen.orb(spark, 0.08f, 1 - t);
                }
            }
            case 7 -> { // Grabstein als Kreuz
                pen.cube(p.add(0, 0.1, 0), 0.35f, fade * 0.4f);
                pen.beam(p, p.add(0, 1.5, 0), 0.1f, fade);
                pen.beam(p.add(-0.45, 1.1, 0), p.add(0.45, 1.1, 0), 0.1f, fade);
                pen.cube(p.add(0, 1.1, 0), 0.1f, fade);
            }
            case 8 -> { // Splitter
                double s = t * d.seconds(); // Zeit in Sekunden
                for (int i = 0; i < 30; i++) {
                    double a = random.nextDouble() * Math.PI * 2;
                    double speed = 0.5 + random.nextDouble() * 2.5;
                    double up = 3 + random.nextDouble() * 4;
                    double y = Math.max(0.08, 1 + up * s - 6 * s * s);
                    double move = speed * Math.min(s, 1.0);
                    pen.cube(p.add(Math.cos(a) * move, y, Math.sin(a) * move), 0.08f, fade);
                }
            }
            case 9 -> { // Stern: Strahlen nach allen Seiten
                Vec3 c = p.add(0, 1.2, 0);
                double far = 2.5 * (1 - (1 - t) * (1 - t));
                for (int i = 0; i < 12; i++) {
                    double a = Math.PI * 2 * i / 12;
                    Vec3 dir = new Vec3(Math.cos(a), i % 2 == 0 ? 0.5 : -0.2, Math.sin(a));
                    pen.beam(c.add(dir.scale(far * 0.4)), c.add(dir.scale(far)), 0.06f, fade);
                }
            }
            case 10 -> { // Funkenfontaene
                for (int i = 0; i < 50; i++) {
                    double a = random.nextDouble() * Math.PI * 2;
                    double h = (t * 2 + random.nextDouble()) % 1;
                    double out = h * (0.4 + random.nextDouble());
                    double height = 4 * h * (1 - h) * (1.5 + random.nextDouble() * 1.5);
                    pen.orb(p.add(Math.cos(a) * out, height + 0.2, Math.sin(a) * out), 0.06f, fade);
                }
            }
            case 11 -> { // Fluegel
                double flap = Math.sin(t * 14) * 0.35;
                for (int side = -1; side <= 1; side += 2) {
                    for (int i = 0; i < 6; i++) {
                        Vec3 from = p.add(side * 0.25, 1.3 - i * 0.08, 0);
                        Vec3 to = p.add(side * (1.7 - i * 0.18), 2.1 - i * 0.32 + flap, 0);
                        pen.beam(from, to, 0.05f, fade);
                    }
                }
            }
            case 12 -> { // Kaefig aus Lichtstaeben
                double height = Math.min(1, t * 4) * 2.4;
                for (int i = 0; i < 10; i++) {
                    double a = Math.PI * 2 * i / 10 + t * 3;
                    Vec3 base = p.add(Math.cos(a) * 0.9, 0, Math.sin(a) * 0.9);
                    pen.beam(base, base.add(0, height, 0), 0.04f, fade);
                }
                pen.circle(p.add(0, height, 0), 0.9f, 0.06f, fade);
            }
            case 13 -> { // Heiligenschein
                Vec3 c = p.add(0, 2.3 + t * 0.8, 0);
                pen.circle(c, 0.4f, 0.07f, fade);
                pen.circle(c, 0.4f, 0.18f, fade * 0.3f);
            }
            default -> {}
        }
    }

    private static void drawName(LevelRenderContext ctx, String name, Vec3 p, int color) {
        Font font = Minecraft.getInstance().font;
        FormattedCharSequence text = Component.literal(name).getVisualOrderText();
        PoseStack stack = ctx.poseStack();
        stack.pushPose();
        stack.translate(p.x, p.y, p.z);
        stack.mulPose(ctx.levelState().cameraRenderState.orientation);
        stack.scale(0.025f, -0.025f, 0.025f);
        ctx.submitNodeCollector().submitText(stack, -font.width(text) / 2f, 0, text, false,
                Font.DisplayMode.NORMAL, 15728880, 0xFF000000 | color, 0x60000000, 0);
        stack.popPose();
    }

    // Zeichenhilfe: alle Flaechen beidseitig
    private record Pen(VertexConsumer buf, Matrix4f m, int rgb) {
        void quad(float alpha, Vec3... q) {
            for (int k = 0; k < 4; k++) point(q[k], alpha);
            for (int k = 3; k >= 0; k--) point(q[k], alpha);
        }

        void point(Vec3 p, float alpha) {
            buf.addVertex(m, (float) p.x, (float) p.y, (float) p.z)
               .setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255,
                       (int) (Math.max(0, Math.min(1, alpha)) * 255));
        }

        void beam(Vec3 a, Vec3 b, float w, float alpha) {
            Vec3 dir = b.subtract(a).normalize();
            Vec3 ref = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 s1 = dir.cross(ref).normalize().scale(w);
            Vec3 s2 = dir.cross(s1).normalize().scale(w);
            for (Vec3 s : new Vec3[] {s1, s2}) {
                quad(alpha, a.subtract(s), a.add(s), b.add(s), b.subtract(s));
            }
        }

        void orb(Vec3 c, float r, float alpha) {
            Vec3[] ring = {c.add(r, 0, 0), c.add(0, 0, r), c.add(-r, 0, 0), c.add(0, 0, -r)};
            for (int i = 0; i < 4; i++) {
                Vec3 a = ring[i], b = ring[(i + 1) % 4];
                quad(alpha, c.add(0, r, 0), a, b, b);
                quad(alpha, c.add(0, -r, 0), a, b, b);
            }
        }

        void cube(Vec3 c, float r, float alpha) {
            for (int sign = -1; sign <= 1; sign += 2) {
                float o = r * sign;
                quad(alpha, c.add(o, -r, -r), c.add(o, r, -r), c.add(o, r, r), c.add(o, -r, r));
                quad(alpha, c.add(-r, o, -r), c.add(r, o, -r), c.add(r, o, r), c.add(-r, o, r));
                quad(alpha, c.add(-r, -r, o), c.add(r, -r, o), c.add(r, r, o), c.add(-r, r, o));
            }
        }

        void circle(Vec3 c, float radius, float w, float alpha) {
            for (int i = 0; i < 64; i++) {
                double a = Math.PI * 2 * i / 64, b = Math.PI * 2 * (i + 1) / 64;
                float in = Math.max(0, radius - w), out = radius + w;
                quad(alpha, c.add(Math.cos(a) * in, 0, Math.sin(a) * in),
                        c.add(Math.cos(a) * out, 0, Math.sin(a) * out),
                        c.add(Math.cos(b) * out, 0, Math.sin(b) * out),
                        c.add(Math.cos(b) * in, 0, Math.sin(b) * in));
            }
        }
    }
}
