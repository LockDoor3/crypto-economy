package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules.Tier;
import com.sss.cryptoeconomy.client.EconomyStyle;
import java.awt.Color;
import java.util.Objects;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Material chrome is independent of the selected laptop theme and follows actual earned bits. */
public final class AchievementCardPaletteTest {
    private static int checks;
    private static void must(boolean v,String s){checks++;if(!v)throw new AssertionError(s);}
    private static boolean gray(int rgb){return (rgb>>>16&255)==(rgb>>>8&255)&&(rgb>>>8&255)==(rgb&255);}
    private static float hue(int rgb){return Color.RGBtoHSB(rgb>>>16&255,rgb>>>8&255,rgb&255,null)[0];}
    private static float hueDifference(int a,int b){float d=Math.abs(hue(a)-hue(b));return Math.min(d,1-d)*360f;}
    private static double channel(int c){
        double v=(c&255)/255d;return v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);
    }
    private static double luminance(int c){return .2126*channel(c>>>16)+.7152*channel(c>>>8)+.0722*channel(c);}
    private static double contrast(int a,int b){
        double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);
    }
    private static String hex(int i){return String.format("#%06X",i&0xffffff);}
    private static void paint(EconomyStyle.Palette p,Tier t,int count,boolean earned){
        boolean bright=AchievementCardPalette.bright(t,count,earned);
        int tint=AchievementCardPalette.tint(p,t,count,earned);
        boolean expected=t==null?count>0:earned;
        must(bright==expected,"only earned cards illuminate");
        if(bright)must(tint==(t==null?AchievementTierColors.argb(count-1):AchievementTierColors.argb(t)),"exact highest/current earned tier");
        else must(gray(tint),"locked glyph gray");
        int depth=AchievementCardPalette.depth(p,tint,bright);
        for(int frame=0;frame<=20;frame++)for(int click=0;click<=20;click++){
            float hover=frame/20f,flash=click/20f;
            int face=AchievementCardPalette.face(p,tint,bright,hover,flash);
            int edge=AchievementCardPalette.edge(p,tint,bright,hover,flash,.5f);
            must(luminance(face)>luminance(depth),"raised depth is preserved");
            must((face>>>24)==255&&(edge>>>24)==255&&(depth>>>24)==255,"opaque surfaces");
            must(contrast(tint,face)>=4.5,"material/footer contrast: "+t+" "+hex(face)+" "+contrast(tint,face));
            must(contrast(p.positive(),face)>=4.5,"green progress/check contrast");
            if(bright){
                Tier material=t==null?Tier.values()[count-1]:t;
                if(material==Tier.IRON)must(Math.max(face>>>16&255,Math.max(face>>>8&255,face&255))
                    -Math.min(face>>>16&255,Math.min(face>>>8&255,face&255))<=6,"iron remains neutral");
                else must(hueDifference(tint,face)<12&&hueDifference(tint,edge)<12&&hueDifference(tint,depth)<18,"consistent hue");
            }else{
                must(gray(face)&&gray(edge)&&gray(depth),"locked never inherits global theme hue");
            }
        }
        // Overview and individual tiers use the same material formula, even when the chosen
        // global theme is something else. Counts do not color an unearned detail tile.
        if(t!=null){
            Tier[] tiers=Tier.values();
            for(int i=0;i<tiers.length;i++)if(earned&&tiers[i]==t)
                must(tint==AchievementCardPalette.tint(p,null,i+1,false),"matching All and detail");
        }
    }
    private static void wiring()throws Exception{
        String base="com/sss/cryptoeconomy/",owner=base+"AchievementScreen$CardButton";
        var node=new ClassNode();
        try(var in=AchievementCardPaletteTest.class.getResourceAsStream("/"+owner+".class")){
            new ClassReader(Objects.requireNonNull(in)).accept(node,0);
        }
        var actual=new java.util.HashSet<String>();
        boolean positive=false,progress=false,glow=false,particles=false;
        for(var method:node.methods)if(method.name.equals("extractContents"))for(var ins:method.instructions)
            if(ins instanceof MethodInsnNode c){
                if(c.owner.equals(base+"AchievementCardPalette"))actual.add(c.name);
                if(c.owner.equals(base+"client/EconomyStyle$Palette")&&c.name.equals("positive"))positive=true;
                if(c.owner.equals(base+"AchievementScreen")&&c.name.equals("progressBar"))progress=true;
                if(c.owner.equals(base+"AchievementGlyphGlow")&&c.name.equals("draw"))glow=true;
                if(c.owner.equals(base+"AchievementCardFx")&&c.name.equals("draw"))particles=true;
            }
        must(actual.containsAll(java.util.Set.of("bright","tint","edge","face","depth")),"actual render entry uses palette");
        must(positive&&progress&&glow&&particles,"preserve the green bar/check and all effect paths");
    }
    public static void main(String[] args)throws Exception{
        for(var theme:EconomyStyle.Theme.values()){
            EconomyStyle.Palette p=EconomyStyle.paint(theme).palette();
            for(int count=0;count<=5;count++){
                paint(p,null,count,false);
                for(var t:Tier.values()){
                    paint(p,t,count,false);paint(p,t,count,true);
                }
            }
            if(theme==EconomyStyle.Theme.NETHERITE){
                StringBuilder swatches=new StringBuilder("Netherite theme, card faces:");
                for(int count=0;count<=5;count++){
                    int tint=AchievementCardPalette.tint(p,null,count,false);
                    swatches.append(" ").append(count).append("/5=").append(hex(AchievementCardPalette.face(p,tint,count>0,0,0)));
                }
                System.out.println(swatches);
            }
        }
        wiring();
        System.out.println("AchievementCardPaletteTest: "+checks+" checks passed.");
    }
}
