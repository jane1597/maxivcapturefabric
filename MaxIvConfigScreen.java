package com.maxivcapture;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Simple built-in config screen; no Cloth Config dependency required. */
@Environment(EnvType.CLIENT)
public final class MaxIvConfigScreen extends Screen {
    private final Screen parent;

    public MaxIvConfigScreen(Screen parent) {
        super(Component.literal("Max IV Capture Settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int columnWidth = Math.min(260, (this.width - 50) / 2);
        int leftX = (this.width - (columnWidth * 2 + 10)) / 2;
        int rightX = leftX + columnWidth + 10;
        int rowY = Math.max(42, (this.height - 220) / 2);
        int row = 0;

        String[] toggles = Config.TOGGLES;
        for (int i = 0; i < toggles.length; i++) {
            final String name = toggles[i];
            int x = (i % 2 == 0) ? leftX : rightX;
            int y = rowY + (i / 2) * 25;
            addRenderableWidget(Button.builder(toggleLabel(name), button -> {
                Config.set(name, !Config.get(name));
                button.setMessage(toggleLabel(name));
                refreshRuntimeSettings();
            }).bounds(x, y, columnWidth, 20).build());
        }
        row = (toggles.length + 1) / 2;

        addNumberButton(leftX, rowY + row * 25, columnWidth, "Ball multiplier", 
                new double[]{1, 2, 3, 5, 10, 20}, () -> Config.ballMultiplier,
                value -> Config.ballMultiplier = value, true);
        addNumberButton(rightX, rowY + row * 25, columnWidth, "EXP Share ratio",
                new double[]{0, 0.25, 0.5, 1, 1.5, 2, 5}, () -> Config.expShareRatio,
                value -> Config.expShareRatio = value, false);
        addIntButton(leftX, rowY + (row + 1) * 25, columnWidth, "Crop growth",
                new int[]{1, 2, 5, 10, 25, 50, 100}, () -> Config.cropGrowthMultiplier,
                value -> Config.cropGrowthMultiplier = value);
        addIntButton(rightX, rowY + (row + 1) * 25, columnWidth, "Pasture drops/hour",
                new int[]{0, 3, 60, 360, 720, 3600}, () -> Config.pastureDropsPerHour,
                value -> Config.pastureDropsPerHour = value);
        addIntButton(leftX, rowY + (row + 2) * 25, columnWidth, "Berry stage seconds",
                new int[]{30, 60, 120, 300, 600, 1200}, () -> Config.cobblemonStageSeconds,
                value -> Config.cobblemonStageSeconds = value);
        addNumberButton(leftX, rowY + (row + 3) * 25, columnWidth, "Pokémon EXP multiplier",
                new double[]{1, 1.5, 2, 3, 5, 10, 20}, () -> Config.expGainMultiplier,
                value -> Config.expGainMultiplier = value, false);
        addNumberButton(rightX, rowY + (row + 3) * 25, columnWidth, "Money gain (restart)",
                new double[]{1, 1.5, 2, 3, 5, 10, 20}, () -> Config.moneyGainMultiplier,
                value -> Config.moneyGainMultiplier = value, false);
        addNumberButton(rightX, rowY + (row + 4) * 25, columnWidth, "Held item power",
                new double[]{1, 2, 3, 5, 10}, () -> Config.heldItemPowerMultiplier,
                value -> Config.heldItemPowerMultiplier = value, false);

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> {
            Config.save();
            Minecraft.getInstance().setScreen(parent);
        }).bounds(this.width / 2 - 100, this.height - 32, 200, 20).build());
    }

    private static Component toggleLabel(String name) {
        return Component.literal(name + ": " + (Config.get(name) ? "ON" : "OFF"));
    }

    private void addNumberButton(int x, int y, int width, String label, double[] choices,
                                 DoubleGetter getter, DoubleSetter setter, boolean isBall) {
        Button button = Button.builder(numberLabel(label, getter.get()), b -> {
            double current = getter.get();
            int next = 0;
            for (int i = 0; i < choices.length; i++) {
                if (Math.abs(choices[i] - current) < 0.0001) { next = (i + 1) % choices.length; break; }
                if (i == choices.length - 1) next = 0;
            }
            setter.set(choices[next]);
            Config.save();
            b.setMessage(numberLabel(label, getter.get()));
            if (isBall) {
                try { BallBuff.apply(); } catch (Throwable ignored) {}
            } else if (label.equals("Held item power")) {
                try { LuckBattle.push(); } catch (Throwable ignored) {}
            }
        }).bounds(x, y, width, 20).build();
        addRenderableWidget(button);
    }

    private void addIntButton(int x, int y, int width, String label, int[] choices,
                              IntGetter getter, IntSetter setter) {
        addRenderableWidget(Button.builder(numberLabel(label, getter.get()), b -> {
            int current = getter.get();
            int next = 0;
            for (int i = 0; i < choices.length; i++) {
                if (choices[i] == current) { next = (i + 1) % choices.length; break; }
                if (i == choices.length - 1) next = 0;
            }
            setter.set(choices[next]);
            Config.save();
            b.setMessage(numberLabel(label, getter.get()));
        }).bounds(x, y, width, 20).build());
    }

    private static Component numberLabel(String label, double value) {
        return Component.literal(label + ": " + (value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value)));
    }
    private static Component numberLabel(String label, int value) {
        return Component.literal(label + ": " + value);
    }

    private void refreshRuntimeSettings() {
        try { LuckBattle.push(); } catch (Throwable ignored) {}
        try { BallBuff.apply(); } catch (Throwable ignored) {}
    }

    @Override
    public void render(net.minecraft.client.gui.GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);
        super.render(graphics, mouseX, mouseY, delta);
    }

    @FunctionalInterface private interface DoubleGetter { double get(); }
    @FunctionalInterface private interface DoubleSetter { void set(double value); }
    @FunctionalInterface private interface IntGetter { int get(); }
    @FunctionalInterface private interface IntSetter { void set(int value); }
}
