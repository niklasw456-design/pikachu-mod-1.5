package de.texturemixer.gui;

import de.texturemixer.Category;
import de.texturemixer.CrosshairHud;
import de.texturemixer.CustomCrosshair;
import de.texturemixer.MixerConfig;
import de.texturemixer.PackScanner;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Ingame-Vorschau: eine kleine Szene mit Hand-Item, Hotbar, Herzen, Hunger, XP-Leiste und Fadenkreuz,
 * gezeichnet mit deiner aktuellen Auswahl (ohne Auswahl: Vanilla). So siehst du, ob die Mischung zusammenpasst.
 * ESC schließt.
 */
public class ScenePreviewScreen extends Screen {
    private final Screen parent;
    private final List<PackScanner.PackInfo> packs;
    private final long openStart = System.nanoTime() / 1_000_000L;

    public ScenePreviewScreen(Screen parent, List<PackScanner.PackInfo> packs) {
        super(Component.literal("Vorschau"));
        this.parent = parent;
        this.packs = packs;
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) this.minecraft.gui.setScreen(parent);
    }

    /** Welche Auswahl gilt für diese Textur (Pfad relativ zu textures/)? Packs ersetzen sie, sonst kommt Vanilla. */
    private byte[] bytesFor(String rel) {
        MixerConfig cfg = MixerConfig.get();
        for (Category c : Category.ALL) {
            for (Category.Variant v : c.variants()) {
                if (v.potion() != null || v.isSound() || !v.matches(rel)) continue;
                String sel = cfg.selections.get(c.fullId(v));
                if (sel == null || CustomCrosshair.ID.equals(sel)) continue;
                PackScanner.PackInfo p = find(sel);
                if (p == null) continue;
                try {
                    byte[] b = PackScanner.readTexture(p, rel);
                    if (b != null) return b;
                } catch (Exception ignored) {
                    // fällt auf Vanilla zurück
                }
            }
        }
        return PackScanner.vanillaBytes("assets/minecraft/textures/" + rel);
    }

    private PackScanner.PackInfo find(String name) {
        for (PackScanner.PackInfo p : packs) {
            if (p.name().equals(name)) return p;
        }
        return null;
    }

    private PreviewCache.Tex tex(String rel) {
        return PreviewCache.png(rel + "#" + MixerConfig.get().activeProfile + "#" + selectionStamp(rel), bytesFor(rel));
    }

    /** Ändert sich die Auswahl, ändert sich der Schlüssel (das Bild wird neu geladen). */
    private String selectionStamp(String rel) {
        MixerConfig cfg = MixerConfig.get();
        for (Category c : Category.ALL) {
            for (Category.Variant v : c.variants()) {
                if (v.potion() != null || v.isSound() || !v.matches(rel)) continue;
                String sel = cfg.selections.get(c.fullId(v));
                if (sel != null) return sel;
            }
        }
        return "";
    }

    /** Das Schwert in der Hand: die erste ausgewählte Schwert-Variante, sonst das Netherite-Schwert des Spiels. */
    private String handItemPath() {
        MixerConfig cfg = MixerConfig.get();
        for (Category c : Category.ALL) {
            if (!c.id().equals("sword")) continue;
            for (Category.Variant v : c.variants()) {
                if (cfg.selections.get(c.fullId(v)) != null && !v.previews().isEmpty()) return v.previews().get(0);
            }
        }
        return "item/netherite_sword.png";
    }

    private void draw(GuiGraphicsExtractor ctx, PreviewCache.Tex t, int x, int y, int w, int h) {
        if (t == null) return;
        ctx.blit(RenderPipelines.GUI_TEXTURED, t.id(), x, y, 0f, 0f, w, h, t.texW(), t.texH(), t.texW(), t.texH());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        Theme.update();
        float open = Math.min(1f, (System.nanoTime() / 1_000_000L - openStart) / 250f);
        int al = Math.round(255 * open);

        // Himmel und Boden
        int horizon = this.height * 2 / 3;
        ctx.fillGradient(0, 0, this.width, horizon, (al << 24) | 0x78A7FF, (al << 24) | 0xC9E0FF);
        ctx.fillGradient(0, horizon, this.width, this.height, (al << 24) | 0x5D9B3A, (al << 24) | 0x3E6B26);

        int k = Math.max(1, Math.min(3, (this.width - 24) / 182));
        k = Math.min(k, Math.max(1, this.height / 110));

        // Hand mit Item (unten rechts, groß, leicht über den Rand hinaus)
        PreviewCache.Tex item = tex(handItemPath());
        int hs = 16 * k * 5;
        draw(ctx, item, this.width - hs - 6 * k, this.height - hs + 10 * k, hs, hs);

        int hbX = (this.width - 182 * k) / 2;
        int hbY = this.height - 22 * k - 2 * k;

        // Hotbar mit Auswahlrahmen und Item im ersten Feld
        draw(ctx, tex("gui/sprites/hud/hotbar.png"), hbX, hbY, 182 * k, 22 * k);
        draw(ctx, item, hbX + 3 * k, hbY + 3 * k, 16 * k, 16 * k);
        draw(ctx, tex("gui/sprites/hud/hotbar_selection.png"), hbX - k, hbY - k, 24 * k, 24 * k);

        // XP-Leiste
        int xpY = hbY - 7 * k;
        draw(ctx, tex("gui/sprites/hud/experience_bar_background.png"), hbX, xpY, 182 * k, 5 * k);
        PreviewCache.Tex prog = tex("gui/sprites/hud/experience_bar_progress.png");
        if (prog != null) {
            int fw = 182 * k * 6 / 10;
            ctx.blit(RenderPipelines.GUI_TEXTURED, prog.id(), hbX, xpY, 0f, 0f, fw, 5 * k,
                    prog.texW() * 6 / 10, prog.texH(), prog.texW(), prog.texH());
        }

        // Herzen links, Hunger rechts
        int rowY = xpY - 10 * k;
        PreviewCache.Tex hc = tex("gui/sprites/hud/heart/container.png");
        PreviewCache.Tex hf = tex("gui/sprites/hud/heart/full.png");
        PreviewCache.Tex fe = tex("gui/sprites/hud/food_empty.png");
        PreviewCache.Tex ff = tex("gui/sprites/hud/food_full.png");
        for (int i = 0; i < 10; i++) {
            draw(ctx, hc, hbX + i * 8 * k, rowY, 9 * k, 9 * k);
            draw(ctx, hf, hbX + i * 8 * k, rowY, 9 * k, 9 * k);
            int fx = hbX + 182 * k - 9 * k - i * 8 * k;
            draw(ctx, fe, fx, rowY, 9 * k, 9 * k);
            draw(ctx, ff, fx, rowY, 9 * k, 9 * k);
        }

        // Fadenkreuz in der Mitte
        int cx = this.width / 2, cy = this.height / 2 - 10;
        MixerConfig cfg = MixerConfig.get();
        if (CustomCrosshair.active()) {
            CustomCrosshair cc = cfg.crosshair;
            int s = Math.max(1, cc.scale);
            int size = CustomCrosshair.N * s;
            CrosshairHud.draw(ctx, cx - size / 2, cy - size / 2, cc.pixels, s);
        } else {
            draw(ctx, tex("gui/sprites/hud/crosshair.png"), cx - (15 * k) / 2, cy - (15 * k) / 2, 15 * k, 15 * k);
        }

        ctx.text(this.font, MonoFont.text("VORSCHAU MIT DEINER AUSWAHL  ·  ESC schließt"), 8, 8, (al << 24) | 0xFFFFFF, true);
    }
}
