package com.firstvillage;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.fabricmc.loader.api.FabricLoader;

import java.util.List;

public class VillageScreen extends Screen {
    // every position below is in pixels of the original design
    private static final int ART_W = 1344, ART_H = 756;
    private static final int CARD_W = 344, CARD_H = 449, CARD_Y = 183, CARD_STEP = 371;
    private static final int INK = 0xFF3D2314, CREAM = 0xFFF5E2B8;

    private static final Identifier BACKGROUND = texture("background");
    private static final Identifier CARD = texture("card");
    private static final Identifier BUTTON = texture("button");
    private static final Identifier BUTTON_WIDE = texture("button_wide");

    final List<VillagePicker.Option> data;
    private boolean picked;
    private float scale, left, top;

    VillageScreen(List<VillagePicker.Option> data) {
        super(Component.translatable("firstvillage.title"));
        this.data = data;
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(FirstVillage.ID, "textures/gui/" + name + ".png");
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
        if (picked) return;
        picked = true;
        clearWidgets();
        ClientHandler.chosen(index);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float pt) {
        g.fill(0, 0, width, height, 0xFF2A180D);
        image(g, BACKGROUND, 0, 0, ART_W, ART_H);

        text(g, Component.translatable("firstvillage.subtitle"), ART_W / 2, 130, 2.7F, CREAM, true, 800);
        if (picked) {
            text(g, Component.translatable("firstvillage.entering"), ART_W / 2, 400, 3F, CREAM, true, 800);
        }
    }

    private void text(GuiGraphicsExtractor g, Component text, int artX, int artY, float size,
                      int color, boolean shadow, int maxWidth) {
        text(g, text.getVisualOrderText(), artX, artY, size, color, shadow, maxWidth);
    }

    /** Text centered on a point of the design, shrunk only if it doesn't fit in maxWidth. */
    private void text(GuiGraphicsExtractor g, FormattedCharSequence line, int artX, int artY, float size,
                      int color, boolean shadow, int maxWidth) {
        int w = font.width(line);
        // never below 0.75 of the normal font, so small windows stay readable
        float s = Math.max(size * scale, 0.75F);
        if (w * s > maxWidth * scale) s = maxWidth * scale / w;
        g.pose().pushMatrix();
        g.pose().translate(left + artX * scale, top + artY * scale);
        g.pose().scale(s, s);
        g.text(font, line, -w / 2, -4, color, shadow);
        g.pose().popMatrix();
    }

    private void image(GuiGraphicsExtractor g, Identifier tex, int artX, int artY, int w, int h) {
        image(g, tex, artX, artY, w, h, 0xFFFFFFFF);
    }

    private void image(GuiGraphicsExtractor g, Identifier tex, int artX, int artY, int w, int h, int tint) {
        g.pose().pushMatrix();
        g.pose().translate(left + artX * scale, top + artY * scale);
        g.pose().scale(scale, scale);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0, 0, w, h, w, h, tint);
        g.pose().popMatrix();
    }

    private boolean mouseWasDown = true;
    private double cursorX = -1, cursorY = -1;

    // vanilla doesn't deliver clicks while the world is loading, so read the mouse directly
    void pollMouse() {
        var x = new float[1];
        var y = new float[1];
        boolean down;
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            var px = stack.mallocFloat(1);
            var py = stack.mallocFloat(1);
            down = (org.lwjgl.sdl.SDLMouse.SDL_GetMouseState(px, py) & 1) != 0; // left button
            x[0] = px.get(0);
            y[0] = py.get(0);
        }
        var window = net.minecraft.client.Minecraft.getInstance().getWindow();
        double mouseX = x[0] * (double) window.getGuiScaledWidth() / window.getScreenWidth();
        double mouseY = y[0] * (double) window.getGuiScaledHeight() / window.getScreenHeight();
        cursorX = mouseX;
        cursorY = mouseY;

        boolean clicked = down && !mouseWasDown;
        mouseWasDown = down;
        if (!clicked || picked) return;
        for (var child : children()) {
            if (child.isMouseOver(mouseX, mouseY)) {
                if (child instanceof Card card) pick(card.index);
                else if (child instanceof NormalSpawn) pick(Bridge.NORMAL_SPAWN);
                return;
            }
        }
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

    private static Component structureName(Identifier id) {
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

        @Override public void onPress(InputWithModifiers input) { pick(index); }

        @Override protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float pt) {
            boolean hover = isMouseOver(cursorX, cursorY) || isFocused();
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
            String mod = FabricLoader.getInstance().getModContainer(o.id().getNamespace())
                    .map(c -> c.getMetadata().getName()).orElse(o.id().getNamespace());
            text(g, Component.translatable("firstvillage.biome", biome), mid, y + 302, 2.2F, INK, false, 290);
            text(g, Component.translatable("firstvillage.mod", mod), mid, y + 332, 2.2F, INK, false, 290);
            image(g, BUTTON, mid - 79, y + 354, 158, 50, hover ? 0xFFFFFFFF : 0xFFDDDDDD);
            text(g, Component.translatable("firstvillage.choose"), mid, y + 379, 2.7F,
                    hover ? 0xFFFFFFA0 : CREAM, true, 140);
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

        @Override public void onPress(InputWithModifiers input) { pick(Bridge.NORMAL_SPAWN); }

        @Override protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float pt) {
            boolean hover = isMouseOver(cursorX, cursorY) || isFocused();
            image(g, BUTTON_WIDE, 559, 668, 227, 50, hover ? 0xFFFFFFFF : 0xFFDDDDDD);
            text(g, getMessage(), 672, 693, 2.7F, hover ? 0xFFFFFFA0 : CREAM, true, 205);
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
}
