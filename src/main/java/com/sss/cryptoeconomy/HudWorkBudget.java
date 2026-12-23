package com.sss.cryptoeconomy;

import java.math.BigDecimal;
import java.util.Objects;

/** Client-thread bookkeeping: no deferred work, server state or texture handles. */
final class HudWorkBudget {
    private int cooldown;
    private boolean subscribed;

    boolean poll(boolean visible) {
        if (subscribed) return false;
        if (cooldown > 0) { cooldown--; return false; }
        if (!visible) return false;
        cooldown = 19;
        return true;
    }

    // Retry an initial request until acknowledged; after that only committed changes are pushed.
    void received() { subscribed = true; }
    void reset() { cooldown = 0; subscribed = false; }

    /** Single-entry layout cache; hits do not construct temporary key objects. */
    static final class LayoutCache<T> {
        private T layout;
        private BigDecimal balance;
        private Object font, language;
        private int w, h, x, y;
        private int styleFlags;

        T get(BigDecimal amount,Object currentFont,Object currentLanguage,int width,int height,int posX,int posY,int style) {
            return layout != null && font == currentFont && language == currentLanguage
                    && w == width && h == height && x == posX && y == posY && styleFlags == style
                    && Objects.equals(balance,amount) ? layout : null;
        }
        T put(T result,BigDecimal amount,Object currentFont,Object currentLanguage,int width,int height,int posX,int posY,int style) {
            layout=result; balance=amount; font=currentFont; language=currentLanguage;
            w=width; h=height; x=posX; y=posY; styleFlags=style;
            return result;
        }
        void clear() { layout=null; balance=null; font=null; language=null; }
    }
}
