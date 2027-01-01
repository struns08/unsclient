package dev.uns.client;

import java.text.Normalizer;
import java.util.Locale;

final class TerminalSelectionRules {
    static boolean startsWith(String name,String prefix,boolean foil,boolean intrinsicBookGlint,boolean clicked) {
        if(clicked || foil&&!intrinsicBookGlint || prefix.isBlank())return false;
        String text=Normalizer.normalize(name.replaceAll("§.",""),Normalizer.Form.NFKC).strip().toUpperCase(Locale.ROOT);
        return text.startsWith(prefix.toUpperCase(Locale.ROOT));
    }
    private TerminalSelectionRules() {}
}
