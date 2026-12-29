package com.sss.mining;

import net.minecraft.client.Minecraft;
import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.MenuCloseKeys;
import com.sss.cryptoeconomy.client.MenuNavigationPress;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import static com.sss.mining.Mining.tr;

public final class Profile extends Screen {
    private final Screen parent;
    private final CompoundTag data;
    private int offset;
    private final EconomyStyle.Motion backMotion=new EconomyStyle.Motion();
    private final MenuNavigationPress backNavigation=new MenuNavigationPress(()->minecraft!=null&&minecraft.gui.screen()==this,()->com.sss.cryptoeconomy.client.GuiInput.held(0));
    private int backButton=-1;
    private void queueBack(int button){if(backNavigation.requestClose("back",this::onClose))backButton=button;}
    private void backNow(){backNavigation.closeNow("back",this::onClose);}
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
    @Override protected void init(){backNavigation.cancel();backButton=-1;}
    @Override public void tick(){if(minecraft==null||!minecraft.isWindowActive()){backNavigation.cancel();backButton=-1;}}
    @Override public void removed(){backNavigation.cancel();backButton=-1;super.removed();}
    public void onClose(){backNavigation.cancel();backButton=-1;if(minecraft!=null&&minecraft.gui.screen()==this)minecraft.gui.setScreen(parent);}
    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent ceInput){int key=ceInput.key(),scan=ceInput.keycode(),mods=ceInput.modifiers();
        boolean close=key==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE||MenuCloseKeys.inventory(minecraft,ceInput);
        if(close){if(MenuCloseKeys.accept(key))backNow();return true;}
        if(backNavigation.pending())return true;
        return super.keyPressed(ceInput);
    }
    public boolean isPauseScreen(){return false;}
    public boolean mouseScrolled(double x,double y,double horizontal,double delta){
        if(backNavigation.pending())return true;
        int size=data.getListOrEmpty("History").size();
        offset=Math.max(0,Math.min(size-9,offset-(int)Math.signum(delta)));return true;
    }
    public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float pt){
        extractBackground(g,mx,my,pt);
        int x=width/2-154,y=height/2-99;
        g.fill(x,y,x+308,y+198,0xff101124);g.fill(x,y,x+308,y+2,0xffa46aff);
        backMotion.update(my<height/2-72);
        float push=backNavigation.closeDepression("back",0f);
        g.text(font,"\u2039  "+title.getString(),x+10,y+10+Math.round(push),EconomyStyle.mix(0xffe7f2ff,0xffffffff,backMotion.hover()));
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
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event,boolean doubleClick){if(event.y()<height/2-72)queueBack(event.button());return true;}
    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event){
        if(backNavigation.pending()){
            if(event.button()==backButton){backButton=-1;backNavigation.releaseClose(event.y()<height/2-72);}
            return true;
        }
        return super.mouseReleased(event);
    }
}
