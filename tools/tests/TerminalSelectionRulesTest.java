package dev.uns.client;

public final class TerminalSelectionRulesTest {
    private static int checks;
    private static void check(boolean b,String name){checks++;if(!b)throw new AssertionError(name);}
    public static void main(String[] args) {
        check(TerminalSelectionRules.startsWith("Written Book","W",true,true,false),"written book's native glint is not a selected marker");
        check(TerminalSelectionRules.startsWith("§f Written Book","w",true,true,false),"formatted/case-insensitive book name");
        check(!TerminalSelectionRules.startsWith("Written Book","W",true,true,true),"actual selected book no longer highlighted");
        check(!TerminalSelectionRules.startsWith("Written Book","B",true,true,false),"wrong initial");
        check(!TerminalSelectionRules.startsWith("Wool","W",true,false,false),"selected normal item glint remains excluded");
        check(TerminalSelectionRules.startsWith("Wool","W",false,false,false),"unselected normal item still highlighted");
        check(TerminalSelectionRules.startsWith("Enchanted Book","E",true,true,false),"other intrinsically glowing books");
        check(!TerminalSelectionRules.startsWith("Written Book","",true,true,false),"no prefix is not a solution");
        System.out.println("Terminal selection: "+checks+" checks passed.");
    }
}
