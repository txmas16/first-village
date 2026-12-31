package com.firstvillage;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.fml.ModList;

import java.util.List;

public class VillageScreen extends Screen {
    // every position below is in pixels of the original design
    private static final int ART_W = 1344, ART_H = 756;
    private static final int CARD_W = 344, CARD_H = 449, CARD_Y = 183, CARD_STEP = 371;
    private static final int INK = 0x3D2314, CREAM = 0xF5E2B8;

    private static final ResourceLocation BACKGROUND = texture("background");
    private static final ResourceLocation CARD = texture("card");
    private static final ResourceLocation BUTTON = texture("button");
    private static final ResourceLocation BUTTON_WIDE = texture("button_wide");

    final List<VillagePicker.Option> data;
    private boolean picked;
    private float scale, left, top;

    VillageScreen(List<VillagePicker.Option> data) {
        super(Component.translatable("firstvillage.title"));
        this.data = data;
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(FirstVillage.ID, "textures/gui/" + name + ".png");
    }

    @Override protected void init() {
        scale = Math.min(width / (float) ART_W, height / (float) ART_H);
        left = (width - ART_W * scale) / 2;
        top = (height - ART_H * scale) / 2;
        if (picked) return;

        int n = data.size();
        int x = (ART_W - (n * CARD_W + (n - 1) * (CARD_STEP - CARD_W))) / 2;
        for (int i = 0; i < n; i++) {
            addRenderableWidget(new Card(x + i * CARD_STEP, i));
        }
        addRenderableWidget(new NormalSpawn());
    }

    private int sx(int artX) { return Math.round(left + artX * scale); }
    private int sy(int artY) { return Math.round(top + artY * scale); }

    private void pick(int index) {
        picked = true;
        clearWidgets();
        ClientHandler.chosen(index);
    }

    // replaces the vanilla blurred background; widgets are drawn after this
    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float pt) {
        g.fill(0, 0, width, height, 0xFF2A180D);
        g.pose().pushPose();
        g.pose().translate(left, top, 0);
        g.pose().scale(scale, scale, 1);
        g.blit(BACKGROUND, 0, 0, 0, 0, ART_W, ART_H, ART_W, ART_H);
        g.pose().popPose();

        text(g, Component.translatable("firstvillage.subtitle"), ART_W / 2, 130, 2.7F, CREAM, true, 800);
        if (picked) {
            text(g, Component.translatable("firstvillage.entering"), ART_W / 2, 400, 3F, CREAM, true, 800);
        }
    }

    private void text(GuiGraphics g, Component text, int artX, int artY, float size,
                      int color, boolean shadow, int maxWidth) {
        text(g, text.getVisualOrderText(), artX, artY, size, color, shadow, maxWidth);
    }

    /** Text centered on a point of the design, shrunk only if it doesn't fit in maxWidth. */
    private void text(GuiGraphics g, FormattedCharSequence line, int artX, int artY, float size,
                      int color, boolean shadow, int maxWidth) {
        int w = font.width(line);
        // never below 0.75 of the normal font, so small windows stay readable
        float s = Math.max(size * scale, 0.75F);
        if (w * s > maxWidth * scale) s = maxWidth * scale / w;
        g.pose().pushPose();
        g.pose().translate(left + artX * scale, top + artY * scale, 0);
        g.pose().scale(s, s, 1);
        g.drawString(font, line, -w / 2, -4, color, shadow);
        g.pose().popPose();
    }

    private void image(GuiGraphics g, ResourceLocation tex, int artX, int artY, int w, int h) {
        g.pose().pushPose();
        g.pose().translate(left + artX * scale, top + artY * scale, 0);
        g.pose().scale(scale, scale, 1);
        RenderSystem.enableBlend();
        g.blit(tex, 0, 0, 0, 0, w, h, w, h);
        g.pose().popPose();
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean isPauseScreen() { return false; }

    private static String pretty(String path) {
        StringBuilder out = new StringBuilder();
        for (String word : path.substring(path.lastIndexOf('/') + 1).split("_")) {
            if (word.isEmpty()) continue;
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1)).append(' ');
        }
        return out.toString().trim();
    }

    private static Component structureName(ResourceLocation id) {
        return Component.translatableWithFallback(
                "structure." + id.getNamespace() + "." + id.getPath().replace('/', '.'),
                pretty(id.getPath()));
    }

    private class Card extends AbstractButton {
        private final int index, artX;

        Card(int artX, int index) {
            super(sx(artX), sy(CARD_Y), Math.round(CARD_W * scale), Math.round(CARD_H * scale),
                    structureName(data.get(index).id()));
            this.artX = artX;
            this.index = index;
        }

        @Override public void onPress() { pick(index); }

        @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float pt) {
            boolean hover = isHoveredOrFocused();
            int y = CARD_Y - (hover ? 8 : 0), mid = artX + CARD_W / 2;
            image(g, CARD, artX, y, CARD_W, CARD_H);
            // long names go on two lines
            if (font.width(getMessage()) * 5 <= 280) {
                text(g, getMessage(), mid, y + 65, 5F, INK, false, 280);
            } else {
                List<FormattedCharSequence> lines = font.split(getMessage(), 76);
                for (int i = 0; i < Math.min(2, lines.size()); i++) {
                    text(g, lines.get(i), mid, y + 50 + i * 36, 3.6F, INK, false, 280);
                }
            }
            VillagePicker.Option o = data.get(index);
            Component biome = Component.translatableWithFallback(
                    "biome." + o.biome().getNamespace() + "." + o.biome().getPath().replace('/', '.'),
                    pretty(o.biome().getPath()));
            String mod = ModList.get().getModContainerById(o.id().getNamespace())
                    .map(c -> c.getModInfo().getDisplayName()).orElse(o.id().getNamespace());
            text(g, Component.translatable("firstvillage.biome", biome), mid, y + 302, 2.2F, INK, false, 290);
            text(g, Component.translatable("firstvillage.mod", mod), mid, y + 332, 2.2F, INK, false, 290);
            if (hover) g.setColor(1.15F, 1.15F, 1.15F, 1);
            image(g, BUTTON, mid - 79, y + 354, 158, 50);
            g.setColor(1, 1, 1, 1);
            text(g, Component.translatable("firstvillage.choose"), mid, y + 379, 2.7F,
                    hover ? 0xFFFFA0 : CREAM, true, 140);
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }

    private class NormalSpawn extends AbstractButton {
        NormalSpawn() {
            super(sx(559), sy(668), Math.round(227 * scale), Math.round(50 * scale),
                    Component.translatable("firstvillage.normal"));
        }

        @Override public void onPress() { pick(Bridge.NORMAL_SPAWN); }

        @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float pt) {
            boolean hover = isHoveredOrFocused();
            if (hover) g.setColor(1.15F, 1.15F, 1.15F, 1);
            image(g, BUTTON_WIDE, 559, 668, 227, 50);
            g.setColor(1, 1, 1, 1);
            text(g, getMessage(), 672, 693, 2.7F, hover ? 0xFFFFA0 : CREAM, true, 205);
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
}
