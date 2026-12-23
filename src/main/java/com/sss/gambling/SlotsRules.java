package com.sss.gambling;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.random.RandomGenerator;

final class SlotsRules {
    static final int COLS = 6, ROWS = 5, CELLS = COLS * ROWS;
    static final int TOTEM = 8, SCATTER = 9, SUPER_SCATTER = 10, WILD = 11, TOKEN = 12;
    static final int BASE = 0, SECOND = 1, BONUS = 2, SUPER = 3;
    static final int BOOST_WILD = 17;
    private static final int[] WILD_BOOSTS = {2, 5, 10};
    static final int[] WILD_TICKETS = {4, 1, 1};
    static final int MAX_WIN = 50_000, ROUND_CASCADES = 12, MAX_BONUS_SPINS = 40;
    static final int FREE_START = 10, RETRIGGER = 5;
    // Allows multi-token wins (2 × 5 × 10), with a finite Super Bonus tail across up to 40 spins.
    static final int SUPER_MULTIPLIER_CAP = 100;
    static final int UNIT = 100;
    static final long MIN_WAGER = 100, MIN_BUY = 10_000;
    static final long MAX_WAGER = Long.MAX_VALUE / (MAX_WIN * UNIT);
    static final int[] COINS = {2, 5, 10, 25, 50};
    private static final int[] COIN_THRESHOLDS = {880, 978, 998, 999, 1000};
    static final int[][] WEIGHTS = {
            {4078, 2672, 1450, 850, 500, 220, 100, 30, 8, 8, 1, 80, 3},
            {4086, 2672, 1450, 850, 500, 220, 100, 30, 0, 8, 1, 80, 3},
            {4156, 2620, 1450, 850, 500, 220, 100, 30, 0, 30, 4, 24, 16},
            {4107, 2620, 1450, 850, 500, 220, 100, 30, 0, 4, 14, 95, 10}
    };
    static final int[] HORIZONTAL = {320, 558, 1055, 1905, 3402, 10885, 32654, 115650};
    static final int[] VERTICAL = {172, 300, 572, 1048, 1836, 5850, 18368, 62588};

    record Line(String group, int[] cells) {}
    record Buy(int mode, int spins, int costHundredths) {}
    static final List<Buy> BUYS = List.of(new Buy(BONUS, 10, 1255),
            new Buy(BONUS, 25, 4184), new Buy(SUPER, 10, 5639));
    static final List<Line> LINES = lines();

    record Win(int line, int symbol, int units) {}
    record Step(int[] board, List<Win> wins, int removed, int activated, long payout,
                int multiplierBefore, int multiplier) {}
    record Spin(List<Step> steps, int previousMode, int mode, int secondAdded) {}

    static final class Round {
        long wager, spent, payout, bonusStart;
        int mode, remaining, completed, second, grantedBonus, spins, free, cascades, bonuses, supers, totems, buy;
        int superMultiplier = 1;
        int[] board;

        Round(long wager, long spent, int[] board, int buy) {
            this.wager = wager;
            this.spent = spent;
            this.board = board.clone();
            this.buy = buy;
            if (buy > 0) {
                Buy offer = BUYS.get(buy - 1);
                startBonus(offer.mode(), offer.spins());
            }
        }

        boolean active() { return !maxWin() && (spins == 0 || remaining > 0 || second > 0); }
        boolean maxWin() { return payout == wager * MAX_WIN; }
        long multiplierHundredths() { return payout * UNIT / wager; }

        private void startBonus(int next, int added) {
            if (mode < BONUS) { bonusStart = payout; bonuses += next == BONUS ? 1 : 0; }
            if (next == SUPER && mode != SUPER) {
                supers++;
                superMultiplier = 1;
            }
            mode = next;
            second = 0;
            int granted = Math.min(added, MAX_BONUS_SPINS - grantedBonus);
            remaining += granted;
            grantedBonus += granted;
        }
    }

    static boolean token(int code) { return code >= TOKEN && code < BOOST_WILD; }
    static boolean boostedWild(int code) { return code >= BOOST_WILD && code < BOOST_WILD + WILD_BOOSTS.length; }
    static boolean wild(int code) { return code == WILD || boostedWild(code); }
    static int symbol(int code) { return boostedWild(code) ? WILD : token(code) ? TOKEN : code; }
    static int coin(int code) { return COINS[code - TOKEN]; }
    static int boost(int code) { return boostedWild(code) ? WILD_BOOSTS[code - BOOST_WILD] : coin(code); }

    static int applyBoost(int running, int code, int mode) {
        int value = boost(code);
        if (mode == BONUS) return running + value;
        return Math.min(mode == SUPER ? SUPER_MULTIPLIER_CAP : MAX_WIN, running * value);
    }

    static long cascadePayout(long wager, long currentPayout, int units, int multiplier) {
        long boosted = Math.min(MAX_WIN * (long) UNIT, (long) units * multiplier);
        return Math.min(wager * MAX_WIN - currentPayout, wager * boosted / UNIT);
    }

    static int coinTickets(int index) {
        return COIN_THRESHOLDS[index] - (index == 0 ? 0 : COIN_THRESHOLDS[index - 1]);
    }
    static boolean sticky(int code, int mode) {
        return code == SCATTER || code == SUPER_SCATTER || wild(code) && mode >= BONUS;
    }

    static int[] initialBoard() {
        int[] board = new int[CELLS];
        for (int i = 0; i < CELLS; i++) board[i] = (i * 3 + i / ROWS) % 5;
        return board;
    }

    static int[] progress(int[] board) {
        int[] next = initialBoard();
        for (int i = 0; i < CELLS; i++)
            if (board[i] == SCATTER || board[i] == SUPER_SCATTER) next[i] = board[i];
        return next;
    }

    static int count(int[] board, int value) {
        int result = 0;
        for (int item : board) if (item == value) result++;
        return result;
    }

    static Spin spin(Round round, RandomGenerator rng, boolean trace) {
        if (!round.active()) throw new IllegalStateException("Slots round has ended");
        int mode = round.mode >= BONUS ? round.mode : round.spins == 0 ? BASE : SECOND;
        int[] board = round.board;
        int oldTotems = round.totems;
        if (mode >= BONUS) {
            round.remaining--;
            round.free++;
        } else if (mode == SECOND) {
            round.second--;
            round.free++;
        }
        round.spins++;

        for (int i = 0; i < CELLS; i++) if (!sticky(board[i], mode)) board[i] = -1;
        fill(round, mode, rng);
        List<Step> steps = trace ? new ArrayList<>() : List.of();
        long paidWildLines = 0;
        for (int tumble = 0; ; tumble++) {
            int removed = 0, amount = 0, wildBoosts = 0;
            List<Win> wins = trace ? new ArrayList<>() : List.of();
            for (int j = 0; j < LINES.size(); j++) {
                int[] cells = LINES.get(j).cells();
                int match = -1;
                for (int cell : cells) {
                    int item = board[cell];
                    if (wild(item)) continue;
                    if (item >= TOTEM || match != -1 && item != match) { match = -2; break; }
                    match = item;
                }
                if (match == -2) continue;
                if (match == -1) {
                    if ((paidWildLines & 1L << j) != 0) continue;
                    paidWildLines |= 1L << j;
                    match = HORIZONTAL.length - 1;
                }
                int value = (cells.length == ROWS ? VERTICAL : HORIZONTAL)[match];
                amount += value;
                if (trace) wins.add(new Win(j, match, value));
                for (int cell : cells) {
                    int code = board[cell];
                    if (!sticky(code, mode)) removed |= 1 << cell;
                    if (mode == SUPER && boostedWild(code)) wildBoosts |= 1 << cell;
                }
            }
            boolean superBonus = mode == SUPER;
            int before = superBonus ? round.superMultiplier : mode == BONUS ? 0 : 1;
            int running = before, activated = wildBoosts, spentTokens = 0;
            if (amount > 0 || superBonus) {
                for (int i = 0; i < CELLS; i++) {
                    int bit = 1 << i;
                    if (token(board[i])) spentTokens |= bit;
                    else if ((wildBoosts & bit) == 0) continue;
                    running = applyBoost(running, board[i], mode);
                }
            }
            int multiplier = Math.max(1, running);
            if (superBonus) round.superMultiplier = multiplier;
            activated |= spentTokens;
            removed |= spentTokens;
            long payout = cascadePayout(round.wager, round.payout, amount, multiplier);
            round.payout += payout;
            if (amount > 0) round.cascades++;
            if (trace) steps.add(new Step(board.clone(), List.copyOf(wins), removed, activated, payout, before, multiplier));
            for (int cells = wildBoosts; cells != 0; cells &= cells - 1) board[Integer.numberOfTrailingZeros(cells)] = WILD;
            if (round.maxWin() || amount == 0 || removed == 0 || tumble + 1 == ROUND_CASCADES) {
                for (int cells = spentTokens; cells != 0; cells &= cells - 1) board[Integer.numberOfTrailingZeros(cells)] = -1;
                break;
            }

            for (int i = 0; i < CELLS; i++) if ((removed & 1 << i) != 0) board[i] = -1;
            for (int c = 0; c < COLS; c++) {
                // Compact only within the spaces delimited by a locked symbol.
                int target = c * ROWS + ROWS - 1;
                for (int i = target; i >= c * ROWS; i--) {
                    if (sticky(board[i], mode)) target = i - 1;
                    else if (board[i] >= 0) {
                        int item = board[i];
                        board[i] = -1;
                        board[target--] = item;
                    }
                }
            }
            fill(round, mode, rng);
        }

        if (round.maxWin()) {
            round.remaining = round.second = 0;
        } else {
            int stars = count(board, SCATTER), hearts = count(board, SUPER_SCATTER);
            if (hearts >= 3 && mode != SUPER) {
                clear(board, SUPER_SCATTER);
                if (stars >= 3) clear(board, SCATTER);
                round.startBonus(SUPER, mode == BONUS ? RETRIGGER : FREE_START);
            } else if (mode < BONUS && stars >= 3) {
                clear(board, SCATTER);
                round.startBonus(BONUS, FREE_START);
            } else if (mode >= BONUS && (stars >= 3 || hearts >= 3)) {
                if (stars >= 3) clear(board, SCATTER);
                if (hearts >= 3) clear(board, SUPER_SCATTER);
                round.startBonus(mode, RETRIGGER);
            } else if (mode == BASE) round.second = round.totems;
        }
        if (!round.active() && round.mode >= BONUS) {
            round.completed = round.mode;
            round.superMultiplier = 1;
            round.board = initialBoard();
        }
        return new Spin(steps, mode, round.mode, round.totems - oldTotems);
    }

    private static void clear(int[] board, int symbol) {
        for (int i = 0; i < CELLS; i++) if (board[i] == symbol) board[i] = i % 5;
    }

    private static void fill(Round round, int mode, RandomGenerator rng) {
        int stars = count(round.board, SCATTER), hearts = count(round.board, SUPER_SCATTER);
        for (int i = 0; i < CELLS; i++) {
            if (round.board[i] >= 0) continue;
            int item, number;
            do {
                number = rng.nextInt(10_000);
                int[] weights = WEIGHTS[mode];
                item = 0;
                while (number >= weights[item]) number -= weights[item++];
            } while (item == SCATTER && stars >= 3 || item == SUPER_SCATTER && hearts >= 3
                    || item == TOTEM && round.totems >= 3);
            if (item == SCATTER) stars++;
            if (item == SUPER_SCATTER) hearts++;
            if (item == TOTEM) round.totems++;
            if (item == WILD && mode == SUPER) {
                for (int j = 0; j < WILD_TICKETS.length; j++) {
                    if (number < WILD_TICKETS[j]) { item = BOOST_WILD + j; break; }
                    number -= WILD_TICKETS[j];
                }
            }
            if (item == TOKEN) {
                int ticket = rng.nextInt(1000), index = 0;
                while (ticket >= COIN_THRESHOLDS[index]) index++;
                item += index;
            }
            round.board[i] = item;
        }
    }

    static long cost(long wager, int buy) {
        if (buy == 0) return wager;
        return (wager * BUYS.get(buy - 1).costHundredths() + UNIT - 1) / UNIT;
    }

    private static List<Line> lines() {
        List<Line> lines = new ArrayList<>();
        for (int row = 0; row < ROWS; row++) rows(lines, "horizontal", row, row, row, row, row, row);
        for (int c = 0; c < COLS; c++) {
            int[] line = new int[ROWS];
            for (int r = 0; r < ROWS; r++) line[r] = c * ROWS + r;
            lines.add(new Line("vertical", line));
        }
        int[][] slopes = {{0,0,1,2,3,4},{0,1,1,2,3,4},{0,1,2,2,3,4},{0,1,2,3,3,4},{0,1,2,3,4,4},{0,1,1,2,2,3}};
        int[][] valleys = {{0,1,2,2,1,0},{0,1,2,3,2,1},{1,2,3,2,1,0},{1,2,3,3,2,1},{0,1,2,3,4,3},{3,4,3,2,1,0}};
        int[][] zigzags = {{0,1,0,1,0,1},{1,2,1,2,1,2},{2,3,2,3,2,3},{3,4,3,4,3,4},
                {0,2,0,2,0,2},{1,3,1,3,1,3},{1,2,3,2,3,4},{0,2,1,3,2,4}};
        reflect(lines, "diagonal", slopes);
        reflect(lines, "vee", valleys);
        reflect(lines, "zigzag", zigzags);
        return List.copyOf(lines);
    }

    private static void reflect(List<Line> lines, String group, int[][] patterns) {
        for (int[] pattern : patterns) {
            rows(lines, group, pattern);
            rows(lines, group, Arrays.stream(pattern).map(row -> ROWS - 1 - row).toArray());
        }
    }

    private static void rows(List<Line> lines, String group, int... rows) {
        int[] cells = new int[COLS];
        for (int c = 0; c < COLS; c++) cells[c] = c * ROWS + rows[c];
        lines.add(new Line(group, cells));
    }
}
