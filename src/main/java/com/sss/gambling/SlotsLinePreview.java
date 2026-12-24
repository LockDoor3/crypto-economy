package com.sss.gambling;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

import static com.sss.gambling.GamblingCards.Box;
import static com.sss.gambling.GamblingTheme.*;
import static com.sss.gambling.SlotsRules.*;
import static com.sss.gambling.SlotsView.t;

final class SlotsLinePreview {
    private static final String[] GROUPS = {"horizontal", "vertical", "diagonal", "vee", "zigzag"};
    private static final List<List<Integer>> INDEX = categories();
    private static final int SYMBOL = 2;
    private static final int DEMO_WAGER = 1000;
    private int group, selected;
    private boolean all, demo;

    static List<List<Integer>> categories() {
        var result = new ArrayList<List<Integer>>();
        for (String group : GROUPS) {
            var indices = new ArrayList<Integer>();
            for (int i = 0; i < LINES.size(); i++) if (LINES.get(i).group().equals(group)) indices.add(i);
            result.add(List.copyOf(indices));
        }
        return List.copyOf(result);
    }

    static int units(SlotsRules.Line line) {
        return (line.cells().length == ROWS ? VERTICAL : HORIZONTAL)[SYMBOL];
    }

    private static Box groupTabs(Box b) { return new Box(b.x() + 10, b.y() + 45, b.w() - 20, 17); }
    private static Box controls(Box b) { return new Box(b.x() + 11, b.y() + b.h() - 24, b.w() - 22, 16); }

    void click(Box b, double x, double y) {
        for (int i = 0; i < GROUPS.length; i++) {
            if (GamblingCards.cell(groupTabs(b), GROUPS.length, 1, 3, i).contains(x, y)) {
                if (group != i) { group = i; selected = 0; }
                return;
            }
        }
        int count = INDEX.get(group).size();
        for (int i = 0; i < 4; i++) {
            if (!GamblingCards.cell(controls(b), 4, 1, 4, i).contains(x, y)) continue;
            switch (i) {
                case 0 -> selected = Math.floorMod(selected - 1, count);
                case 1 -> all = !all;
                case 2 -> demo = !demo;
                case 3 -> selected = (selected + 1) % count;
            }
            return;
        }
    }

    void draw(GuiGraphicsExtractor g, Font font, Box b, int mx, int my) {
        var p = palette();
        List<Integer> lines = INDEX.get(group);
        var definition = LINES.get(lines.get(selected));
        for (int i = 0; i < GROUPS.length; i++) {
            Box tab = GamblingCards.cell(groupTabs(b), GROUPS.length, 1, 3, i);
            GamblingCards.buttonFace(g, font, tab, t(GROUPS[i]), i == group ? p.accent : p.border, true,
                tab.contains(mx, my) ? 1 : 0);
        }
        GamblingCards.text(g, font, t("line_position", t(GROUPS[group]), selected + 1, lines.size(),
            definition.cells().length, LINES.size()), b.center(), b.y() + 67, b.w() - 20, 1, p.text);
        int footer = controls(b).y();
        boolean compact = b.h() < 249;
        int infoTop = compact ? b.y() + 81 : footer - 74;
        Box grid = compact ? new Box(b.x() + 12, b.y() + 81, (b.w() - 30) * 55 / 100, footer - b.y() - 112)
            : new Box(b.x() + 12, b.y() + 81, b.w() - 24, infoTop - b.y() - 86);
        drawBoard(g, font, grid, definition, lines);
        Box info = compact ? new Box(grid.x() + grid.w() + 6, infoTop, b.w() - grid.w() - 30, footer - infoTop - 25)
            : new Box(b.x() + 12, infoTop, b.w() - 24, 49);
        drawRules(g, font, info);
        int value = units(definition);
        String factor = String.format(java.util.Locale.US, "%.2f×", value / (double) UNIT);
        long payout = (long) DEMO_WAGER * value / UNIT;
        GamblingCards.text(g, font, t("line_example", Items.GOLD_INGOT.getDefaultInstance().getHoverName(), definition.cells().length,
                factor, UsdtAmounts.exact(DEMO_WAGER), UsdtAmounts.exact(payout)),
            b.center(), footer - 16, b.w() - 24, .93f, p.accentText());
        Component[] texts = {Component.literal("‹"), t("line_all"), t("line_demo"), Component.literal("›")};
        for (int i = 0; i < texts.length; i++) {
            Box button = GamblingCards.cell(controls(b), 4, 1, 4, i);
            int color = i == 1 && all || i == 2 && demo ? p.accent : p.border;
            GamblingCards.buttonFace(g, font, button, texts[i], color, true, button.contains(mx, my) ? 1 : 0);
        }
    }

    private void drawBoard(GuiGraphicsExtractor g, Font font, Box box, Line picked, List<Integer> indices) {
        var p = palette();
        float cw = Math.min(box.w() / (float) COLS, 37f);
        float rh = Math.min(box.h() / (float) ROWS, 26f);
        float x = box.center() - cw * COLS / 2, y = box.y() + (box.h() - rh * ROWS) / 2;
        int mask = 0;
        for (int cell : picked.cells()) mask |= 1 << cell;
        GamblingShapes.rect(g, x - 2, y - 2, cw * COLS + 4, rh * ROWS + 4, 6, p.inset());
        for (int cell = 0; cell < CELLS; cell++) {
            float left = x + cell / ROWS * cw, top = y + cell % ROWS * rh;
            boolean selectedCell = (mask & 1 << cell) != 0;
            int fill = selectedCell ? mix(p.card, p.accent, .30f) : p.card;
            GamblingShapes.rect(g, left + 1, top + 1, cw - 2, rh - 2, 3, fill);
            if (demo) {
                int symbol = selectedCell ? cell == picked.cells()[1] ? WILD : SYMBOL : (cell * 5 + 3) % HORIZONTAL.length;
                SlotsView.drawSymbol(g, font, symbol, left + cw / 2, top + rh / 2,
                    Math.min(cw, rh) * (selectedCell ? .76f : .45f));
            }
        }
        
        g.pose().pushMatrix();
        try {
            g.nextStratum();
            if (all) {
                for (int index : indices) {
                    var line = LINES.get(index);
                    if (line != picked) SlotsView.line(g, line.cells(), x, y, cw, rh, GamblingMesh.alpha(p.accent, 47), 1, .30);
                }
            }
            SlotsView.line(g, picked.cells(), x, y, cw, rh, p.accentText(), 1, demo ? .60 : .82);
        } finally { g.pose().popMatrix(); }
    }

    private static void drawRules(GuiGraphicsExtractor g, Font font, Box b) {
        var p = palette();
        GamblingShapes.outline(g, b.x(), b.y(), b.w(), b.h(), 5, p.border, p.inset());
        Component rules = t("line_rules");
        var lines = font.split(rules, Math.max(12, b.w() - 12));
        float zoom = Math.min(1, (b.h() - 7f) / Math.max(9, lines.size() * 9f));
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(b.x() + 6),(float)(b.y() + 4));
            g.pose().scale((float)(zoom),(float)(zoom));
            for (int i = 0; i < lines.size(); i++) drawText(g, font, lines.get(i), 0, i * 9, p.secondaryText());
        } finally { g.pose().popMatrix(); }
    }
}
