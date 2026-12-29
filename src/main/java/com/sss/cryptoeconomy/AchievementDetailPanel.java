package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules;
import com.sss.cryptoeconomy.achievement.AchievementDisplayProgress;
import com.sss.cryptoeconomy.achievement.AchievementSupplyView;
import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.UiEditBridge;
import com.sss.gambling.GamblingTheme;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Anchored inspector under the tier strip. Model changes with the server snapshot, not with FPS. */
final class AchievementDetailPanel {
    private AchievementDetailPanel() {}
    private static String key(Enum<?> value) { return value.name().toLowerCase(Locale.ROOT); }
    private static net.minecraft.network.chat.MutableComponent tr(String suffix) {
        return Component.translatable("crypto_economy.achievement." + suffix);
    }
    static final class Ink {
        final Component value;
        private Font measuredWith;
        private int width;
        Ink(Component value) { this.value = value; }
        int width(Font font) {
            if (measuredWith != font) { width = font.width(value); measuredWith = font; }
            return width;
        }
    }
    record Row(Ink label, Ink fraction, Ink compactFraction, int progress, boolean complete) {}
    static final class Model {
        final Ink title, percentage, status, reward, caveat;
        final Row[] rows;
        final boolean earned;
        final int material;
        private Font wrapFont;
        private int wrapRoom;
        private Ink[] wrapped;
        Ink[] rewardLines(Font font,int room){
            if(reward==null)return NO_LINES;
            if(wrapFont!=font||room!=wrapRoom||wrapped==null){
                wrapFont=font;wrapRoom=room;
                String[] parts=splitReward(reward.value.getString(),room,font::width);
                wrapped=parts.length==1?new Ink[]{reward}:new Ink[]{new Ink(Component.literal(parts[0])),new Ink(Component.literal(parts[1]))};
            }
            return wrapped;
        }
        Model(AchievementRules.Card card, boolean earned, boolean prerequisiteMet, boolean miningPartial, Locale locale, AchievementSupplyView supply) {
            String cat = key(card.category()), tier = key(card.tier());
            this.earned = earned;
            material = AchievementTierColors.argb(card.tier());
            title = new Ink(tr(cat + "." + tier).append("  \u00b7  ").append(tr("tier." + tier).withStyle(style -> style.withColor(material & 0xFFFFFF))));
            var summary = AchievementDisplayProgress.summarize(card, supply, false);
            percentage = new Ink(Component.literal(summary.known()
                ? AchievementDisplayProgress.percent(summary.basisPoints(), summary.belowPrecision(), locale) : "\u2014"));
            status = earned ? new Ink(tr("earned")) : !prerequisiteMet ? new Ink(tr("previous_tier")) : null;
            reward = card.tier() == AchievementRules.Tier.NETHERITE ? new Ink(Component.translatable("crypto_economy.achievement.reward_line",tr("reward." + cat))) : null;
            caveat = miningPartial && card.category() == AchievementRules.Category.MINING
                && card.tier() != AchievementRules.Tier.COPPER ? new Ink(tr("mining_partial")) : null;
            rows = new Row[card.requirements().size()];
            for (int i = 0; i < rows.length; i++) {
                var r = card.requirements().get(i);
                var condition = summary.conditions().get(i);
                String percent = AchievementDisplayProgress.percent(condition.basisPoints(),condition.belowPrecision(),locale);
                var label = tr("metric." + key(r.metric()));
                if (r.metric() == AchievementRules.Metric.WHOLE_COIN) {
                    String symbol = supply==null ? "" : supply.symbol();
                    Ink value = new Ink(!condition.known() ? tr("supply_unknown") : Component.literal(symbol.isEmpty()?percent:symbol+" \u00b7 "+percent));
                    rows[i] = new Row(new Ink(label), value, value, condition.basisPoints(), condition.complete());
                } else {
                    String full = fraction(r, false,locale), shortForm = fraction(r, true,locale);
                    Ink value = new Ink(Component.literal(full));
                    rows[i] = new Row(new Ink(label.append(" \u00b7 ").append(percent)), value,
                        shortForm.equals(full) ? value : new Ink(Component.literal(shortForm)), condition.basisPoints(), condition.complete());
                }
            }
        }
    }
    static Model model(AchievementRules.Card card, boolean earned, boolean prerequisiteMet, boolean miningPartial) {
        return model(card, earned, prerequisiteMet, miningPartial, Locale.US);
    }
    static Model model(AchievementRules.Card card, boolean earned, boolean prerequisiteMet, boolean miningPartial, Locale locale) {
        return model(card, earned, prerequisiteMet, miningPartial, locale, null);
    }
    static Model model(AchievementRules.Card card, boolean earned, boolean prerequisiteMet, boolean miningPartial, Locale locale, AchievementSupplyView supply) {
        return new Model(card, earned, prerequisiteMet, miningPartial, locale, supply);
    }
    private static char decimalSeparator(Locale locale){
        return java.text.DecimalFormatSymbols.getInstance(locale).getDecimalSeparator()==','?',':'.';
    }
    private static String decimal(String exact,Locale locale){
        return decimalSeparator(locale)==','?exact.replace('.',','):exact;
    }
    private static String fraction(AchievementRules.Requirement r, boolean compact,Locale locale) {
        boolean multiplier = r.metric() == AchievementRules.Metric.BEST_WIN_MULTIPLIER;
        boolean money = switch (r.metric()) {
            case WEALTH, BUILD_SPENT, MINING_USDT, TRADING_PROFIT, CRYPTO_VALUE, BEST_NET_WIN,
                ALL_GAMES_BEST_NET_WIN, GAMBLING_TURNOVER -> true;
            default -> false;
        };
        int decimals = money || multiplier ? 2 : 0;
        String unit = multiplier ? "\u00d7" : "";
        return number(r.current(), decimals, compact,locale) + unit + " / " + number(r.target(), decimals, compact,locale)
            + unit + (money ? " USDT" : "");
    }
    private static String number(BigInteger n, int scale, boolean compact,Locale locale) {
        BigDecimal v = new BigDecimal(n, scale);
        int digits = v.precision() - v.scale();
        if (compact && digits >= 4) {
            int power = (digits - 1) / 3 * 3;
            BigDecimal base = v.movePointLeft(power);
            BigDecimal shown = base.setScale(Math.max(0, 3 - (digits - power)), RoundingMode.DOWN).stripTrailingZeros();
            String suffix = switch (power) { case 3 -> "k"; case 6 -> "M"; case 9 -> "B"; case 12 -> "T"; default -> "e" + power; };
            return (shown.compareTo(base) == 0 ? "" : "\u2248") + decimal(shown.toPlainString(),locale) + suffix;
        }
        // Keep cents when an amount is fractional. No rounding or floating-point conversion.
        String exact = v.stripTrailingZeros().scale()>0&&scale==2?v.toPlainString():v.stripTrailingZeros().toPlainString();
        int end = exact.indexOf('.');
        if (end < 0) end = exact.length();
        char group = decimalSeparator(locale)==','?'.':',';
        StringBuilder grouped = new StringBuilder(decimal(exact,locale));
        int start=exact.startsWith("-")?1:0;
        for (int j = end - 3; j > start; j -= 3) grouped.insert(j,group);
        return grouped.toString();
    }

    private static final Ink[] NO_LINES=new Ink[0];
    /** Prefer two balanced whole-word lines to tiny single-line text. An unbreakable word is fitted by text(). */
    static String[] splitReward(String text,int width,java.util.function.ToIntFunction<String> measure){
        if(measure.applyAsInt(text)<=width)return new String[]{text};
        int best=-1,span=Integer.MAX_VALUE;
        for(int i=1;i<text.length()-1;i++)if(text.charAt(i)==' '){
            int w=Math.max(measure.applyAsInt(text.substring(0,i)),measure.applyAsInt(text.substring(i+1)));
            if(w<span){span=w;best=i;}
        }
        return best<0?new String[]{text}:new String[]{text.substring(0,best),text.substring(best+1)};
    }
    static int rewardMinHeight(int requirements,int otherNotes,int lines){
        return 34+10*(requirements+otherNotes+lines);
    }
    static int rewardColor(boolean light){return light?0xff963900:0xffffb563;}

    /** x/y/w/h are the reserved panel bounds in GUI coordinates; the pointer extends 4px above y. */
    static void draw(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h,
                     float pointerCenterX, Model m, float opacity) {
        if (m == null || w < 48 || h < 32 || !(opacity > 1f/255)) return;
        float a = Math.min(1, opacity);
        var p = EconomyStyle.theme();
        int fill = EconomyStyle.mix(p.window(), p.panel(), .48f);
        int border = EconomyStyle.mix(p.border(), m.material, p.light() ? .23f : .32f);
        int green = EconomyStyle.mix(p.positive(), p.light() ? 0xff14864b : 0xff5edb91, .54f);
        int text = fade(p.text(), a), muted = fade(p.muted(), a), accent = fade(green, a);
        int edge = fade(border, a), face = fade(fill, a);
        // Keep the 2px shadow inside the reserved bounds; never offset hitboxes or scale icons.
        EconomyStyle.panel(g, x + 1, y + 2, w - 2, h - 2, fade(p.shadow(), a*.36f), 0);
        AchievementSheetInk.panel(g,x,y,w,h-2,pointerCenterX,face,edge);

        // A short viewport keeps the same frame and hit boxes. Scale only its contents
        // if necessary to retain every condition, status and the separate reward footer.
        var rewardLines=m.rewardLines(font,Math.max(1,w-(w<160?12:16)));
        int lineCount=rewardLines.length;
        int otherNotes=(m.status!=null?1:0)+(m.caveat!=null?1:0);
        float zoom=lineCount==0?1f:Math.min(1f,(float)h/rewardMinHeight(m.rows.length,otherNotes,lineCount));
        g.pose().pushMatrix();
        try{
            g.pose().translate((float)x,(float)y);g.pose().scale(zoom,zoom);
            contents(g,font,(int)Math.floor(w/(double)zoom),(int)Math.ceil(h/(double)zoom),m,a,text,muted,accent,border,rewardLines);
        }finally{g.pose().popMatrix();}
    }
    private static void contents(GuiGraphicsExtractor g, Font font, int w, int h, Model m, float a,int text,int muted,int accent,int border,Ink[] rewardLines){
        var p=EconomyStyle.theme();
        int x=0,y=0;
        int pad = w < 160 ? 6 : 8, left = x + pad, right = x + w - pad, room = right - left;

        int n = m.rows.length;
        boolean tight = h < 56, normal = h >= 72;
        int headY = y + (normal ? 8 : 4), separatorY = headY + (normal ? 12 : 10);
        float headScale = tight ? .9f : 1f;
        int pctRoom = Math.min(room/3, Math.max(19, (int)Math.ceil(m.percentage.width(font)*headScale)));
        int titleLeft = left;
        if (m.earned) {
            // Permanent award is independent of today's wallet/holdings. Keep the actual % and bars.
            AchievementSheetInk.check(g,left,headY,8,accent);
            titleLeft += 12;
        }
        text(g,font,m.title,titleLeft,headY,right-titleLeft-pctRoom-4,headScale,text,false);
        text(g,font,m.percentage,right,headY,pctRoom,headScale,accent,true);
        g.fill(left, separatorY, right, separatorY+1, fade(border,a*.55f));

        int rowY = separatorY + (normal ? 4 : tight ? 2 : 4);
        int notes = (m.status != null ? 1 : 0) + (m.reward != null ? 1 : 0) + (m.caveat != null ? 1 : 0);
        int bottom = y+h-4;
        int noteHeight = normal ? 10 : 9;
        int noteReserve = rewardLines.length==0?Math.min(notes,normal ? 2 : 1)*noteHeight:
            (notes-1+rewardLines.length)*noteHeight+4;
        int stride = Math.max(10, Math.min(normal ? 24 : 18, (bottom-rowY-noteReserve)/n));
        int barH = stride >= 16 ? 4 : 2;
        int offset = stride >= 20 ? 12 : stride >= 14 ? 9 : 7;
        float lineScale = stride >= 20 ? 1f : stride >= 14 ? .9f : .76f;
        int barTrack = fade(EconomyStyle.mix(p.inset(),p.border(),p.light() ? .24f : .18f),a);
        for (int i=0; i<n; i++) {
            Row row = m.rows[i];
            int yy = rowY + i*stride;
            int checkRoom = row.complete ? 10 : 0;
            int labelWidth = row.label.width(font) + checkRoom;
            // Give short captions' unused space to large balances. Only abbreviate when exact digits won't fit.
            int maxRight = Math.max(room/2, room - 4 - Math.min(room/2, Math.round(labelWidth*lineScale)));
            Ink val = row.fraction.width(font)*Math.min(.9f,lineScale) <= maxRight ? row.fraction : row.compactFraction;
            int valueRoom = Math.min(maxRight, (int)Math.ceil(val.width(font)*lineScale));
            if(row.complete) AchievementSheetInk.check(g,left,yy,7,accent);
            text(g,font,row.label,left+checkRoom,yy,room-valueRoom-4-checkRoom,lineScale,text,false);
            text(g,font,val,right,yy,valueRoom,lineScale,muted,true);
            int by = yy+offset;
            GamblingTheme.economyRoundedBar(g,left,by,room,barH,barTrack);
            int amount = (int)((long)room*row.progress / 10_000);
            if (amount>0) GamblingTheme.economyRoundedBar(g,left,by,amount,barH,accent);
        }
        int noteY = rowY + (n-1)*stride + offset + barH + (normal ? 4 : 2);
        // Prerequisite first; never imply an earned bonus just because an objective is currently full.
        if (m.status != null && noteY+noteHeight-2 <= bottom) {
            text(g,font,m.status,left,noteY,room,normal?1f:.85f,m.earned ? accent : muted,false); noteY+=noteHeight;
        }
        if (m.caveat != null && noteY+noteHeight-2 <= bottom)
            text(g,font,m.caveat,left,noteY,room,normal?1f:.85f,muted,false);
        int rewardY=bottom-rewardLines.length*noteHeight;
        for(Ink line:rewardLines){
            text(g,font,line,left,rewardY,room,normal?1f:.85f,fade(rewardColor(p.light()),a),false);
            rewardY+=noteHeight;
        }
    }
    private static int fade(int argb, float opacity) {
        return EconomyStyle.alpha(argb, Math.round((argb >>> 24)*opacity));
    }
    private static void text(GuiGraphicsExtractor g, Font f, Ink ink, int anchor, int y, int room,
                             float cap, int color, boolean right) {
        if (room<=0) return;
        int width = Math.max(1, ink.width(f));
        float zoom = Math.min(cap, room/(float)width);
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)anchor,(float)y); g.pose().scale(zoom,zoom);
            UiEditBridge.drawString(g,f,ink.value,right ? -width : 0,0,color,false);
        } finally { g.pose().popMatrix(); }
    }
}

