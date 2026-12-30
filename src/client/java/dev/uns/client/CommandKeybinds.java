package dev.uns.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Configurable key-to-command entries. No command aliases are registered or intercepted. */
final class CommandKeybinds {
    private static final Map<Integer,KeyMapping> bindings=new HashMap<>();
    private static final Map<Integer,Boolean> previous=new HashMap<>();
    static boolean enabled() {return UnsClient.STATS.flag("commandShortcuts",false);}
    static int count() {return UnsClient.STATS.option("shortcutCount",0,65);}
    static String command(int i) {return UnsClient.STATS.textOption("shortcut."+i+".message","");}
    private static String key(int i) {return "commandBind."+i+".key";}
    static KeyMapping binding(int i) {
        return bindings.computeIfAbsent(i,index->{
            InputConstants.Key input;
            try {input=InputConstants.getKey(UnsClient.STATS.textOption(key(index),InputConstants.UNKNOWN.getName()));}
            catch(IllegalArgumentException e) {input=InputConstants.UNKNOWN;}
            // KeyMapping registers in the native input map; settings are kept in UNS,
            // so unused entries do not clutter Minecraft's Controls screen.
            var mapping=new KeyMapping("key.uns.command_entry_"+index,input.getValue(),KeyMapping.Category.MISC);
            mapping.setKey(input);KeyMapping.resetMapping();return mapping;
        });
    }
    static void saveKey(KeyMapping mapping,InputConstants.Key key) {
        for(var entry:bindings.entrySet()) if(entry.getValue()==mapping) {
            UnsClient.STATS.setTextOption(key(entry.getKey()),key.getName());UnsClient.STATS.save();return;
        }
    }
    static void add() {
        int i=count();if(i>=64) return;
        UnsClient.STATS.setTextOption("shortcut."+i+".message","");
        UnsClient.STATS.setTextOption(key(i),InputConstants.UNKNOWN.getName());
        UnsClient.STATS.setOption("shortcutCount",i+1);
    }
    static void remove(int index) {
        int size=count();if(index<0 || index>=size) return;
        for(var mapping:bindings.values()) mapping.setKey(InputConstants.UNKNOWN);
        bindings.clear();previous.clear();
        for(int i=index;i<size-1;i++) {
            UnsClient.STATS.setTextOption("shortcut."+i+".message",command(i+1));
            UnsClient.STATS.setTextOption(key(i),UnsClient.STATS.textOption(key(i+1),InputConstants.UNKNOWN.getName()));
        }
        UnsClient.STATS.setTextOption("shortcut."+(size-1)+".message","");
        UnsClient.STATS.setTextOption(key(size-1),InputConstants.UNKNOWN.getName());
        UnsClient.STATS.setOption("shortcutCount",size-1);KeyMapping.resetMapping();
    }
    static void init() {net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(CommandKeybinds::tick);}
    static boolean pressed(boolean wasDown,boolean clicked,boolean down) {return !wasDown && (clicked || down);}
    private static void tick(Minecraft mc) {
        for(int i=0;i<count();i++) {
            var mapping=binding(i);boolean clicked=false;while(mapping.consumeClick()) clicked=true;
            boolean down=mapping.isDown(),wasDown=previous.getOrDefault(i,false);previous.put(i,down);
            if(pressed(wasDown,clicked,down) && enabled() && !mapping.isUnbound() && mc.player!=null && mc.gui.screen()==null && SkyblockContext.onSkyblock(mc)) send(command(i));
        }
    }
    private static void send(String configured) {
        var mc=Minecraft.getInstance();if(mc.getConnection()==null) return;
        String text=configured.strip();
        if(!text.startsWith("/")) text="/"+text;
        String output=ShortcutRules.expand(text,"");
        if(output==null) {mc.player.sendSystemMessage(ChatMessages.message("Enter a valid command for this keybind."));return;}
        String command=output.substring(1),root=command.split(" ",2)[0];
        var dispatcher=ClientCommands.getActiveDispatcher();
        if(dispatcher!=null && dispatcher.getRoot().getChild(root)!=null) {
            try {dispatcher.execute(command,(FabricClientCommandSource)(Object)mc.getConnection().getSuggestionsProvider());}
            catch(com.mojang.brigadier.exceptions.CommandSyntaxException e) {mc.player.sendSystemMessage(ChatMessages.message(e.getRawMessage().getString()));}
        } else mc.getConnection().sendCommand(command);
    }
    private CommandKeybinds() {}
}
