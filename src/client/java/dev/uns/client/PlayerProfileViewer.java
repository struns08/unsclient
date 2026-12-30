package dev.uns.client;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.vy.betterpv.client.ProfileViewerOpener;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

/** Bridge to the permission-confirmed original BetterPV profile viewer port. */
final class PlayerProfileViewer {
    static final int MODULE=101;
    static boolean enabled() {return UnsClient.STATS.flag("playerProfileViewer",true);}
    static void init() {
        // Fabric may select a newer separately installed BetterPV over our nested
        // port. Its public opener still works even without the Larp toggle hook.
        try {ProfileViewerOpener.class.getField("canOpen").set(null,(java.util.function.BooleanSupplier)PlayerProfileViewer::enabled);}
        catch(ReflectiveOperationException exception) {org.slf4j.LoggerFactory.getLogger("Uns").info("Using separately installed profile viewer without the embedded toggle hook");}
    }
    static void openSelf() {if(enabled()) ProfileViewerOpener.openSelfOr(null);}
    static void openSaved() {if(enabled()) ProfileViewerOpener.handleTypedArg(UnsClient.STATS.textOption("profileViewerPlayer",""));}
    static LiteralArgumentBuilder<FabricClientCommandSource> command() {
        return ClientCommands.literal("pv").executes(context->{openSelf();return 1;})
            .then(ClientCommands.argument("player",StringArgumentType.word()).executes(context->{if(enabled()) ProfileViewerOpener.handleTypedArg(context.getArgument("player",String.class));return 1;})
                .then(ClientCommands.argument("page",StringArgumentType.word()).suggests((context,builder)->net.minecraft.commands.SharedSuggestionProvider.suggest(dev.vy.betterpv.client.gui.nav.PvTab.commandAliases(),builder))
                    .executes(context->{if(enabled()) ProfileViewerOpener.handleTypedArg(context.getArgument("player",String.class)+" "+context.getArgument("page",String.class));return 1;})));
    }
    private PlayerProfileViewer() {}
}
