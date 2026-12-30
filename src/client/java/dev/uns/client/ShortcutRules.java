package dev.uns.client;

final class ShortcutRules {
    static boolean validName(String name) {return name.matches("[A-Za-z0-9_]+") && !java.util.Set.of("uns","larp","i","unsupdater").contains(name.toLowerCase(java.util.Locale.ROOT));}
    static String expand(String target,String args) {
        String message=target.strip();if(message.isEmpty()) return null;
        String output=message+(args.isBlank()?"":" "+args.strip());
        return output.length()<=256 && output.indexOf('\n')<0 && output.indexOf('\r')<0 && !output.equals("/")?output:null;
    }
    private ShortcutRules() {}
}
