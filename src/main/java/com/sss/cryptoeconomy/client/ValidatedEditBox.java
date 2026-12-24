package com.sss.cryptoeconomy.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringUtil;
import java.util.Objects;
import java.util.function.Predicate;

/** Restores pre-26.x filtering without replacing native editing, keyboard or IME handling. */
public class ValidatedEditBox extends EditBox {
    private Predicate<String> filter=s->true;
    private int maximumLength=32,mark;
    public ValidatedEditBox(Font font,int x,int y,int w,int h,Component label){super(font,x,y,w,h,label);}
    public void setFilter(Predicate<String> value){filter=Objects.requireNonNull(value);}
    @Override public void setMaxLength(int length){maximumLength=length;super.setMaxLength(length);}
    @Override public void setHighlightPos(int position){super.setHighlightPos(position);mark=Math.max(0,Math.min(position,getValue().length()));}
    @Override public void setValue(String value){if(filter==null||filter.test(value))super.setValue(value);}
    @Override public void insertText(String input){
        String value=getValue();int a=Math.min(getCursorPosition(),mark),b=Math.max(getCursorPosition(),mark);
        a=Math.max(0,Math.min(a,value.length()));b=Math.max(a,Math.min(b,value.length()));
        int room=maximumLength-value.length()+(b-a);if(room<=0)return;
        String text=StringUtil.filterText(input);
        if(text.length()>room){if(Character.isHighSurrogate(text.charAt(room-1)))room--;text=text.substring(0,room);}
        if(filter.test(value.substring(0,a)+text+value.substring(b)))super.insertText(input);
    }
    @Override public void deleteCharsToPos(int position){
        String value=getValue();int cursor=Math.max(0,Math.min(getCursorPosition(),value.length()));
        int selection=Math.max(0,Math.min(mark,value.length()));int target=selection!=cursor?selection:Math.max(0,Math.min(position,value.length()));
        if(filter.test(value.substring(0,Math.min(cursor,target))+value.substring(Math.max(cursor,target))))super.deleteCharsToPos(position);
    }
}
