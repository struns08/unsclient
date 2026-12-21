package com.ihanuat.client.GUI;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;

public class MainGUIScreen extends Screen {

    private static final float SCREEN_MARGIN_PERCENT = 0.05f;
    private static final float SIDEBAR_WIDTH_PERCENT = 0.25f;
    private static final float PADDING_PERCENT = 0.02f;
    private static final float BUTTON_HEIGHT_PERCENT = 0.06f;
    private static final float BUTTON_SPACING_PERCENT = 0.015f;

private static final int COLOR_BACKGROUND = 0xFF000000;        // black
private static final int COLOR_SIDEBAR_BACKGROUND = 0xFF1A1A1A; // gray
private static final int COLOR_ACCENT = 0xFF00FFFF;             // cyan

    private static String activeSection = "Modules";

    private static final Map<String, Section> SECTIONS = new LinkedHashMap<>();
    static {
        SECTIONS.put("General", MainGUIScreen::buildModulesSection);
        SECTIONS.put("Garden", MainGUIScreen::buildSettingsSection);
    }

    @FunctionalInterface
    private interface Section {
        void build(MainGUIScreen screen, int x, int y, int width);
    }

    public MainGUIScreen() {
        super(Component.literal("Ihanuat"));
    }

    private int panelX, panelY, panelWidth, panelHeight;

    // pamtimo bounds svakog dugmeta da bismo iza njega nacrtali stil pre nego sto se dugme renderuje
    private final List<int[]> buttonBounds = new ArrayList<>();

    @Override
    protected void init() {
        this.clearWidgets();
        this.buttonBounds.clear();

        panelX = (int) (this.width * SCREEN_MARGIN_PERCENT);
        panelY = (int) (this.height * SCREEN_MARGIN_PERCENT);
        panelWidth = (int) (this.width * (1f - SCREEN_MARGIN_PERCENT * 2));
        panelHeight = (int) (this.height * (1f - SCREEN_MARGIN_PERCENT * 2));

        int sidebarWidth = (int) (panelWidth * SIDEBAR_WIDTH_PERCENT);
        int padding = (int) (panelWidth * PADDING_PERCENT);
        int btnHeight = (int) (panelHeight * BUTTON_HEIGHT_PERCENT);
        int btnSpacing = (int) (panelHeight * BUTTON_SPACING_PERCENT);

        int sidebarY = panelY + padding;
        for (String label : SECTIONS.keySet()) {
            int bx = panelX + padding;
            int by = sidebarY;
            int bw = sidebarWidth - padding * 2;

            trackButton(bx, by, bw, btnHeight);
            addRenderableWidget(Button.builder(Component.literal(label), b -> {
                        activeSection = label;
                        this.init();
                    })
                    .bounds(bx, by, bw, btnHeight)
                    .build());
            sidebarY += btnHeight + btnSpacing;
        }

        int contentX = panelX + sidebarWidth + padding;
        int contentWidth = panelWidth - sidebarWidth - padding * 2;
        Section section = SECTIONS.get(activeSection);
        if (section != null) {
            section.build(this, contentX, panelY + padding, contentWidth);
        }
    }

    // pozovi ovo pre addRenderableWidget za svako dugme da bi dobilo isti stil
    private void trackButton(int x, int y, int width, int height) {
        buttonBounds.add(new int[]{x, y, width, height});
    }

    private static void buildModulesSection(MainGUIScreen screen, int x, int y, int width) {
        int btnHeight = (int) (screen.panelHeight * BUTTON_HEIGHT_PERCENT);
        screen.trackButton(x, y, width, btnHeight);
        screen.addRenderableWidget(Button.builder(Component.literal("Example module"), b -> {
            System.out.println("Test dugme");
        }).bounds(x, y, width, btnHeight).build());
    }

    private static void buildSettingsSection(MainGUIScreen screen, int x, int y, int width) {
        int btnHeight = (int) (screen.panelHeight * BUTTON_HEIGHT_PERCENT);
        screen.trackButton(x, y, width, btnHeight);
        screen.addRenderableWidget(Button.builder(Component.literal("Example setting"), b -> {

        }).bounds(x, y, width, btnHeight).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        int sidebarWidth = (int) (panelWidth * SIDEBAR_WIDTH_PERCENT);
    
        // panel pozadina + okvir
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, COLOR_BACKGROUND);
    
        // sidebar - malo svetlija pozadina preko panela
        graphics.fill(panelX, panelY, panelX + sidebarWidth, panelY + panelHeight, COLOR_SIDEBAR_BACKGROUND);
    
        graphics.outline(panelX, panelY, panelWidth, panelHeight, COLOR_ACCENT);
    
        // isti stil iza svakog dugmeta
        for (int[] b : buttonBounds) {
            graphics.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], COLOR_BACKGROUND);
            graphics.outline(b[0], b[1], b[2], b[3], COLOR_ACCENT);
        }
    
        super.extractRenderState(graphics, mouseX, mouseY, a);
    }
}