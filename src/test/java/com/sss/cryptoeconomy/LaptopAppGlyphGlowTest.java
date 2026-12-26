package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules.Category;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.Objects;
import javax.imageio.ImageIO;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Uses the actual compiled launcher button's rendering path and the game resources. */
public final class LaptopAppGlyphGlowTest {
    private static int checks;
    private static void must(boolean yes,String label){checks++;if(!yes)throw new AssertionError(label);}
    private static InputStream resource(String path){
        return Objects.requireNonNull(LaptopAppGlyphGlowTest.class.getResourceAsStream("/assets/crypto_economy/textures/gui/"+path),path);
    }
    private static BufferedImage image(String path)throws Exception{try(var input=resource(path)){return ImageIO.read(input);}}
    private static int[] bounds(BufferedImage img){
        int[] b={256,256,-1,-1};
        for(int y=0;y<256;y++)for(int x=0;x<256;x++)if(img.getRGB(x,y)>>>24>=128){
            b[0]=Math.min(b[0],x);b[1]=Math.min(b[1],y);b[2]=Math.max(b[2],x);b[3]=Math.max(b[3],y);
        }
        return b;
    }
    private static boolean sourceGlyph(int argb){
        int r=(argb>>>16)&255,g=(argb>>>8)&255,b=argb&255;
        return (argb>>>24)>=128&&Math.max(r,Math.max(g,b))>128&&Math.min(r,Math.min(g,b))>64;
    }
    private static void art()throws Exception{
        String[] names={"exchange","gambling","mining_payouts","shop","realty"};
        Category[] categories={Category.EXCHANGE,Category.GAMBLING,Category.MINING,Category.SHOP,Category.REALTY};
        var frame=bounds(image("laptop_apps/"+names[0]+".png"));
        for(int i=0;i<5;i++){
            String n=names[i];
            must(LaptopAppGlyphGlow.glyph(i)==categories[i],"pack mapping "+n);
            must(AchievementGlyphGlow.mask(categories[i]).getPath().endsWith("/"+n+".png"),"matching mask "+n);
            var app=image("laptop_apps/"+n+".png");var glow=image("achievement_glyph_glows/"+n+".png");
            must(app.getWidth()==256&&app.getHeight()==256&&glow.getWidth()==256&&glow.getHeight()==256,"equal source resolution");
            var b=bounds(app);
            must(b[2]-b[0]==frame[2]-frame[0]&&b[3]-b[1]==frame[3]-frame[1],"common extent");
            for(int size=8;size<=57;size++){
                float expected=(frame[1]-b[1])*size/256f;
                must(LaptopAppGlyphGlow.sampledYOffset(i,size,true)==expected,"match actual CoinAtlas alignment");
                must(LaptopAppGlyphGlow.sampledYOffset(i,size,false)==0f,"fallback keeps original coordinates");
            }
            int bright=0,highlighted=0,soft=0;
            int[][] integral=new int[257][257];
            for(int y=0;y<256;y++)for(int x=0;x<256;x++){
                int edge=Math.min(Math.min(x,255-x),Math.min(y,255-y));
                int bit=edge>=32&&sourceGlyph(app.getRGB(x,y))?1:0;
                integral[y+1][x+1]=bit+integral[y][x+1]+integral[y+1][x]-integral[y][x];
            }
            for(int y=0;y<256;y++)for(int x=0;x<256;x++){
                int alpha=glow.getRGB(x,y)>>>24;
                int edge=Math.min(Math.min(x,255-x),Math.min(y,255-y));
                if(edge<=31)must(alpha==0,"never illuminate the border "+n);
                if(alpha>0){
                    int left=Math.max(0,x-26),right=Math.min(256,x+27);
                    int top=Math.max(0,y-26),bottom=Math.min(256,y+27);
                    must(integral[bottom][right]-integral[top][right]-integral[bottom][left]+integral[top][left]>0,"glow belongs to actual app glyph "+n);
                }
                if(edge>=32&&sourceGlyph(app.getRGB(x,y))){bright++;if(alpha>=80)highlighted++;}
                else if(alpha>0&&alpha<96)soft++;
            }
            must(bright>1500&&highlighted>=bright*.90&&soft>1000,"glow has luminous symbol and feathered halo "+n+": "+highlighted+"/"+bright+"; "+soft);
        }
    }
    private static void motion(){
        var m=new LaptopAppGlyphGlow();long start=12345;
        int previous=0;
        for(int t=0;t<=250;t++){
            float fade=m.appearance(start+t);
            int alpha=Math.round(255*fade);
            must(alpha>=previous&&alpha-previous<=3,"smooth introduction "+t);previous=alpha;
        }
        must(previous==255,"intro settled");
        m.press(start);
        float last=0;
        for(int age=0;age<=LaptopAppGlyphGlow.CLICK_ATTACK_MS+LaptopAppGlyphGlow.CLICK_RELEASE_MS;age++){
            float f=m.flash(start+age);
            must(f>=0&&f<=1&&Math.abs(f-last)<=.027f,"short smooth press "+age);
            must(age<=LaptopAppGlyphGlow.CLICK_ATTACK_MS?f>=last:f<=last,"single press envelope "+age);
            last=f;
        }
        must(m.flash(start+58)==1&&m.flash(start+85)>.9f,"click visible before 85 ms navigation");
        must(last==0&&m.flash(start+600)==0,"click settles");
        m.reset();must(m.flash(start+59)==0&&m.appearance(start+59)==0,"hidden screen clears glow");
        for(int app=0;app<5;app++){
            float old=LaptopAppGlyphGlow.hover(0,start,app);
            for(int t=1;t<=LaptopAppGlyphGlow.AMBIENT_MS;t++){
                float idle=LaptopAppGlyphGlow.hover(0,start+t,app);
                must(idle>=.0139f&&idle<=.0861f&&Math.abs(idle-old)<.0002f,"quiet smooth ambient");
                must(LaptopAppGlyphGlow.hover(1f,start+t,app)==1f,"full hover always same glow");
                old=idle;
            }
            for(int frame=0;frame<=250;frame++){
                float motion=(float)-Math.expm1(-frame/46.0);
                float rise=LaptopAppGlyphGlow.hover(motion,start,app);
                float fall=LaptopAppGlyphGlow.hover(1-motion,start,app);
                must(rise>=motion&&fall>=1-motion-1e-6&&rise<=1&&fall<=1,"standard hover fade");
            }
        }
        must((LaptopAppGlyphGlow.glowTint(0xff469cdb)>>>24)==255,"glow retains full tint alpha before envelope");
    }
    private static ClassNode read(String owner)throws Exception{
        try(var in=LaptopAppGlyphGlowTest.class.getResourceAsStream("/"+owner+".class")){
            var node=new ClassNode();new ClassReader(Objects.requireNonNull(in)).accept(node,0);return node;
        }
    }
    private static void wiring()throws Exception{
        String base="com/sss/cryptoeconomy/",screen=base+"LaptopScreen",fx=base+"LaptopAppGlyphGlow";
        ClassNode button=null;
        for(var inner:read(screen).innerClasses)if(inner.name.startsWith(screen+"$")){
            var node=read(inner.name);
            if(node.methods.stream().anyMatch(m->m.name.equals("extractContents")&&java.util.stream.StreamSupport.stream(m.instructions.spliterator(),false)
                    .anyMatch(ins->ins instanceof MethodInsnNode c&&c.owner.equals(fx)&&c.name.equals("draw")))){button=node;break;}
        }
        must(button!=null,"real button renders the glow");
        int originals=0,layers=0,press=0,labels=0;boolean pendingIcon=false;
        for(var method:button.methods)for(var ins:method.instructions)if(ins instanceof MethodInsnNode c){
            if(method.name.equals("extractContents")){
                if(c.owner.equals(screen)&&c.name.equals("drawIcon")){originals++;pendingIcon=true;}
                if(c.owner.equals(fx)&&c.name.equals("draw")){must(pendingIcon,"halo submits after base artwork");pendingIcon=false;layers++;}
                if(c.owner.equals(screen)&&c.name.equals("label")){must(!pendingIcon,"caption is unchanged after each icon+glow");labels++;}
            }
            if(method.name.equals("onPress")&&c.owner.equals(fx)&&c.name.equals("press"))press++;
        }
        must(originals==2&&layers==2&&labels==3&&press==1,"compact and vertical paths each paint exactly one corresponding mask");
    }
    public static void main(String[] args)throws Exception{
        art();motion();wiring();System.out.println("LaptopAppGlyphGlowTest: "+checks+" checks passed.");
    }
}
