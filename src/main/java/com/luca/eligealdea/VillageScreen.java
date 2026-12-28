package com.luca.eligealdea;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.fml.ModList;

import java.util.List;

public class VillageScreen extends Screen {
    private static final int[] ACCENTS = {0xFFE8B84B, 0xFF5FBF8F, 0xFF6FA8E8};
    final Network.Options data;

    VillageScreen(Network.Options data) {
        super(Component.translatable("eligealdea.title"));
        this.data = data;
    }

    @Override protected void init() {
        if (!data.ready()) return;
        int n = data.list().size(), gap = 8;
        int w = Math.min(120, (width - 32 - gap * 2) / 3), h = 110;
        int x = (width - (n * w + (n - 1) * gap)) / 2;
        for (int i = 0; i < n; i++) {
            addRenderableWidget(new Card(x + i * (w + gap), height / 2 - h / 2 + 10, w, h, i));
        }
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        g.fill(0, 0, width, height, 0xFF000000);
        g.drawCenteredString(font, title, width / 2, height / 2 - 75, 0xFFFFFF);
        if (!data.ready()) {
            g.drawCenteredString(font, Component.translatable("eligealdea.searching"),
                    width / 2, height / 2, 0x999999);
        }
        super.render(g, mouseX, mouseY, pt);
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

    private class Card extends AbstractButton {
        private final int index;

        Card(int x, int y, int w, int h, int index) {
            super(x, y, w, h, Component.literal(pretty(data.list().get(index).id().getPath())));
            this.index = index;
        }

        @Override public void onPress() { ClientHandler.chosen(index); }

        @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float pt) {
            VillagePicker.Option o = data.list().get(index);
            boolean hover = isHoveredOrFocused();
            int x = getX(), y = getY() - (hover ? 3 : 0), accent = ACCENTS[index % 3];
            g.fill(x, y, x + width, y + height, hover ? accent : 0xFF333333);
            g.fill(x + 1, y + 1, x + width - 1, y + height - 1, hover ? 0xFF1C1C22 : 0xFF101014);
            g.fill(x + 1, y + 1, x + width - 1, y + 4, accent);

            Component name = Component.translatableWithFallback(
                    "structure." + o.id().getNamespace() + "." + o.id().getPath().replace('/', '.'),
                    getMessage().getString());
            List<FormattedCharSequence> lines = font.split(name, width - 12);
            for (int i = 0; i < Math.min(3, lines.size()); i++) {
                g.drawCenteredString(font, lines.get(i), x + width / 2, y + 18 + i * 11, 0xFFFFFF);
            }
            String mod = ModList.get().getModContainerById(o.id().getNamespace())
                    .map(c -> c.getModInfo().getDisplayName()).orElse(o.id().getNamespace());
            g.drawCenteredString(font, font.plainSubstrByWidth(mod, width - 8),
                    x + width / 2, y + 60, 0x888888);
            g.drawCenteredString(font, "X " + o.pos().getX() + "  Z " + o.pos().getZ(),
                    x + width / 2, y + 74, 0x666666);
            g.drawCenteredString(font, Component.translatable("eligealdea.choose"),
                    x + width / 2, y + height - 16, accent & 0xFFFFFF);
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
}
