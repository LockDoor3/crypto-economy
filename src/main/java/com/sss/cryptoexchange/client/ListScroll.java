package com.sss.cryptoexchange.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.util.function.IntConsumer;
import com.sss.cryptoeconomy.client.EconomyScrollbar;
import com.sss.cryptoeconomy.client.EconomyStyle;

import static com.sss.cryptoexchange.client.ExchangeTheme.*;

/** Shared row viewport and drag handle for the exchange lists. */
final class ListScroll {
    private Area area, track;
    private int row, count, maximum, target, wheelStep=1;
    private double position;
    private long updated;
    private boolean dragging;
    private double dragOffset;
    private IntConsumer change;
    // Existing Wallet row lane is 9px (7px track, 2px gap); statistics opts into a fixed wider external lane.
    private static final int DEFAULT_LANE=EconomyScrollbar.WIDTH+2;

    Area update(Area box, int rows, int height, int requested, IntConsumer changed, float speed) {
        return update(box, rows, height, requested, changed, speed, 1);
    }

    Area update(Area box, int rows, int height, int requested, IntConsumer changed, float speed, int step) {
        return update(box,rows,height,requested,changed,speed,step,0);
    }

    /** The caller includes this dedicated lane in its outer box even without overflow. */
    Area updateReserved(Area box,int rows,int height,int requested,IntConsumer changed,float speed,int reservedLane){
        return update(box,rows,height,requested,changed,speed,1,reservedLane);
    }

    private Area update(Area box,int rows,int height,int requested,IntConsumer changed,float speed,int step,int reservedLane){
        boolean newList = area == null || !area.equals(box) || row != height;
        wheelStep = Math.max(1, step);
        area = box;
        count = rows;
        row = height;
        maximum = Math.max(0, rows - Math.max(1, box.height() / height));
        target = clamp(requested);
        change = changed;
        if (target != requested) change.accept(target);
        long now = System.nanoTime();
        if (newList || dragging) position = target;
        else position += (target - position) * Math.min(1, (now - updated) * speed / 70_000_000.0);
        if (Math.abs(position - target) < .02) position = target;
        position = Math.max(0, Math.min(maximum, position));
        updated = now;
        track=maximum==0||box.width()<14?null:new Area(box.right()-EconomyScrollbar.WIDTH,box.y(),EconomyScrollbar.WIDTH,box.height());
        int lane=reservedLane>0?reservedLane:DEFAULT_LANE;
        return track==null&&reservedLane==0?box:new Area(box.x(),box.y(),Math.max(0,box.width()-lane),box.height());
    }

    int first() { return (int) position; }
    int displacement() { return (int) ((position - first()) * row); }
    boolean contains(double x, double y) { return area != null && area.contains(x, y); }
    int indexAt(double y) {
        return area == null || row == 0 ? Integer.MAX_VALUE : first() + ((int) (y - area.y()) + displacement()) / row;
    }

    void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (track == null || track.height() <= 0) return;
        var thumb = thumb();
        EconomyScrollbar.draw(graphics,EconomyStyle.theme(),track.x(),track.y(),track.width(),track.height(),
                thumb.y(),thumb.height(),dragging||thumb.contains(mouseX,mouseY));
    }

    boolean click(double x, double y) {
        if (track == null || !track.contains(x, y)) return false;
        var thumb = thumb();
        dragging = true;
        dragOffset = thumb.contains(x, y) ? y - thumb.y() : thumb.height() / 2.0;
        drag(y);
        return true;
    }

    boolean drag(double y) {
        if (!dragging || track == null) return false;
        int movement = Math.max(1, track.height() - thumb().height());
        move((int) Math.round((y - track.y() - dragOffset) * maximum / movement));
        position = target;
        return true;
    }

    void release() { dragging = false; }

    boolean wheel(double x, double y, double delta) {
        if (!contains(x, y)) return false;
        if (delta != 0) move(target + (delta < 0 ? wheelStep : -wheelStep));
        return true;
    }

    private void move(int value) {
        target = clamp(value);
        change.accept(target);
    }

    private int clamp(int value) { return Math.max(0, Math.min(maximum, value)); }

    private Area thumb() {
        int visible=Math.max(1,area.height()/Math.max(1,row));
        int height=Math.min(track.height(),Math.max(7,(int)Math.round(track.height()*visible/(double)Math.max(1,count))));
        int y=track.y()+(int)Math.round((track.height()-height)*position/Math.max(1,maximum));
        return new Area(track.x()+1,y,track.width()-2,height);
    }
}
