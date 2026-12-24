package com.sss.gambling;

import static com.sss.gambling.GamblingNetwork.*;

/** All game captions share the original history-bar baseline; utility pages stay unchanged. */
public final class GamblingTitleLayoutTest {
    public static void main(String[] args) {
        int checks = 0;
        for (int windowY = -80; windowY <= 500; windowY++) {
            for (int game = CRASH; game <= PLINKO; game++) {
                int actual = GamblingScreen.sectionTitleY(game, windowY);
                if (actual != windowY + 42)
                    throw new AssertionError("Unequal game title baseline: " + game + " / " + actual);
                checks++;
            }
            for (int section = PLINKO + 1; section <= PLINKO + 3; section++) {
                if (GamblingScreen.sectionTitleY(section, windowY) != windowY + 44)
                    throw new AssertionError("Utility title changed: " + section);
                checks++;
            }
        }
        System.out.println("Gambling title alignment PASS: " + checks + " coordinates.");
    }
}
