package com.rigumi.playerlist.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.entity.player.PlayerEntity;
import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin extends DrawContext {
    @Shadow
    private Minecraft minecraft;

    @Unique
    private static final List<String> betaplayerlist$serverPlayers = new ArrayList<>();

    @Unique
    private static long betaplayerlist$lastServerListMs = 0L;

    @Unique
    private static long betaplayerlist$lastRequestMs = 0L;

    @Unique
    private static boolean betaplayerlist$awaitingList = false;

    @Unique
    private static long betaplayerlist$awaitingSinceMs = 0L;

    @Inject(method = "addChatMessage", at = @At("HEAD"), cancellable = true)
    private void betaplayerlist$onChatMessage(String message, CallbackInfo ci) {
        if (message == null) return;
        if (!betaplayerlist$awaitingList) return;

        // Timeout so we don't swallow unrelated chat forever.
        if (System.currentTimeMillis() - betaplayerlist$awaitingSinceMs > 3000L) {
            betaplayerlist$awaitingList = false;
            return;
        }

        String plain = betaplayerlist$stripColors(message).trim();
        String lower = plain.toLowerCase();

        // Plugin format (preferred, deterministic):
        // "[BPL] Players(2): foo, bar"
        if (lower.startsWith("[bpl] players(") && plain.contains(":")) {
            String namesPart = plain.substring(plain.indexOf(':') + 1).trim();
            betaplayerlist$setServerPlayers(namesPart);
            betaplayerlist$awaitingList = false;
            ci.cancel();
            return;
        }

        // Common vanilla/bukkit formats:
        // "Connected players: foo, bar"
        // "There are 2/20 players online:" (sometimes followed by names line)
        // "Player list: foo, bar"
        if (lower.startsWith("connected players:") || lower.startsWith("player list:")) {
            String namesPart = plain.substring(plain.indexOf(':') + 1).trim();
            betaplayerlist$setServerPlayers(namesPart);
            betaplayerlist$awaitingList = false;
            ci.cancel();
            return;
        }

        if (lower.startsWith("there are ") && lower.contains("players online")) {
            // Keep waiting for the actual names line; hide this header if it came as a response to our request.
            // If names are on same message after ':', parse them.
            int idx = plain.indexOf(':');
            if (idx >= 0 && idx + 1 < plain.length()) {
                String namesPart = plain.substring(idx + 1).trim();
                if (!namesPart.isEmpty()) {
                    betaplayerlist$setServerPlayers(namesPart);
                    betaplayerlist$awaitingList = false;
                    ci.cancel();
                    return;
                }
            }
            // Hide the header line; next line may contain names.
            ci.cancel();
            return;
        }

        // If we were awaiting and get a plain comma-separated names line shortly after, accept it.
        // This is a fallback for servers that emit names on a second line.
        if (betaplayerlist$looksLikeNamesLine(plain)) {
            betaplayerlist$setServerPlayers(plain);
            betaplayerlist$awaitingList = false;
            ci.cancel();
        }
    }

    @Unique
    private static boolean betaplayerlist$looksLikeNamesLine(String plain) {
        if (plain.isEmpty()) return false;
        if (plain.startsWith("<") || plain.startsWith("[")) return false;
        if (plain.contains(": ")) return false;
        // names separated by commas/spaces, no chatty punctuation
        return plain.matches("[A-Za-z0-9_§, ]{1,200}");
    }

    @Unique
    private static void betaplayerlist$setServerPlayers(String namesPart) {
        betaplayerlist$serverPlayers.clear();
        if (namesPart != null) {
            String cleaned = namesPart.replace("§", ""); // strip leftover markers if any
            String[] parts = cleaned.split(",");
            for (String part : parts) {
                String name = part.trim();
                if (!name.isEmpty() && !betaplayerlist$serverPlayers.contains(name)) {
                    betaplayerlist$serverPlayers.add(name);
                }
            }
        }
        betaplayerlist$lastServerListMs = System.currentTimeMillis();
    }

    @Unique
    private static String betaplayerlist$stripColors(String s) {
        if (s == null) return "";
        // Strip legacy section-sign color codes.
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§' && i + 1 < s.length()) {
                i++; // skip color code char
                continue;
            }
            out.append(c);
        }
        return out.toString();
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void betaplayerlist$renderPlayerList(float tickDelta, boolean screenOpen, int mouseX, int mouseY, CallbackInfo ci) {
        if (!Keyboard.isKeyDown(Keyboard.KEY_TAB)) return;
        if (this.minecraft == null || this.minecraft.world == null || this.minecraft.player == null) return;
        if (this.minecraft.currentScreen != null) return;

        betaplayerlist$maybeRequestServerList();

        List<String> names = new ArrayList<>();

        // Prefer recent /list response (works for all online players on servers that support /list).
        boolean useServerList = (System.currentTimeMillis() - betaplayerlist$lastServerListMs) < 10000L
                && !betaplayerlist$serverPlayers.isEmpty();
        if (useServerList) {
            names.addAll(betaplayerlist$serverPlayers);
        } else {
            for (Object obj : this.minecraft.world.players) {
                if (obj instanceof PlayerEntity) {
                    String name = ((PlayerEntity) obj).name;
                    if (name != null && !name.isEmpty()) {
                        names.add(name);
                    }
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

    @Unique
    private void betaplayerlist$maybeRequestServerList() {
        // Only meaningful in multiplayer (network handler present).
        if (this.minecraft == null || this.minecraft.player == null) return;
        if (this.minecraft.isWorldRemote() == false) return;

        long now = System.currentTimeMillis();
        if (now - betaplayerlist$lastRequestMs < 3000L) return;
        if (betaplayerlist$awaitingList && now - betaplayerlist$awaitingSinceMs < 3000L) return;

        betaplayerlist$lastRequestMs = now;
        betaplayerlist$awaitingList = true;
        betaplayerlist$awaitingSinceMs = now;
        this.minecraft.player.sendChatMessage("/list");
    }
}
