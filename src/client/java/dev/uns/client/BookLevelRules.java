package dev.uns.client;

import java.text.Normalizer;
import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;

final class BookLevelRules {
    record Enchant(String name,int level) {}
    static final Enchant NONE=new Enchant("",0);
    private static final Pattern ENCHANT=Pattern.compile("^([A-Za-z][A-Za-z '\\-]*?) ([IVXLCDM]+|[0-9]{1,3})$");
    private static final Pattern ROMAN=Pattern.compile("M{0,3}(CM|CD|D?C{0,3})(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})");
    static int valid(int level) {return level>0&&level<=255?level:0;}
    static int fromText(List<String> lines,Predicate<String> knownEnchant) {
        return enchantFromText(lines,knownEnchant).level();
    }
    static Enchant enchantFromText(List<String> lines,Predicate<String> knownEnchant) {
        Enchant best=NONE;
        for(String raw:lines) {
            String line=Normalizer.normalize(raw.replaceAll("§.",""),Normalizer.Form.NFKC).strip();
            for(String part:line.split(",\\s*")) {
                var m=ENCHANT.matcher(part.strip());
                if(m.matches()&&knownEnchant.test(m.group(1))) best=choose(best,new Enchant(m.group(1),number(m.group(2))));
            }
        }
        return best;
    }
    static Enchant choose(Enchant a,Enchant b) {
        if(b.level<=0)return a;
        return b.level>a.level || b.level==a.level&&b.name.compareToIgnoreCase(a.name)<0?b:a;
    }
    static String shortCode(String name) {
        String plain=Normalizer.normalize(name.replaceAll("§.",""),Normalizer.Form.NFKC)
            .replace('_',' ').replaceAll("[^A-Za-z ]","").strip().toUpperCase(Locale.ROOT).replaceAll("\\s+"," ");
        if(plain.equals("ULTIMATE WISE"))return "UW";
        if(plain.startsWith("ULTIMATE "))plain=plain.substring(9);
        if(plain.isBlank())return "";
        String[] words=plain.split(" ");
        if(words.length==1)return plain.substring(0,Math.min(2,plain.length()));
        StringBuilder code=new StringBuilder();for(String word:words)if(!word.isEmpty()&&code.length()<3)code.append(word.charAt(0));
        return code.toString();
    }
    static int number(String text) {
        if(text.matches("[0-9]{1,3}")) return valid(Integer.parseInt(text));
        if(text.isEmpty()||!ROMAN.matcher(text).matches()) return 0;
        int total=0,last=0;
        for(int i=text.length()-1;i>=0;i--) {
            int n=switch(text.charAt(i)) {case 'I'->1;case 'V'->5;case 'X'->10;case 'L'->50;case 'C'->100;case 'D'->500;case 'M'->1000;default->0;};
            total+=n<last?-n:n;last=Math.max(last,n);
        }
        return valid(total);
    }
    private BookLevelRules() {}
}
