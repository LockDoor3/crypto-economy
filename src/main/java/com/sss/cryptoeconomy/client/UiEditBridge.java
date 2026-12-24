package com.sss.cryptoeconomy.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Optional development-only rendering observation point. Without a companion, the only cost
 * is one null test per instrumented draw; no ids, measurements, allocations or pose changes.
 * Client render-thread only. Never applies to real GUI hitboxes or authoritative gameplay.
 */
public final class UiEditBridge {
    public interface Listener {
        // Original and result bounds are logical screen coordinates; alignment 0/1/2.
        // Return null for no preview override.
        float[] transform(String kind,String callSite,int x,int y,int width,int height,int alignment);
        /** Repeatable pure painters only. Old observers remain compatible with the six-float answer. */
        default float[] transform(String kind,String callSite,int x,int y,int width,int height,int alignment,
                                  boolean replayable,boolean layerable){
            return transform(kind,callSite,x,y,width,height,alignment);
        }
    }
    public interface Page {
        default String layoutPreviewPage(){return "page";}
        default boolean canPreviewLayout(){return true;}
    }
    public static Listener listener;
    public static Object previewScreen;
    private static int groupDepth,atomicDepth;
    private UiEditBridge() {}
    public static boolean previewing(Object screen){return previewScreen==screen;}

    public static final class Scope implements AutoCloseable {
        private final GuiGraphicsExtractor graphics;
        private final boolean grouped, pushed, atomic;
        private Scope(GuiGraphicsExtractor graphics,boolean grouped,boolean pushed,boolean atomic){
            this.graphics=graphics;this.grouped=grouped;this.pushed=pushed;this.atomic=atomic;
            if(grouped)groupDepth++;
            if(atomic)atomicDepth++;
        }
        @Override public void close(){
            try { if(pushed)graphics.pose().popMatrix(); }
            finally { if(atomic)atomicDepth--;if(grouped)groupDepth--; }
        }
    }

    public static Scope box(GuiGraphicsExtractor graphics,String kind,int x,int y,int w,int h){
        if(listener==null)return null;
        return begin(graphics,kind,null,x,y,w,h,0,x,y,w,h);
    }
    public static Scope text(GuiGraphicsExtractor graphics,int x,int y,int w,int h,int alignment){
        if(listener==null)return null;
        return begin(graphics,"text",null,x,y,w,h,alignment,x,y,w,h);
    }
    public static Scope namedBox(GuiGraphicsExtractor graphics,String kind,String name,int x,int y,int w,int h){
        if(listener==null)return null;
        return begin(graphics,kind,name,x,y,w,h,0,x,y,w,h);
    }
    /** Actual icon-only controls are one selectable object, including glyphs, face and shadow. */
    public static Scope widget(GuiGraphicsExtractor graphics,int x,int y,int w,int h,boolean atomic){
        if(listener==null)return null;
        return begin(graphics,"widget",null,x,y,w,h,0,x,y,w,h,atomic);
    }
    public static Scope namedWidget(GuiGraphicsExtractor graphics,String name,int x,int y,int w,int h,boolean atomic){
        if(listener==null)return null;
        return begin(graphics,"widget",name,x,y,w,h,0,x,y,w,h,atomic);
    }
    private static Scope begin(GuiGraphicsExtractor graphics,String kind,String name,int x,int y,int w,int h,int alignment,
                                int inkX,int inkY,int inkW,int inkH){
        return begin(graphics,kind,name,x,y,w,h,alignment,inkX,inkY,inkW,inkH,false);
    }
    private static Scope begin(GuiGraphicsExtractor graphics,String kind,String name,int x,int y,int w,int h,int alignment,
                                int inkX,int inkY,int inkW,int inkH,boolean atomic){
        Listener current=listener;
        if(current==null||w<1||h<1)return null;
        boolean text=kind.equals("text"), grouped=!text;
        // A grouped button owns its complete face/shadow/icon. Do not separately transform its
        // lower-level background painter. Text inside it remains separately editable.
        if(atomicDepth>0||groupDepth>0&&!text)return null;
        var matrix=graphics.pose();
        float sx=matrix.m00(),sy=matrix.m11();
        // Ignore rotated/mirrored/sheared/degenerate animation poses rather than misidentify bounds.
        if(!(sx>0&&sy>0)||Math.abs(matrix.m01())>.0001f||Math.abs(matrix.m10())>.0001f)return null;
        float absoluteX=x*sx+matrix.m20(),absoluteY=y*sy+matrix.m21();
        if(!Float.isFinite(absoluteX)||!Float.isFinite(absoluteY)||!Float.isFinite(w*sx)||!Float.isFinite(h*sy))return null;
        int ax=Math.round(absoluteX), ay=Math.round(absoluteY), aw=Math.max(1,Math.round(w*sx)), ah=Math.max(1,Math.round(h*sy));
        float[] edited;
        try {
            edited=current.transform(kind,name==null?callSite():name,ax,ay,aw,ah,alignment);
        } catch(RuntimeException failure) {
            // Diagnostics must not interrupt the underlying game's drawing.
            listener=null;
            edited=null;
        }
        if(edited==null||edited.length!=6)return grouped?new Scope(graphics,true,false,atomic):null;
        for(float value:edited)if(!Float.isFinite(value))return grouped?new Scope(graphics,true,false,atomic):null;
        if(edited[2]<=0||edited[3]<=0||edited[4]<=0)return grouped?new Scope(graphics,true,false,atomic):null;
        float offsetX=(edited[0]-ax)/sx,offsetY=(edited[1]-ay)/sy;
        float scaleX=edited[2]/aw,scaleY=edited[3]/ah;
        if(text){
            // Resize sets a label's alignment box; font scale remains uniform and independent.
            float scale=edited[4];
            float width=edited[2]/sx-inkW*scale,height=edited[3]/sy-inkH*scale;
            offsetX+=(edited[5]==2?width:edited[5]==1?width/2:0)-(inkX-x);
            offsetY+=height/2-(inkY-y);
            scaleX=scaleY=scale;
        }
        boolean pushed=offsetX!=0||offsetY!=0||scaleX!=1||scaleY!=1;
        if(pushed){
            graphics.pose().pushMatrix();
            graphics.pose().translate(inkX+offsetX,inkY+offsetY);
            graphics.pose().scale(scaleX,scaleY);
            graphics.pose().translate(-inkX,-inkY);
        }
        return new Scope(graphics,grouped,pushed,atomic);
    }

    private static final StackWalker WALKER=StackWalker.getInstance();
    private static String callSite(){
        // Technical source locations only; never use localized text, player names or numeric
        // contents. Caller chain disambiguates helpers reused by different windows and controls.
        return WALKER.walk(frames->{
            var caller=frames.filter(f->!f.getClassName().equals(UiEditBridge.class.getName()))
                .filter(f->f.getClassName().startsWith("com.sss."))
                .limit(3).toList();
            var id=new StringBuilder();
            for(var f:caller){
                String owner=f.getClassName();
                if(id.length()!=0)id.append('/');
                id.append(owner.substring(owner.lastIndexOf('.')+1)).append('.')
                    .append(f.getMethodName().replace('<','_').replace('>','_')).append(':').append(f.getLineNumber());
                if(id.length()>130)break;
            }
            return id.length()>135?id.substring(0,135):id.toString();
        });
    }

    private static int textEnd(GuiGraphicsExtractor g,Font font,String value,int x,int y,int color,boolean shadow){g.text(font,value,x,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(color),shadow);return x+font.width(value);}
    private static int textEnd(GuiGraphicsExtractor g,Font font,Component value,int x,int y,int color,boolean shadow){g.text(font,value,x,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(color),shadow);return x+font.width(value);}
    private static int textEnd(GuiGraphicsExtractor g,Font font,FormattedCharSequence value,int x,int y,int color,boolean shadow){g.text(font,value,x,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(color),shadow);return x+font.width(value);}
    public static int drawAlignedString(GuiGraphicsExtractor g,Font font,FormattedCharSequence value,int x,int y,
                                        int color,boolean shadow,int left,int top,int width,int height,int align,int measured){
        if(listener==null)return textEnd(g,font,value,x,y,color,shadow);
        return repeatable(g,"text",left,top,width,height,align,x,y,measured,font.lineHeight,
                ()->textEnd(g,font,value,x,y,color,shadow),x+measured);
    }
    public static int drawAlignedString(GuiGraphicsExtractor g,Font font,String value,int x,int y,
                                        int color,boolean shadow,int left,int top,int width,int height,int align){
        if(listener==null)return textEnd(g,font,value,x,y,color,shadow);
        int measured=font.width(value);
        return repeatable(g,"text",left,top,width,height,align,x,y,measured,font.lineHeight,
                ()->textEnd(g,font,value,x,y,color,shadow),x+measured);
    }
    public static int drawString(GuiGraphicsExtractor g,Font font,String value,int x,int y,int ink,boolean shadow){
        if(listener==null)return textEnd(g,font,value,x,y,ink,shadow);
        int measured=font.width(value);
        return repeatable(g,"text",x,y,measured,font.lineHeight,0,x,y,measured,font.lineHeight,
                ()->textEnd(g,font,value,x,y,ink,shadow),x+measured);
    }
    public static int drawString(GuiGraphicsExtractor g,Font font,Component value,int x,int y,int ink,boolean shadow){
        if(listener==null)return textEnd(g,font,value,x,y,ink,shadow);
        int measured=font.width(value);
        return repeatable(g,"text",x,y,measured,font.lineHeight,0,x,y,measured,font.lineHeight,
                ()->textEnd(g,font,value,x,y,ink,shadow),x+measured);
    }
    public static int drawString(GuiGraphicsExtractor g,Font font,FormattedCharSequence value,int x,int y,int ink,boolean shadow){
        if(listener==null)return textEnd(g,font,value,x,y,ink,shadow);
        int measured=font.width(value);
        return repeatable(g,"text",x,y,measured,font.lineHeight,0,x,y,measured,font.lineHeight,
                ()->textEnd(g,font,value,x,y,ink,shadow),x+measured);
    }
    public static void drawCenteredString(GuiGraphicsExtractor g,Font font,String value,int x,int y,int ink){
        if(listener==null){g.centeredText(font,value,x,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink));return;}
        int width=font.width(value);
        repeatable(g,"text",x-width/2,y,width,font.lineHeight,1,x-width/2,y,width,font.lineHeight,
                ()->{g.centeredText(font,value,x,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink));return 0;},0);
    }
    public static void drawCenteredString(GuiGraphicsExtractor g,Font font,Component value,int x,int y,int ink){
        if(listener==null){g.centeredText(font,value,x,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink));return;}
        int width=font.width(value);
        repeatable(g,"text",x-width/2,y,width,font.lineHeight,1,x-width/2,y,width,font.lineHeight,
                ()->{g.centeredText(font,value,x,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink));return 0;},0);
    }
    public static void drawCenteredString(GuiGraphicsExtractor g,Font font,FormattedCharSequence value,int x,int y,int ink){
        if(listener==null){g.centeredText(font,value,x,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink));return;}
        int width=font.width(value);
        repeatable(g,"text",x-width/2,y,width,font.lineHeight,1,x-width/2,y,width,font.lineHeight,
                ()->{g.centeredText(font,value,x,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink));return 0;},0);
    }

    /** Pure render callbacks only: invoking a painter must not mutate widget/game state. */
    public static boolean observing(){return listener!=null;}
    public static void paintBox(GuiGraphicsExtractor g,String kind,int x,int y,int w,int h,Runnable painter){
        if(listener==null){painter.run();return;}
        repeatable(g,kind,x,y,w,h,0,x,y,w,h,()->{painter.run();return 0;},0);
    }
    private record ReplayGeometry(float sx,float sy,int ax,int ay,int aw,int ah,int alignment,
                                  int x,int y,int inkX,int inkY,int inkW,int inkH,boolean text){}
    private record Deferred(GuiGraphicsExtractor graphics,org.joml.Matrix3x2f pose,
                            ReplayGeometry geometry,float[] edit,java.util.function.IntSupplier painter,int rank,int sequence){}
    private static final java.util.ArrayList<Deferred> DEFERRED=new java.util.ArrayList<>();
    private static final int MAX_REPLAY_COPIES=64,MAX_DEFERRED=4096;
    public static void clearDeferred(){DEFERRED.clear();}
    /** Actual callback paint order on a separate development-only layer surface. */
    public static void flushDeferred(GuiGraphicsExtractor graphics){
        if(DEFERRED.isEmpty())return;
        Listener current=listener;
        try{
            listener=null;
            DEFERRED.sort(java.util.Comparator.comparingInt(Deferred::rank).thenComparingInt(Deferred::sequence));
            graphics.nextStratum();
            for(Deferred job:DEFERRED){
                if(job.graphics()!=graphics)continue;
                graphics.pose().pushMatrix();
                try{
                    graphics.pose().set(job.pose());
                    drawReplay(graphics,job.geometry(),job.edit(),job.painter());

                }finally{graphics.pose().popMatrix();}
            }
        }finally{listener=current;DEFERRED.clear();}
    }
    private static boolean unscissored(GuiGraphicsExtractor graphics){return graphics.peekScissorStack()==null;}
    private static ReplayGeometry geometry(GuiGraphicsExtractor graphics,int x,int y,int w,int h,int alignment,
                                            int inkX,int inkY,int inkW,int inkH,boolean text){
        var matrix=graphics.pose();float sx=matrix.m00(),sy=matrix.m11();
        if(!(sx>0&&sy>0)||Math.abs(matrix.m01())>.0001f||Math.abs(matrix.m10())>.0001f)return null;
        float px=x*sx+matrix.m20(),py=y*sy+matrix.m21();
        if(!Float.isFinite(px)||!Float.isFinite(py)||!Float.isFinite(w*sx)||!Float.isFinite(h*sy))return null;
        return new ReplayGeometry(sx,sy,Math.round(px),Math.round(py),Math.max(1,Math.round(w*sx)),
                Math.max(1,Math.round(h*sy)),alignment,x,y,inkX,inkY,inkW,inkH,text);
    }
    private static boolean valid(float[] plan,int start){
        if(plan==null||plan.length<start+6)return false;
        for(int i=start;i<start+6;i++)if(!Float.isFinite(plan[i]))return false;
        return plan[start+2]>0&&plan[start+3]>0&&plan[start+4]>0&&plan[start+4]<=4;
    }
    private static float[] segment(float[] plan,int offset){
        return java.util.Arrays.copyOfRange(plan,offset,offset+6);
    }
    private static int repeatable(GuiGraphicsExtractor graphics,String kind,int x,int y,int w,int h,int alignment,
                                  int inkX,int inkY,int inkW,int inkH,java.util.function.IntSupplier painter,int fallback){
        Listener current=listener;boolean text=kind.equals("text");
        if(current==null||w<1||h<1||atomicDepth>0||groupDepth>0&&!text)return painter.getAsInt();
        var geo=geometry(graphics,x,y,w,h,alignment,inkX,inkY,inkW,inkH,text);
        if(geo==null)return painter.getAsInt();
        boolean layerable=groupDepth==0&&unscissored(graphics);
        float[] plan;
        try{plan=current.transform(kind,callSite(),geo.ax(),geo.ay(),geo.aw(),geo.ah(),alignment,true,layerable);}
        catch(RuntimeException failure){listener=null;plan=null;}
        if(!valid(plan,0))return drawReplay(graphics,geo,null,painter);
        boolean structured=plan.length>=10;
        int copies=structured?(int)plan[9]:0;
        if(copies<0||copies>MAX_REPLAY_COPIES||structured&&plan.length!=10+7*copies)
            return drawReplay(graphics,geo,segment(plan,0),painter);
        boolean hidden=structured&&plan[6]==1f;
        boolean defer=structured&&plan[7]==1f&&layerable&&DEFERRED.size()+copies+1<=MAX_DEFERRED;
        int result=fallback;
        if(!hidden){
            if(defer)queue(graphics,geo,segment(plan,0),painter,(int)plan[8]);
            else result=drawReplay(graphics,geo,segment(plan,0),painter);
        }
        for(int i=0;i<copies;i++){
            int at=10+7*i;
            if(!valid(plan,at))continue;
            if(defer)queue(graphics,geo,segment(plan,at),painter,(int)plan[at+6]);
            else drawReplay(graphics,geo,segment(plan,at),painter);
        }
        return result;
    }
    private static void queue(GuiGraphicsExtractor graphics,ReplayGeometry geo,float[] edit,java.util.function.IntSupplier painter,int rank){
        DEFERRED.add(new Deferred(graphics,new org.joml.Matrix3x2f(graphics.pose()),
                geo,edit,painter,rank,DEFERRED.size()));
    }
    private static int drawReplay(GuiGraphicsExtractor graphics,ReplayGeometry geo,float[] edit,java.util.function.IntSupplier painter){
        // A structural-only proposal preserves exact original fractional placement and text alignment.
        if(edit==null||(edit[0]==geo.ax()&&edit[1]==geo.ay()&&edit[2]==geo.aw()&&edit[3]==geo.ah()
                &&edit[4]==1&&edit[5]==geo.alignment())){
            try(var scope=new Scope(graphics,!geo.text(),false,false)){return painter.getAsInt();}
        }
        float dx=(edit[0]-geo.ax())/geo.sx(),dy=(edit[1]-geo.ay())/geo.sy();
        float sx=edit[2]/geo.aw(),sy=edit[3]/geo.ah();
        if(geo.text()){
            float scale=edit[4],w=edit[2]/geo.sx()-geo.inkW()*scale,h=edit[3]/geo.sy()-geo.inkH()*scale;
            dx+=(edit[5]==2?w:edit[5]==1?w/2:0)-(geo.inkX()-geo.x());
            dy+=h/2-(geo.inkY()-geo.y());sx=sy=scale;
        }
        graphics.pose().pushMatrix();
        try(var scope=new Scope(graphics,!geo.text(),true,false)){
            graphics.pose().translate(geo.inkX()+dx,geo.inkY()+dy);
            graphics.pose().scale(sx,sy);
            graphics.pose().translate(-geo.inkX(),-geo.inkY());
            return painter.getAsInt();
        }
    }
}
