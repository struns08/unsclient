package me.bleento.legit.client.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.CheckboxWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import java.util.function.Consumer;

import java.util.ArrayList;
import java.util.List;

public class MainGUIScreen extends Screen {

    public static final int COLOR_BACKGROUND = 0xAA070707; // Dark grey, semi transparent
    public static int COLOR_ACCENT = 0xFFD739FA; // Pink
    public static final int COLOR_DRAWER_BACKGROUND = 0xAA222222; // Dark grey, semi transparent
    public static final int COLOR_TEXT_PRIMARY = 0xFFFFFFFF; // White
    public static final int COLOR_TEXT_SECONDARY = 0xFFAAAAAA; // Grey
    public static final int COLOR_HOVERED = 0xFF333333; //Light grey

    private enum Page { MODULES, SETTINGS }
    private static Page activePage = Page.MODULES;

    private static String expandedModuleId = null;
    private static float expansionProgress = 0f;
    private static float targetExpansion = 0f;

    private final List<ClickableWidget> activeSubButtons = new ArrayList<>();

    private ClickableWidget activeExpandableButton = null;

    private int expandedAreaHeight = 0;

    private double scrollOffset = 0;
    private int contentHeight = 0;

    public MainGUIScreen() {
        super(Text.literal("Sisyphus"));
    }

    @Override
    protected void init() {
        this.clearChildren();
        this.activeSubButtons.clear();
        this.activeExpandableButton = null;

        int sidebarWidth = Math.max(100, (int) (this.width * 0.20));
        int padding = (int) (this.width * 0.02);
        int topOffset = (int) (this.height * 0.10);
        int sidebarBtnWidth = sidebarWidth - (padding * 2);
        int sidebarBtnHeight = 25;

        int contentStartX = sidebarWidth + padding;
        int contentWidth = this.width - sidebarWidth - (padding * 2);

        addDrawableChild(new SidebarButton(padding, topOffset, sidebarBtnWidth, sidebarBtnHeight, "Modules", activePage == Page.MODULES, b -> switchPage(Page.MODULES)));
        addDrawableChild(new SidebarButton(padding, topOffset + 2 * padding, sidebarBtnWidth, sidebarBtnHeight, "Settings", activePage == Page.SETTINGS, b -> switchPage(Page.SETTINGS)));

        if (activePage == Page.MODULES) {
            initModulesPage(contentStartX, topOffset, contentWidth, 40, padding);
        } else if (activePage == Page.SETTINGS) {
            initSettingsPage(contentStartX, topOffset, contentWidth, 40, padding);
        }
    }

    private void switchPage(Page newPage) {
        activePage = newPage;
        expandedModuleId = null;
        expansionProgress = 0f;
        targetExpansion = 0f;
        this.scrollOffset = 0;
        this.init();
    }

    private void initModulesPage(int x, int y, int w, int h, int padding) {
        int currentVirtualY = y;

        int renderY = (int) (currentVirtualY - scrollOffset);
        int nextRenderY = addExpandableModule(x, renderY, w, h, padding, "Fishing", Items.FISHING_ROD,
                "Fishing".equals(expandedModuleId),
                () -> {}
        );
        currentVirtualY += (nextRenderY - renderY);

        renderY = (int) (currentVirtualY - scrollOffset);
        nextRenderY = addExpandableModule(x, renderY, w, h, padding, "Mining", Items.IRON_PICKAXE,
                "Mining".equals(expandedModuleId),
                () -> {}
        );
        currentVirtualY += (nextRenderY - renderY);

        renderY = (int) (currentVirtualY - scrollOffset);
        nextRenderY = addExpandableModule(x, renderY, w, h, padding, "Garden", Items.IRON_HOE,
                "Garden".equals(expandedModuleId),
                () -> {}
        );
        currentVirtualY += (nextRenderY - renderY);

        renderY = (int) (currentVirtualY - scrollOffset);
        nextRenderY = addExpandableModule(x, renderY, w, h, padding, "QoL", Items.TOTEM_OF_UNDYING,
                "QoL".equals(expandedModuleId),
                () -> {}
        );
        currentVirtualY += (nextRenderY - renderY);

        this.contentHeight = currentVirtualY;
    }
    private void initSettingsPage(int x, int y, int w, int h, int padding) {
        int currentVirtualY = y;

        int renderY = (int) (currentVirtualY - scrollOffset);
        int nextRenderY = addExpandableModule(x, renderY, w, h, padding, "Theme", Items.PAINTING,
                "Theme".equals(expandedModuleId),
                () -> {},
                itemInput("Hex Color",
                        "#" + Integer.toHexString(COLOR_ACCENT).toUpperCase(),
                        (val) -> {
                    try
                    {
                        String clean = val.replace("#", "").trim();
                        if (clean.length() == 8) COLOR_ACCENT = (int) Long.parseLong(clean, 16);
                    }
                    catch (NumberFormatException ignored) {}
                }
                )
        );
        currentVirtualY += (nextRenderY - renderY);

        renderY = (int) (currentVirtualY - scrollOffset);
        nextRenderY = addExpandableModule(x, renderY, w, h, padding, "Something else", Items.COMMAND_BLOCK_MINECART,
                "Something else".equals(expandedModuleId),
                () -> {},
                itemButton("Example button", () -> {})
        );
        currentVirtualY += (nextRenderY - renderY);

        this.contentHeight = currentVirtualY;
    }
    private int addExpandableModule(int x, int y, int w, int h, int padding, String label, Item icon, boolean isActive, Runnable onMainClick, DrawerItem... drawerItems) {
        boolean isExpanded = label.equals(expandedModuleId);

        ModuleButton mainBtn = new ModuleButton(x, y, w, h, label, icon, isActive, () -> {
            if (isExpanded) {
                expandedModuleId = null;
                targetExpansion = 0f;
            } else {
                expandedModuleId = label;
                targetExpansion = 1f;
                expansionProgress = 0f;
            }
            this.init();
        });

        addDrawableChild(mainBtn);

        if (isExpanded) {
            this.activeExpandableButton = mainBtn;
        }

        int newY = y + h + padding;

        if (isExpanded && drawerItems.length > 0) {
            int offsetY = 5;

            for (DrawerItem item : drawerItems) {
                // Use .create() instead of manual builder
                ClickableWidget widget = item.create(x + 20, newY + offsetY, w - 40);

                addSelectableChild(widget);
                activeSubButtons.add(widget);

                offsetY += widget.getHeight() + 5;
            }
            this.expandedAreaHeight = offsetY + padding;
            newY += this.expandedAreaHeight;
        }

        return newY;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderInGameBackground(context);

        float speed = 0.05f * (delta * 5);
        if (Math.abs(expansionProgress - targetExpansion) > 0.001f) {
            expansionProgress = expansionProgress + (targetExpansion - expansionProgress) * speed;
        } else {
            expansionProgress = targetExpansion;
        }

        int sidebarWidth = Math.max(100, (int) (this.width * 0.20));
        int padding = (int) (this.width * 0.02);
        int topOffset = (int) (this.height * 0.10);

        RenderUtils.drawRoundedRect(context, 0, 0, sidebarWidth, height, COLOR_BACKGROUND);
        RenderUtils.drawRoundedOutline(context, 0, 0, sidebarWidth, height, COLOR_ACCENT);

        context.enableScissor(0, topOffset, this.width, this.height - topOffset);

        super.render(context, mouseX, mouseY, delta);

        // --- EXPANDABLE DRAWER RENDERING ---
        if (activeExpandableButton != null && !activeSubButtons.isEmpty() && expansionProgress > 0.01f) {
            int buttonBottom = activeExpandableButton.getY() + activeExpandableButton.getHeight();
            int currentDrawerHeight = (int) (expandedAreaHeight * expansionProgress);

            int drawerX = activeExpandableButton.getX() + 10;
            int drawerWidth = activeExpandableButton.getWidth() - 20;

            int radius = 10;
            int drawY = buttonBottom - radius;
            int drawHeight = currentDrawerHeight + radius;

            RenderUtils.drawRoundedRect(context, drawerX, drawY - radius, drawerWidth, drawHeight + radius, COLOR_DRAWER_BACKGROUND);
            RenderUtils.drawRoundedOutline(context, drawerX, drawY - radius, drawerWidth, drawHeight + radius, COLOR_ACCENT);

            int scissorY = buttonBottom;
            int scissorHeight = currentDrawerHeight;

            int safeY = Math.max(scissorY, topOffset);
            int safeHeight = Math.min(scissorHeight, (this.height - safeY));

            if (safeHeight > 0) {
                context.enableScissor(drawerX, safeY, drawerX + drawerWidth, safeY + safeHeight);

                for (ClickableWidget subBtn : activeSubButtons) {
                    subBtn.render(context, mouseX, mouseY, delta);
                }

                context.disableScissor();
            }

            activeExpandableButton.render(context, mouseX, mouseY, delta);
        }

        if (contentHeight > (this.height - topOffset)) {
            int scrollbarX = this.width - 6;
            int scrollbarHeight = (int) (((float)(this.height - topOffset) / contentHeight) * (this.height - topOffset));
            int scrollbarY = topOffset + (int) ((scrollOffset / (contentHeight - (this.height - topOffset))) * (this.height - topOffset - scrollbarHeight));
            context.fill(scrollbarX, scrollbarY, scrollbarX + 4, scrollbarY + scrollbarHeight, COLOR_ACCENT);
        }

        context.disableScissor();

        context.drawTextWithShadow(textRenderer, "Sisyphus client", padding, topOffset - 30, COLOR_TEXT_PRIMARY);
        String pageTitle = activePage.name().charAt(0) + activePage.name().substring(1).toLowerCase();
        context.drawTextWithShadow(textRenderer, pageTitle, sidebarWidth + padding, topOffset - 30, COLOR_TEXT_PRIMARY);
        context.drawTextWithShadow(textRenderer, "Configure your " + pageTitle.toLowerCase(), sidebarWidth + padding, topOffset - 15, COLOR_TEXT_SECONDARY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (activePage == Page.MODULES) {
            int topOffset = (int) (this.height * 0.10);
            int maxScroll = Math.max(0, contentHeight - (this.height - topOffset));
            this.scrollOffset = MathHelper.clamp(this.scrollOffset - (verticalAmount * 10), 0, maxScroll);
            this.init();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private interface DrawerItem {
        ClickableWidget create(int x, int y, int width);
    }

    private DrawerItem itemButton(String label, Runnable onClick) {
        return (x, y, w) -> ButtonWidget.builder(Text.literal(label), b -> onClick.run())
                .dimensions(x, y, w, 20).build();
    }

    private DrawerItem itemInput(String placeholder, String currentValue, Consumer<String> onChange) {
        return (x, y, w) -> {
            TextFieldWidget tf = new TextFieldWidget(textRenderer, x, y, w, 20, Text.literal(placeholder));
            tf.setMaxLength(32);
            tf.setText(currentValue);
            tf.setChangedListener(onChange);
            return tf;
        };
    }

    private DrawerItem itemCheckbox(String label, boolean isChecked, Consumer<Boolean> onToggle) {
        return (x, y, w) -> CheckboxWidget.builder(Text.literal(label), textRenderer)
                .pos(x, y)
                .checked(isChecked)
                .callback((checkbox, checked) -> onToggle.accept(checked))
                .build();
    }

    private DrawerItem itemSlider(String label, double value, double min, double max, Consumer<Double> onChange) {
        return (x, y, w) -> new SliderWidget(x, y, w, 20, Text.literal(label + ": " + String.format("%.1f", value)), (value - min) / (max - min)) {
            @Override
            protected void updateMessage() {
                double val = min + (this.value * (max - min));
                this.setMessage(Text.literal(label + ": " + String.format("%.1f", val)));
            }
            @Override
            protected void applyValue() {
                double val = min + (this.value * (max - min));
                onChange.accept(val);
            }
        };
    }

    private class SidebarButton extends ButtonWidget {
        private final boolean active;
        public SidebarButton(int x, int y, int width, int height, String message, boolean active, PressAction onPress) {
            super(x, y, width, height, Text.literal(message), onPress, DEFAULT_NARRATION_SUPPLIER);
            this.active = active;
        }
        @Override
        public void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
            if (active) RenderUtils.drawRoundedRect(context, getX(), getY(), width, height, COLOR_ACCENT);
            else if (isHovered()) RenderUtils.drawRoundedRect(context, getX(), getY(), width, height, COLOR_HOVERED);
            int textColor = active ? COLOR_TEXT_PRIMARY : COLOR_TEXT_SECONDARY;
            context.drawTextWithShadow(textRenderer, getMessage(), getX() + 10, getY() + (height - 8) / 2, textColor);
        }
    }

    public static void toggleMainGUIScreen(MinecraftClient client) {
        if (client.currentScreen instanceof MainGUIScreen) {
            client.setScreen(null);
        } else {
            client.setScreen(new MainGUIScreen());
        }
    }
}