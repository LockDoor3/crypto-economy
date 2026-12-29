package com.sss.mining;

import net.minecraft.client.Minecraft;
import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.MenuCloseKeys;
import com.sss.cryptoeconomy.client.MenuNavigationPress;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import static com.sss.mining.Mining.tr;

public final class Profile extends Screen {
    private final Screen parent;
    private final CompoundTag data;
    private int offset;
    private final EconomyStyle.Motion backMotion=new EconomyStyle.Motion();
    private final MenuNavigationPress backNavigation=new MenuNavigationPress(()->minecraft!=null&&minecraft.screen==this,()->org.lwjgl.glfw.GLFW.glfwGetMouseButton(net.minecraft.client.Minecraft.getInstance().getWindow().getWindow(),org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT)==org.lwjgl.glfw.GLFW.GLFW_PRESS);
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
        if(portfolio(mc.screen))mc.setScreen(new Profile(mc.screen,t));
    }
    @Override protected void init(){backNavigation.cancel();backButton=-1;}
    @Override public void tick(){if(minecraft==null||!minecraft.isWindowActive()){backNavigation.cancel();backButton=-1;}}
    @Override public void removed(){backNavigation.cancel();backButton=-1;super.removed();}
    public void onClose(){backNavigation.cancel();backButton=-1;if(minecraft!=null&&minecraft.screen==this)minecraft.setScreen(parent);}
    @Override public boolean keyPressed(int key,int scan,int mods){
        boolean close=key==org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE||MenuCloseKeys.inventory(minecraft,key,scan);
        if(close){if(MenuCloseKeys.accept(key))backNow();return true;}
        if(backNavigation.pending())return true;
        return super.keyPressed(key,scan,mods);
    }
    public boolean isPauseScreen(){return false;}
    public boolean mouseScrolled(double x,double y,double horizontal,double delta){
        if(backNavigation.pending())return true;
        int size=data.getList("History",10).size();
        offset=Math.max(0,Math.min(size-9,offset-(int)Math.signum(delta)));return true;
    }
    public void render(GuiGraphics g,int mx,int my,float pt){
        renderBackground(g,mx,my,pt);
        int x=width/2-154,y=height/2-99;
        g.fill(x,y,x+308,y+198,0xff101124);g.fill(x,y,x+308,y+2,0xffa46aff);
        backMotion.update(my<height/2-72);
        float push=backNavigation.closeDepression("back",0f);
        g.drawString(font,"РІР‚в„–  "+title.getString(),x+10,y+10+Math.round(push),EconomyStyle.mix(0xffe7f2ff,0xffffffff,backMotion.hover()));
        g.drawString(font,tr("stats"),x+10,y+32,0xff9fb6ce);
        g.drawString(font,tr("history"),x+142,y+32,0xff9fb6ce);
        var list=data.getList("History",10);
        for(int i=0;i<9;i++){
            int top=y+48+14*i;
            g.fill(x+6,top-2,x+302,top+11,i%2==0?0xff14172b:0xff0d1122);
            String key=Rules.COINS[i];
            g.drawString(font,key,x+10,top,0xffe7f2ff);
            g.drawString(font,Rig.decimal(data.getString(key)).stripTrailingZeros().toPlainString(),x+44,top,0xff45d9a3);
            if(i+offset<list.size()){
                var row=list.getCompound(i+offset);int c=row.getInt("Coin");
                String time=new java.text.SimpleDateFormat("dd.MM HH:mm").format(new java.util.Date(row.getLong("Time")));
                g.drawString(font,time+"  "+Rules.COINS[c]+"  "+Rig.decimal(row.getString("Amount")).stripTrailingZeros().toPlainString(),x+142,top,0xffe7f2ff);
            }
        }
        if(data.getBoolean("Queued"))g.drawString(font,tr("pending"),x+10,y+181,0xffffad64);
    }
    public boolean mouseClicked(double x,double y,int b){if(y<height/2-72)queueBack(b);return true;}
    @Override public boolean mouseReleased(double x,double y,int b){
        if(backNavigation.pending()){
            if(b==backButton){backButton=-1;backNavigation.releaseClose(y<height/2-72);}
            return true;
        }
        return super.mouseReleased(x,y,b);
    }
}
