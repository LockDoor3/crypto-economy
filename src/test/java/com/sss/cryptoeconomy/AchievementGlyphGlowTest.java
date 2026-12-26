package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules.Category;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import javax.imageio.ImageIO;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.server.packs.resources.ResourceMetadata;

/** Native resources: all halos derive from the interior glyph, and never reach the outer plate. */
public final class AchievementGlyphGlowTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    private static InputStream resource(String path){
        return Objects.requireNonNull(AchievementGlyphGlowTest.class.getResourceAsStream("/assets/crypto_economy/"+path),path);
    }
    private static BufferedImage image(String path)throws Exception{
        try(var in=resource(path)){return ImageIO.read(in);}
    }
    private static boolean sourceGlyph(int argb){
        int l=Math.min((argb>>>16)&255,Math.min((argb>>>8)&255,argb&255));
        return (argb>>>24)>0&&l>95;
    }
    public static void main(String[] args)throws Exception{
        var names=List.of("wallet","realty","shop","mining_payouts","exchange","gambling");
        for(var category:Category.values()){
            String name=names.get(category.ordinal());
            var id=AchievementGlyphGlow.mask(category);
            check(id.getPath().equals("textures/gui/achievement_glyph_glows/"+name+".png"),"category-to-glyph");
            var source=image("textures/gui/achievement_icons/"+name+".png");
            var halo=image(id.getPath());
            check(source.getWidth()==256&&source.getHeight()==256&&halo.getWidth()==256&&halo.getHeight()==256
                    &&halo.getColorModel().hasAlpha(),name+" same source UV");
            var levels=new HashSet<Integer>();
            int bright=0,highlighted=0,soft=0;
            // Summed-area table: no mask texel may be nonzero without a nearby bright source pixel.
            int[][] integral=new int[257][257];
            for(int y=0;y<256;y++)for(int x=0;x<256;x++){
                int edge=Math.min(Math.min(x,255-x),Math.min(y,255-y));
                int bit=edge>=32&&sourceGlyph(source.getRGB(x,y))?1:0;
                integral[y+1][x+1]=bit+integral[y][x+1]+integral[y+1][x]-integral[y][x];
            }
            for(int y=0;y<256;y++)for(int x=0;x<256;x++){
                int src=source.getRGB(x,y),pixel=halo.getRGB(x,y),alpha=pixel>>>24;
                int edge=Math.min(Math.min(x,255-x),Math.min(y,255-y));
                check((pixel&0xffffff)==0xffffff,name+" white mask, palette tint only");
                if(edge<=31)check(alpha==0,name+" border must be completely untouched");
                if(alpha>0){
                    int left=Math.max(0,x-26),right=Math.min(256,x+27);
                    int top=Math.max(0,y-26),bottom=Math.min(256,y+27);
                    check(integral[bottom][right]-integral[top][right]-integral[bottom][left]+integral[top][left]>0,
                            name+" alpha must follow the actual glyph");
                }
                if(edge>=32&&sourceGlyph(src)){bright++;if(alpha>=80)highlighted++;}
                else if(alpha>0&&alpha<96)soft++;
                levels.add(alpha);
            }
            check(highlighted>=bright*.90&&soft>1000&&levels.size()>=120,
                    name+" luminous glyph and feathered halo, not a plate or outline");
            try(var in=resource(id.getPath()+".mcmeta")){
                var meta=ResourceMetadata.fromJsonStream(in).getSection(TextureMetadataSection.SERIALIZER).orElseThrow();
                check(meta.isBlur()&&meta.isClamp(),name+" native linear/clamp sampler");
            }
        }
        check(AchievementGlyphGlow.opacity(0xffffffff,0,0,0,false)==0,"invisible means no glow");
        check(AchievementGlyphGlow.opacity(0x00ffffff,1,1,1,false)==0,"tint alpha is respected");
        int base=AchievementGlyphGlow.opacity(0xffffffff,0,0,1,false);
        int hovered=AchievementGlyphGlow.opacity(0xffffffff,1,0,1,false);
        int flashed=AchievementGlyphGlow.opacity(0xffffffff,1,1,1,false);
        check(base>0&&hovered>base&&flashed>hovered,"smooth hover/click raise strength");
        check(AchievementGlyphGlow.opacity(0xffffffff,1,1,1,true)<flashed,"reduced glow respects settings");
        int previous=0;
        for(int i=0;i<=100;i++){
            int alpha=AchievementGlyphGlow.opacity(0xffffffff,1,1,i/100f,false);
            check(alpha>=previous&&alpha-previous<=3,"frame alpha envelope must be smooth");
            previous=alpha;
        }
        check(base<=25&&hovered>=206&&hovered<=211&&flashed<=246,
                "almost dark at rest, approved hovered appearance, soft click peak");
        int prev=base;
        for(int i=0;i<=100;i++){
            int alpha=AchievementGlyphGlow.opacity(0xffffffff,i/100f,0,1,false);
            check(alpha>=prev&&alpha-prev<=2,"hover appearance is gradual");
            check(alpha==AchievementGlyphGlow.opacity(0xffffffff,1-(100-i)/100f,0,1,false),
                    "hover and unhover use the same fade");
            prev=alpha;
        }
        // Exercise the real eased button motion time constant in both directions.
        // The opacity curve reaches the approved glow at rest-on within ~0.2s.
        int last=base;
        for(int ms=0;ms<=240;ms+=5){
            float hover=(float)-Math.expm1(-ms/46.0);
            int alpha=AchievementGlyphGlow.opacity(0xffffffff,hover,0,1,false);
            check(alpha>=last&&alpha-last<=21,"appearance lacks any alpha jump");
            last=alpha;
        }
        check(last>=hovered-2,"hover fade settles by 240ms");
        last=hovered;
        for(int ms=0;ms<=240;ms+=5){
            float hover=(float)Math.exp(-ms/46.0);
            int alpha=AchievementGlyphGlow.opacity(0xffffffff,hover,0,1,false);
            check(alpha<=last&&last-alpha<=21,"disappearance lacks any alpha jump");
            last=alpha;
        }
        check(last<=base+2,"unhover settles by 240ms");
        for(float hover:new float[]{0f,1f}){
            int idle=AchievementGlyphGlow.opacity(0xffffffff,hover,0,1,false);
            int old=idle;
            for(int age=0;age<=AchievementCardMotion.CLICK_MS;age++){
                int alpha=AchievementGlyphGlow.opacity(0xffffffff,hover,AchievementCardMotion.click(age),1,false);
                check(Math.abs(alpha-old)<=3,"click envelope is continuous");
                check(alpha>=idle&&(age<=160?alpha>=old:alpha<=old),"click pulse rises then falls");
                old=alpha;
            }
            check(old==idle,"click pulse returns to the current hover glow");
        }
        System.out.println("AchievementGlyphGlowTest: six glyph masks, native metadata, untouched borders, 101 visibility points, 101 hover points, 98 timed fade points and 1002 click pulse points passed.");
    }
}
