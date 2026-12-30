package dev.uns.client;

import java.util.*;
import java.util.regex.Pattern;

final class DropRecordRules {
    record Drop(String name,long count,String magicFind) {}
    private static final Pattern DROP=Pattern.compile("^(?:(?:RARE|VERY RARE|CRAZY RARE|INSANE) (?:DROP|REWARD)|PET DROP|RARE CROP)!\\s*(.+)$");
    private static final Pattern MF=Pattern.compile("(?i)([+]?[\\d,.]+)\\s*[%✯✦★]?\\s+Magic Find");
    private static final Pattern BONUS=Pattern.compile("(?i)\\s*\\([^)]*(?:magic find|pet luck)[^)]*\\)\\s*$");
    static String magicFind(String text) {
        var match=MF.matcher(text.replaceAll("§.",""));return match.find()?match.group(1)+"% Magic Find":"";
    }
    static Optional<Drop> parse(String raw,String username) {
        String text=SlayerMessages.clean(raw);var match=DROP.matcher(text);if(!match.matches()) return Optional.empty();
        String detail=match.group(1),mf=magicFind(detail);
        if(text.contains(" REWARD!")) {String prefix=username+" found ";if(!detail.startsWith(prefix)) return Optional.empty();detail=detail.substring(prefix.length());}
        detail=BONUS.matcher(detail).replaceFirst("").strip();
        if(detail.startsWith("(") && detail.endsWith(")")) detail=detail.substring(1,detail.length()-1).strip();
        var prefix=Pattern.compile("^(\\d[\\d,]*)\\s*[x×]\\s+(.+)$",Pattern.CASE_INSENSITIVE).matcher(detail);
        var suffix=Pattern.compile("^(.+?)\\s+[x×]\\s*(\\d[\\d,]*)$",Pattern.CASE_INSENSITIVE).matcher(detail);
        long count=1;
        try {if(prefix.matches()) {count=Long.parseLong(prefix.group(1).replace(",",""));detail=prefix.group(2);}else if(suffix.matches()) {count=Long.parseLong(suffix.group(2).replace(",",""));detail=suffix.group(1);}}
        catch(NumberFormatException ex) {return Optional.empty();}
        return count>0 && !detail.isBlank()?Optional.of(new Drop(detail,count,mf)):Optional.empty();
    }
    private DropRecordRules() {}
}
