package com.rigumi.playerlist.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.entity.player.PlayerEntity;
import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin extends DrawContext {
    @Shadow
    private Minecraft minecraft;

    @Inject(method = "render", at = @At("TAIL"))
    private void betaplayerlist$renderPlayerList(float tickDelta, boolean screenOpen, int mouseX, int mouseY, CallbackInfo ci) {
        if (!Keyboard.isKeyDown(Keyboard.KEY_TAB)) return;
        if (this.minecraft == null || this.minecraft.world == null || this.minecraft.player == null) return;
        if (this.minecraft.currentScreen != null) return;

        List<String> names = new ArrayList<>();
        for (Object obj : this.minecraft.world.players) {
            if (obj instanceof PlayerEntity) {
                String name = ((PlayerEntity) obj).name;
                if (name != null && !name.isEmpty()) {
                    names.add(name);
                }
            }
        }

        String localName = this.minecraft.player.name;
        if (localName != null && !localName.isEmpty() && !names.contains(localName)) {
            names.add(localName);
        }
        if (names.isEmpty()) return;

        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);

        int maxNameWidth = 0;
        for (String name : names) {
            int w = this.minecraft.textRenderer.getWidth(name);
            if (w > maxNameWidth) maxNameWidth = w;
        }

        String header = "Players (" + names.size() + ")";
        int headerWidth = this.minecraft.textRenderer.getWidth(header);
        if (headerWidth > maxNameWidth) maxNameWidth = headerWidth;

        int rowHeight = 10;
        int paddingX = 6;
        int paddingY = 4;
        int listWidth = maxNameWidth + paddingX * 2;
        int listHeight = paddingY * 2 + rowHeight + 2 + (names.size() * rowHeight);

        int scale = this.minecraft.options.guiScale;
        if (scale == 0) scale = 1000;
        int scaleFactor = 0;
        while (scaleFactor < scale
                && this.minecraft.displayWidth / (scaleFactor + 1) >= 320
                && this.minecraft.displayHeight / (scaleFactor + 1) >= 240) {
            scaleFactor++;
        }
        if (scaleFactor == 0) scaleFactor = 1;
        int width = this.minecraft.displayWidth / scaleFactor;
        int height = this.minecraft.displayHeight / scaleFactor;

        int left = (width - listWidth) / 2;
        int top = Math.max(10, height / 6);

        int bgColor = 0x80000000;
        int headerBgColor = 0xA0000000;
        int borderColor = 0x40FFFFFF;

        this.fill(left - 1, top - 1, left + listWidth + 1, top + listHeight + 1, borderColor);
        this.fill(left, top, left + listWidth, top + listHeight, bgColor);
        this.fill(left, top, left + listWidth, top + paddingY + rowHeight + 1, headerBgColor);

        int textX = left + paddingX;
        int y = top + paddingY;
        this.drawTextWithShadow(this.minecraft.textRenderer, header, textX, y, 0xFFFFFF55);
        y += rowHeight + 2;

        for (String name : names) {
            int color = name.equals(localName) ? 0xFFFFFFA0 : 0xFFFFFFFF;
            this.drawTextWithShadow(this.minecraft.textRenderer, name, textX, y, color);
            y += rowHeight;
        }
    }
}
