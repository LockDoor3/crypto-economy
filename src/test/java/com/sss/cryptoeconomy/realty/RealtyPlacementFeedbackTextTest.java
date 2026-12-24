package com.sss.cryptoeconomy.realty;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Exercises the native Minecraft line splitter with a deterministic headless font width provider. */
public final class RealtyPlacementFeedbackTextTest {
    public static void main(String[] args) throws Exception {
        var splitter=new StringSplitter((cp,style)->cp==' '?3:6);
        var font=new Font(new Font.Provider(){
            @Override public net.minecraft.client.gui.GlyphSource glyphs(net.minecraft.network.chat.FontDescription description){throw new AssertionError("No GPU font is required");}
            @Override public net.minecraft.client.gui.font.glyphs.EffectGlyph effect(){throw new AssertionError("No GPU font is required");}
        }){
            @Override public int width(FormattedCharSequence text){return (int)Math.ceil(splitter.stringWidth(text));}
        };
        for(String lang:new String[]{"ru_ru","en_us"}){
            var file="/assets/crypto_economy/lang/"+lang+".json";
            try(var in=RealtyPlacementFeedbackTextTest.class.getResourceAsStream(file)){
                check(in!=null,"localized resource "+lang);
                var json=JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();
                String busy=json.get("crypto_economy.realty.build_result_busy").getAsString();
                check(busy.equals(lang.equals("ru_ru")?"Уже идёт другая постройка. Завершите или отмените её.":
                        "Another build is active. Finish or cancel it first."),"explicit localized busy reason");
                for(String code:new String[]{"busy","waiting_recovery","connection","quote_pending"}){
                    String text=json.get("crypto_economy.realty.build_result_"+code).getAsString();
                    for(int panelWidth=136;panelWidth<=194;panelWidth++){
                        int width=panelWidth-2*RealtyPlacementFeedback.PAD_X;
                        var wrapped=splitter.splitLines(text,width,Style.EMPTY);
                        check(!wrapped.isEmpty(),"visible localized reason");
                        for(var line:wrapped)check(splitter.stringWidth(line)<=width,"native wrap within strip");
                        for(int capacity=1;capacity<=3;capacity++){
                            int shown=Math.min(capacity,wrapped.size());
                            var last=FormattedCharSequence.forward(wrapped.get(shown-1).getString(),Style.EMPTY);
                            if(shown<wrapped.size()){
                                last=RealtyTooltip.placementContinuation(font,last,width);
                                StringBuilder rendered=new StringBuilder();
                                last.accept((i,style,cp)->{rendered.appendCodePoint(cp);return true;});
                                check(rendered.toString().endsWith("\u2026")&&rendered.length()>1,"ellipsis retains readable text");
                            }
                            check(font.width(last)<=width,"overflow line stays inside frame");
                        }
                    }
                }
            }
        }
        System.out.println("RU/EN busy, recovery and pending messages wrap and ellipsize within narrow placement panels.");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
