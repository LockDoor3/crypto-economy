package com.sss.gambling;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

import static com.sss.gambling.CasesView.t;
import static com.sss.gambling.GamblingTheme.palette;

record CasesTooltip(int item, List<Component> details) {
    static CasesTooltip history(GamblingNetwork.Result result) {
        var drop = CasesRules.Outcome.decode(result.detail());
        long net = result.payout() - result.wager();
        var theme = palette();
        int ink = net > 0 ? theme.winText() : net < 0 ? theme.loss() : theme.secondaryText();
        var rows = new ArrayList<>(context(drop.difficulty(), drop.multiplier()));
        rows.add(t("round.wager", GamblingScreen.format(result.wager())));
        rows.add(t("round.paid", GamblingScreen.format(result.payout())));
        rows.add(t("net", GamblingScreen.signed(BigInteger.valueOf(net))).copy().withStyle(style -> style.withColor(ink)));
        if (result.completedAt() > 0) {
            rows.add(Component.literal(RoundHistoryBar.roundDate(result.completedAt()))
                    .withStyle(style -> style.withColor(theme.secondaryText())));
        }
        return new CasesTooltip(drop.item(), rows);
    }

    static CasesTooltip possibleDrop(CasesRules.Difficulty difficulty, int item) {
        var drop = difficulty.drops.get(item);
        var rows = new ArrayList<>(context(difficulty, drop.multiplier()));
        var format = java.text.NumberFormat.getPercentInstance(java.util.Locale.US);
        format.setMaximumFractionDigits(3);
        rows.add(t("cases.drop_chance", format.format(drop.weight() / (double) CasesRules.WEIGHT_TOTAL)));
        return new CasesTooltip(item, rows);
    }

    private static List<Component> context(CasesRules.Difficulty difficulty, int multiplier) {
        return List.of(t("cases.difficulty_label", t(difficulty.key())), t("round.multiplier", CasesView.multiplier(multiplier)));
    }
}
