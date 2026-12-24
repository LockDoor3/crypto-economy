package com.sss.mining;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import static com.sss.mining.Mining.tr;

public final class Profile extends Screen {
    private final Screen parent;
    private final CompoundTag data;
    private int offset;
    private Profile(Screen parent,CompoundTag data){super(tr("mining"));this.parent=parent;this.data=data;}
    static boolean portfolio(Screen screen){
        if(screen==null||!screen.getClass().getName().equals("com.sss.cryptoexchange.client.ExchangeScreen"))return false;
        try{
            var tab=screen.getClass().getDeclaredField("tab");tab.setAccessible(true);
            var modal=screen.getClass().getDeclaredField("dialog");modal.setAccessible(true);
            return "PORTFOLIO".equals(String.valueOf(tab.get(screen)))&&modal.get(screen)==null;
        }catch(ReflectiveOperationException|RuntimeException e){return false;}
    }
    static void open(CompoundTag t){
        var mc=Minecraft.getInstance();
        if(portfolio(mc.gui.screen()))mc.gui.setScreen(new Profile(mc.gui.screen(),t));
    }
    public void onClose(){minecraft.gui.setScreen(parent);}
    public boolean isPauseScreen(){return false;}
    public boolean mouseScrolled(double x,double y,double horizontal,double delta){
        int size=data.getListOrEmpty("History").size();
        offset=Math.max(0,Math.min(size-9,offset-(int)Math.signum(delta)));return true;
    }
    public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float pt){
        extractBackground(g,mx,my,pt);
        int x=width/2-154,y=height/2-99;
        g.fill(x,y,x+308,y+198,0xff101124);g.fill(x,y,x+308,y+2,0xffa46aff);
        g.text(font,"\u2039  "+title.getString(),x+10,y+10,0xffe7f2ff);
        g.text(font,tr("stats"),x+10,y+32,0xff9fb6ce);
        g.text(font,tr("history"),x+142,y+32,0xff9fb6ce);
        var list=data.getListOrEmpty("History");
        for(int i=0;i<9;i++){
            int top=y+48+14*i;
            g.fill(x+6,top-2,x+302,top+11,i%2==0?0xff14172b:0xff0d1122);
            String key=Rules.COINS[i];
            g.text(font,key,x+10,top,0xffe7f2ff);
            g.text(font,Rig.decimal(data.getStringOr(key,"")).stripTrailingZeros().toPlainString(),x+44,top,0xff45d9a3);
            if(i+offset<list.size()){
                var row=list.getCompoundOrEmpty(i+offset);int c=row.getIntOr("Coin",0);
                String time=new java.text.SimpleDateFormat("dd.MM HH:mm").format(new java.util.Date(row.getLongOr("Time",0)));
                g.text(font,time+"  "+Rules.COINS[c]+"  "+Rig.decimal(row.getStringOr("Amount","")).stripTrailingZeros().toPlainString(),x+142,top,0xffe7f2ff);
            }
        }
        if(data.getBooleanOr("Queued",false))g.text(font,tr("pending"),x+10,y+181,0xffffad64);
    }
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event,boolean doubleClick){if(event.y()<height/2-72)onClose();return true;}
}
