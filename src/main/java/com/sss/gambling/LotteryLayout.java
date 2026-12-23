package com.sss.gambling;

import static com.sss.gambling.GamblingCards.Box;
import static com.sss.gambling.LotteryRules.Type;

final class LotteryLayout {
    private LotteryLayout() {}

    static Box brushArea(Box area) {
        return new Box(area.x() + 5, area.y() + 20, area.w() - 10, area.h() - 62);
    }

    static Box ticketBox(Box area, Type type) {
        double ratio = type == Type.LUCKY ? 1.68 : 1.31;
        int w = Math.max(1, Math.min(area.w(), (int) (area.h() * ratio)));
        int h = Math.max(1, (int) (w / ratio));
        return new Box(area.center() - w / 2, area.y() + (area.h() - h) / 2, w, h);
    }

    static Box cell(Box box, Type type, int i) {
        int w = box.w(), h = box.h();
        if (type == Type.LUCKY) {
            double centerX = switch (i) {
                case 0 -> .152; case 1 -> .346; case 2 -> .540; case 3 -> .249; case 4 -> .443; default -> .806;
            };
            double centerY = i < 3 ? .441 : i < 5 ? .731 : .586;
            int size = Math.max(1, Math.round(h * .258f));
            return new Box(box.x() + (int) (w * centerX) - size / 2, box.y() + (int) (h * centerY) - size / 2, size, size);
        }
        int size = Math.max(1, Math.round(h * .187f));
        return new Box(box.x() + (int) (w * (.135 + (i % 5) * .182)) - size / 2,
            box.y() + (int) (h * (.370 + (i / 5) * .207)) - size / 2, size, size);
    }
}
