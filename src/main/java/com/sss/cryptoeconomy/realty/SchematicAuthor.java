package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.PortNbt;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Optional, literal author credits only. Never infer ownership from filename, content or other metadata. */
final class SchematicAuthor {
    private static final int MAX_CODEPOINTS=96;
    private SchematicAuthor(){}
    static String sanitize(String value){
        if(value==null||value.length()>MAX_CODEPOINTS*2)return "";
        String clean=value.strip();
        int count=0;
        for(int i=0;i<clean.length();){int cp=clean.codePointAt(i);i+=Character.charCount(cp);
            int type=Character.getType(cp);
            if(++count>MAX_CODEPOINTS||Character.isISOControl(cp)||cp==0xA7||type==Character.FORMAT||type==Character.SURROGATE||type==Character.LINE_SEPARATOR||type==Character.PARAGRAPH_SEPARATOR)return "";
        }
        return clean.codePoints().allMatch(c->Character.isWhitespace(c)||Character.isSpaceChar(c))?"":clean;
    }
    private static String text(CompoundTag root,String key){return PortNbt.contains(root,key,Tag.TAG_STRING)?sanitize(root.getStringOr(key,"")):"";}
    static String metadata(CompoundTag root){return PortNbt.contains(root,"Metadata",Tag.TAG_COMPOUND)?text(root.getCompoundOrEmpty("Metadata"),"Author"):"";}
    static String vanilla(CompoundTag root){return text(root,"author");}
    /** MCEdit has no mandatory author field. Recognize explicit optional credits only. */
    static String classic(CompoundTag root){
        String direct=text(root,"Author"),lower=text(root,"author"),meta=metadata(root);
        String value="";
        for(String candidate:new String[]{direct,lower,meta})if(!candidate.isEmpty()){
            if(!value.isEmpty()&&!value.equals(candidate))return "";
            value=candidate;
        }
        return value;
    }
}
