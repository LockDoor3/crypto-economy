package com.sss.cryptoeconomy.realty;

/** Geometry for time cards and a bounded scrollable cost frame, in GUI pixels. */
record RealtyOrderDetailLayout(int timeY, int timeHeight, int financeY, int financeBottom,
                               int headTop, int headingY, int rowsY, int rowsBottom,
                               int step, int visibleRows, int contentInset) {
    static final int PANEL_INSET = 4;
    private static final int DETAIL_BOTTOM_GAP = 4;

    private record Density(int timeOffset, int timeHeight, int gap, int verticalInset, int innerRowPadding) {}
    private static final Density ROOMY = new Density(38,28,4,6,6);
    private static final Density MEDIUM = new Density(36,22,4,4,4);
    private static final Density COMPACT = new Density(34,18,2,2,2);

    static RealtyOrderDetailLayout forWindow(int top, int footer, int height, int lineHeight) {
        int bottom = detailBottom(footer) - PANEL_INSET;
        Density size = height >= 195 && hasRow(ROOMY, top, bottom, lineHeight) ? ROOMY
                : hasRow(MEDIUM, top, bottom, lineHeight) ? MEDIUM : COMPACT;
        int timeY = top + size.timeOffset();
        int financeY = timeY + size.timeHeight() + size.gap();
        int headTop = financeY + size.verticalInset();
        int step = lineHeight + size.innerRowPadding();
        int rows = headTop + step;
        int end = bottom - size.verticalInset();
        int fit = Math.max(0, (end - rows) / step);
        return new RealtyOrderDetailLayout(timeY, size.timeHeight(), financeY, bottom, headTop,
                headTop + size.innerRowPadding() / 2, rows, end, step, fit, size == ROOMY ? 6 : 4);
    }

    private static boolean hasRow(Density size, int top, int bottom, int lineHeight) {
        int required= size.timeOffset() + size.timeHeight() + size.gap()
                + 2 * size.verticalInset() + 2 * (lineHeight + size.innerRowPadding());
        return bottom - top >= required;
    }

    static int detailBottom(int footer) { return footer - DETAIL_BOTTOM_GAP; }

    int rowTop(int i) { return rowsY + i * step; }
    int rowTextY(int i, int lineHeight) { return rowTop(i) + (step - lineHeight) / 2; }

    record TimingCell(int left, int width) {}
    static TimingCell timingCell(int width, int index) {
        int usable = width - 3 * PANEL_INSET;
        int half = usable / 2;
        return index == 0 ? new TimingCell(PANEL_INSET, half)
                : new TimingCell(2 * PANEL_INSET + half, usable - half);
    }

    record ActionCell(int left,int width) {}
    static ActionCell action(int w,int pad,int count,int index) {
        if(count<1||count>5||index<0||index>=count)throw new IllegalArgumentException("Invalid action index");
        int gap=4, usable=w-2*pad-gap*(count-1);
        int start=usable*index/count;
        return new ActionCell(pad+start+gap*index,usable*(index+1)/count-start);
    }

    // Keep the existing footer intact on narrow/short screens; the upgrade action can sit beside the name.
    static boolean hasUpgradeFooter(int height) { return height >= 175; }
    static int upgradeContentFooter(int footer, int height, boolean upgrading) {
        return upgrading && hasUpgradeFooter(height) ? footer - 22 : footer;
    }

    record SpeedDialog(int x, int y, int width, int height) {
        int footer() { return y + height - 23; }
        int toneRow() { return y + 85; }
        int line(int i) { return y + 20 + i * 14; }
    }

    static SpeedDialog speedDialog(int x, int y, int w, int h) {
        int width = Math.min(256, w - 12);
        int height = 128;
        return new SpeedDialog(x + (w - width) / 2, y + (h - height) / 2, width, height);
    }

    record OrderTrack(int statusWidth,int endCountWidth,int left,int right){
        int width(){return right-left;}
        int center(){return left+width()/2;}
    }

    /** Fixed columns across cards; neither a longer status nor an extra digit moves the track. */
    static OrderTrack orderTrack(int cardWidth){
        int sideBudget=Math.max(0,cardWidth/2-19);
        int status=Math.min(sideBudget,Math.min(145,cardWidth*2/5));
        int count=Math.min(sideBudget,Math.min(116,cardWidth/3));
        int inset=Math.min(cardWidth/2,13+Math.max(status,count));
        return new OrderTrack(status,count,inset,cardWidth-inset);
    }

    static int progressFill(int width,int placed,int planned,boolean completed){
        if(completed)return Math.max(0,width);
        if(planned<=0)return 0;
        return (int)((long)Math.max(0,width)*Math.max(0,Math.min(placed,planned))/planned);
    }

    int maxScroll(int rows) { return Math.max(0, rows - visibleRows); }
}
