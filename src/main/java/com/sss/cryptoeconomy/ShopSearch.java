package com.sss.cryptoeconomy;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** JEI-style matching over the loaded shop catalogue, not linked to the JEI API. */
final class ShopSearch {
    record Fields(String name,String mod,String id,Supplier<String> tags,Supplier<String> tooltip){}
    private record Term(char prefix,String text,boolean negated){
        boolean test(Fields item){
            String field=switch(prefix){
                case '@'->item.mod();
                case '&'->item.id();
                case '$'->item.tags().get();
                case '#'->item.tooltip().get();
                default->item.name();
            };
            return field.contains(text)!=negated;
        }
    }

    private ShopSearch(){}

    static String normalize(String text){
        return text.toLowerCase(Locale.ROOT);
    }

    static Predicate<Fields> parse(String query){
        var alternatives=new ArrayList<List<Term>>();
        var terms=new ArrayList<Term>();
        var token=new StringBuilder();
        boolean quoted=false;
        for(int i=0;i<query.length();i++){
            char ch=query.charAt(i);
            if(ch=='"'){quoted=!quoted;continue;}
            if(!quoted&&(ch=='|'||Character.isWhitespace(ch))){
                finish(token,terms);
                if(ch=='|'&&!terms.isEmpty()){
                    alternatives.add(List.copyOf(terms));
                    terms.clear();
                }
            }else token.append(ch);
        }
        finish(token,terms);
        if(!terms.isEmpty())alternatives.add(List.copyOf(terms));
        if(alternatives.isEmpty())return item->true;
        return item->alternatives.stream().anyMatch(group->group.stream().allMatch(term->term.test(item)));
    }

    private static void finish(StringBuilder token,List<Term> terms){
        if(token.isEmpty())return;
        String word=token.toString();
        token.setLength(0);
        boolean negated=word.length()>1&&word.charAt(0)=='-';
        if(negated)word=word.substring(1);
        char prefix=word.charAt(0);
        if("@&#$".indexOf(prefix)>=0)word=word.substring(1);
        else prefix=0;
        if(!word.isBlank()&&!word.equals("-"))terms.add(new Term(prefix,normalize(word),negated));
    }
}
