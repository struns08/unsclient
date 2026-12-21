package me.bleento.legit.client.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

public class ModuleButton extends ButtonWidget {

    private final Item icon;
    private final boolean isToggled;

    private static final int  COLOR_BACKGROUND_MODULE_INACTIVE = 0xFF141414;
    private static final int COLOR_OUTLINE_INACTIVE = 0xFF222222;

    public ModuleButton(int x, int y, int width, int height, String title, Item icon, boolean isToggled, Runnable onClick) {
        super(x, y, width, height, Text.literal(title), (button) -> onClick.run(), DEFAULT_NARRATION_SUPPLIER);
        this.icon = icon;
        this.isToggled = isToggled;
    }

    @Override
    public void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        boolean hovered = isHovered();

        int backgroundColor;
        backgroundColor = hovered ? MainGUIScreen.COLOR_HOVERED : COLOR_BACKGROUND_MODULE_INACTIVE;
        int outlineColor = isToggled ? MainGUIScreen.COLOR_ACCENT : COLOR_OUTLINE_INACTIVE;

        RenderUtils.drawRoundedRect(context, getX(), getY(), width, height, backgroundColor);
        RenderUtils.drawRoundedOutline(context, getX(), getY(), width, height, outlineColor);

        if (icon != null) context.drawItem(new ItemStack(icon), getX() + 10, getY() + (height - 16) / 2);

        int textX = getX() + 35;
        int textY = getY() + (height - 8) / 2;
        int textColor = isToggled ? MainGUIScreen.COLOR_TEXT_PRIMARY : MainGUIScreen.COLOR_TEXT_SECONDARY;

        context.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, getMessage(), textX, textY, textColor);
    }
}
