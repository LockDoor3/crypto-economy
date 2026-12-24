package com.sss.cryptoeconomy;

import com.mojang.blaze3d.font.GlyphInfo;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.util.RandomSource;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/** Offline: real 26.3 Font/StringSplitter/StyledText with two deliberately distinct font metrics. */
public final class EcoGuideLabelTest {
    private static final FontDescription COMPACT=new FontDescription.Resource(Identifier.fromNamespaceAndPath("minecraft","uniform"));
    private record Metric(float getAdvance) implements GlyphInfo {}
    private static GlyphSource family(float advance) {
        return new GlyphSource(){
            @Override public BakedGlyph getGlyph(int codePoint){
                return new BakedGlyph(){
                    @Override public GlyphInfo info(){return new Metric(codePoint==0x2026?advance+1:advance);}
                    @Override public TextRenderable.Styled createGlyph(float x,float y,int color,int shadow,Style style,float bold,float offset){throw new AssertionError("offline test");}
                };
            }
            @Override public BakedGlyph getRandomGlyph(RandomSource random,int width){throw new AssertionError("offline test");}
        };
    }
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    private static String text(FormattedCharSequence visible) {
        var b=new StringBuilder();visible.accept((i,s,cp)->{b.appendCodePoint(cp);return true;});
        return b.toString();
    }
    public static void main(String[] args) throws Exception {
        var uniform=family(4.0f);
        var regular=family(7.0f);
        var font=new Font(new Font.Provider(){
            @Override public GlyphSource glyphs(FontDescription description){return COMPACT.equals(description)?uniform:regular;}
            @Override public EffectGlyph effect(){throw new AssertionError("offline test");}
        });
        var title=Component.empty().withStyle(Style.EMPTY.withFont(COMPACT)).append(Component.literal(
                "\u0421\u043f\u043e\u0442: \u043f\u043e\u043a\u0443\u043f\u043a\u0430 \u0438 \u043f\u0440\u043e\u0434\u0430\u0436\u0430 \u043c\u043e\u043d\u0435\u0442"));
        var widths=new int[]{-1,0,1,4,5,8,9,13,16,19,64,100,124,320,1280};
        for(int max:widths){
            var fit=EcoGuideScreen.GuideLabel.fit(font,title,max);
            String got=text(fit.visible());
            check(fit.width()==font.width(fit.visible())&&fit.width()<=Math.max(0,max),"bounds "+max);
            check(fit.clipped()==(font.width(title)>max),"hover status "+max);
            if(!fit.clipped())check(got.equals(title.getString()),"full title "+max);
            else if(max<5)check(got.isEmpty(),"ellipsis cannot fit "+max);
            else {
                check(got.endsWith("\u2026"),"ellipsis "+max);
                check(got.length()-1==(max-5)/4,"too few/many styled glyphs "+max);
                fit.visible().accept((i,s,cp)->{check(COMPACT.equals(s.getFont()),"lost style "+max);return true;});
            }
        }
        var mixed=Component.empty().withStyle(Style.EMPTY.withFont(COMPACT)).append(Component.literal("AA"))
                .append(Component.literal("BB").withStyle(Style.EMPTY.withBold(true)));
        var fit=EcoGuideScreen.GuideLabel.fit(font,mixed,18);
        check(text(fit.visible()).equals("AABB")&&!fit.clipped(),"exact-fit styled segments");
        var shorter=EcoGuideScreen.GuideLabel.fit(font,mixed,17);
        check(text(shorter.visible()).equals("AA\u2026")&&shorter.width()==13,"clipping uses each run's width");
        var clicked=mixed.getVisualOrderText();
        check(!EcoGuideScreen.styleAtWidth(font,clicked,7).isBold(),"last compact regular pixel");
        check(EcoGuideScreen.styleAtWidth(font,clicked,8).isBold(),"first bold pixel");
        check(EcoGuideScreen.styleAtWidth(font,clicked,18)==null,"outside glyph bounds");
        String source=Files.readString(Path.of("src/main/java/com/sss/cryptoeconomy/EcoGuideScreen.java"));
        for(String usage:new String[]{"13+label.width()","0,l.y(),l.endX()","mx<dx+l.endX()","dx+l.endX()-1",
                "localX<l.endX()","if(i==pointed&&clipped)","if(docWidth()!=articleLayoutWidth)rebuildArticle()"})
            check(source.contains(usage),"layout consumer diverged: "+usage);
        System.out.println("PASS: 15 widths, Cyrillic/compact, mixed bold, clipping/hover/target geometry");
    }
}

