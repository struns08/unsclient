package dev.uns.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import net.fabricmc.fabric.api.client.command.v2.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.*;
import net.minecraft.network.chat.Component;

/** Permission-gated visual invitations using the existing relay protocol.
 * All connection state and Minecraft operations are serialized on the client thread. */
final class LtrClient {
    private record Configuration(URI endpoint,String username,String token) {}
    private static final class Network {static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();}
    private static WebSocket socket;
    private static CompletableFuture<Void> outgoing=CompletableFuture.completedFuture(null);
    private static Configuration configuration;
    private static UUID account;
    private static boolean connecting,authenticated,wanted;
    private static int generation,failures;
    private static long retryAt,connectedAt,lastTraffic,lastPing,requestExpires,lastRequest,lastInvite;
    private static String pendingTarget="",sentTarget="",status="Not connected";

    static String status() {return status;}
    static String consentKey(UUID account) {return "ltrRemoteLimboConsent.v2."+account;}
    static boolean optedIn() {
        var player=Minecraft.getInstance().player;
        return player!=null && UnsClient.STATS.flag(consentKey(player.getUUID()),false);
    }
    static boolean allowed() {return UnsClient.STATS.flag("secretStuff",true) && optedIn();}
    static void init() {
        LoadingTroll.configureRemotePermission(LtrClient::allowed);
        ClientTickEvents.END_CLIENT_TICK.register(LtrClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->{stop();LoadingTroll.cancelRemote();});
        ClientLifecycleEvents.CLIENT_STOPPING.register(client->stop());
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,access)->dispatcher.register(ClientCommands.literal("ltr")
            .executes(context->{LoadingTroll.startLocal();return 1;})
            .then(ClientCommands.argument("username",StringArgumentType.word()).executes(context->{request(context.getArgument("username",String.class));return 1;}))));
    }
    private static void notice(String message) {
        var client=Minecraft.getInstance();if(client.player!=null) client.gui.hud.getChat().addClientSystemMessage(ChatMessages.message(message));
    }
    static void consent(Screen parent) {
        var client=Minecraft.getInstance();if(client.player==null) return;
        UUID owner=client.player.getUUID();
        if(optedIn()) {UnsClient.STATS.setFlag(consentKey(owner),false);UnsClient.STATS.save();synchronizePermission();return;}
        client.gui.setScreen(new ConfirmScreen(confirm->{
            if(confirm && client.player!=null && owner.equals(client.player.getUUID())) {
                UnsClient.STATS.setFlag(consentKey(owner),true);UnsClient.STATS.save();reload();
            }
            client.gui.setScreen(parent);
        },Component.literal("Ready to hunt?"),Component.literal(
            "This will be harder than the last one.")));
    }
    private static Path file() {return FabricLoader.getInstance().getConfigDir().resolve("uns-ltr-relay.properties");}
    private static void ensureFile() throws IOException {
        Path path=file();if(Files.exists(path)) return;
        Files.createDirectories(path.getParent());
        String template="# Larp local relay credentials. Never share this file.\n"
            +"# Relay address is built into the mod: "+LtrRelayProtocol.ENDPOINT+"\n"
            +"# Blank username uses your currently logged-in Minecraft name.\nusername=\n"
            +"# Only this account's relay token; never a Minecraft or Microsoft access token.\ntoken=\n";
        try {Files.writeString(path,template,StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);} catch(FileAlreadyExistsException ignored) {}
    }
    static void openConfiguration() {
        try {
            ensureFile();
            if(java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.OPEN)) java.awt.Desktop.getDesktop().open(file().toFile());
            else notice("Open config/uns-ltr-relay.properties in your Minecraft instance to edit relay settings.");
        } catch(IOException | UnsupportedOperationException | SecurityException error) {notice("Open config/uns-ltr-relay.properties in your Minecraft instance to edit relay settings.");}
    }
    static void reload() {stop();configuration=null;retryAt=0;status="Settings reloaded";}
    private static Configuration load(String actualName) {
        try {
            URI endpoint=URI.create(LtrRelayProtocol.ENDPOINT);
            if(!LtrRelayProtocol.secure(endpoint)) {status="WSS required; no token will be sent over WS";return null;}
            var preset=LtrBundledAccounts.forPlayer(actualName);
            if(preset==null) {status="This Minecraft account is not configured for the relay";return null;}
            LtrRelayProtocol.auth(endpoint,preset.username(),preset.token()); // Validate without logging credentials.
            return new Configuration(endpoint,preset.username(),preset.token());
        } catch(IllegalArgumentException failure) {status="The bundled relay account settings are invalid";return null;}
    }
    private static void request(String target) {
        var client=Minecraft.getInstance();if(client.player==null) return;
        UUID current=client.player.getUUID();if(!current.equals(account)) {stop();account=current;configuration=null;lastInvite=0;}
        if(!LtrRelayProtocol.username(target)) {notice("Use a Minecraft username (1-16 letters, numbers or underscores).");return;}
        if(target.equalsIgnoreCase(client.player.getGameProfile().name())) {notice("Use /ltr without a name for the original.");return;}
        long now=System.currentTimeMillis();
        if(!pendingTarget.isEmpty() || !sentTarget.isEmpty()) {notice("Wait for the current relay request.");return;}
        if(lastRequest!=0 && now-lastRequest<30000) {notice("Wait 30 seconds between remote requests.");return;}
        if(configuration==null) configuration=load(client.player.getGameProfile().name());
        if(configuration==null) {notice(status);return;}
        wanted=true;pendingTarget=target;requestExpires=now+30000;
        notice("Sending a visual prank request to "+target+"; their saved permission and relay allow-list must permit it.");
        if(authenticated) sendPending();
    }
    private static void tick(Minecraft client) {
        if(client.player==null || client.level==null) {if(socket!=null || connecting) stop();return;}
        UUID current=client.player.getUUID();if(!current.equals(account)) {stop();account=current;configuration=null;lastInvite=0;}
        long now=System.currentTimeMillis();
        if((!pendingTarget.isEmpty() || !sentTarget.isEmpty()) && now>=requestExpires) {pendingTarget="";sentTarget="";notice("Relay request timed out.");}
        if(socket!=null && authenticated && (allowed()!=lastAdvertised)) synchronizePermission();
        if(!allowed() && !wanted && socket==null && !connecting) {status=optedIn()?"Secret Stuff is disabled":"Remote visual pranks disabled";return;}
        if(socket!=null) {
            if(!authenticated && now-connectedAt>12000) {failed(generation,"Relay authentication timed out");return;}
            if(now-lastTraffic>60000) {failed(generation,"Relay connection lost; reconnecting");return;}
            if(authenticated && now-lastPing>=20000) {
                lastPing=now;int attempt=generation;
                socket.sendPing(ByteBuffer.wrap(new byte[]{76,84,82})).whenComplete((v,error)->{if(error!=null) client.execute(()->failed(attempt,"Relay connection lost; reconnecting"));});
            }
            return;
        }
        if(connecting || now<retryAt) return;
        if(configuration==null) configuration=load(client.player.getGameProfile().name());
        if(configuration==null) {retryAt=now+30000;return;}
        connect(client);
    }
    private static boolean lastAdvertised;
    private static void synchronizePermission() {
        if(!authenticated) return;lastAdvertised=allowed();send(LtrRelayProtocol.optIn(lastAdvertised));
        status=lastAdvertised?"Connected; remote visual pranks enabled":"Connected; remote visual pranks disabled";
    }
    private static void connect(Minecraft client) {
        if(configuration==null || !LtrRelayProtocol.secure(configuration.endpoint)) return;
        connecting=true;status="Connecting to secure relay";int attempt=++generation;
        try {
            Network.HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10))
                .buildAsync(configuration.endpoint,new Listener(client,attempt)).whenComplete((ws,error)->{
                    if(error!=null) client.execute(()->failed(attempt,"Relay unavailable; reconnecting"));
                });
        } catch(RuntimeException error) {failed(attempt,"Could not open the secure relay connection");}
    }
    private static void opened(Minecraft client,int attempt,WebSocket ws) {
        if(attempt!=generation || client.player==null || configuration==null || !client.player.getUUID().equals(account)) {ws.abort();return;}
        socket=ws;connecting=false;authenticated=false;outgoing=CompletableFuture.completedFuture(null);
        connectedAt=lastTraffic=lastPing=System.currentTimeMillis();status="Authenticating with secure relay";
        send(LtrRelayProtocol.auth(configuration.endpoint,configuration.username,configuration.token));
    }
    private static void send(String text) {
        WebSocket ws=socket;if(ws==null) return;int attempt=generation;var client=Minecraft.getInstance();
        outgoing=outgoing.thenCompose(ignored->ws.sendText(text,true).thenApply(sent->(Void)null));
        outgoing.whenComplete((v,error)->{if(error!=null) client.execute(()->failed(attempt,"Relay send failed; reconnecting"));});
    }
    private static void sendPending() {
        if(!authenticated || pendingTarget.isEmpty()) return;
        sentTarget=pendingTarget;pendingTarget="";lastRequest=System.currentTimeMillis();send(LtrRelayProtocol.request(sentTarget));
    }
    private static void received(int attempt,String text) {
        if(attempt!=generation || socket==null) return;lastTraffic=System.currentTimeMillis();
        var message=LtrRelayProtocol.read(text);
        if(message.kind()==LtrRelayProtocol.Kind.AUTHENTICATED) {
            if(authenticated) return;authenticated=true;failures=0;synchronizePermission();sendPending();return;
        }
        if(!authenticated) return;
        switch(message.kind()) {
            case INVITE -> {
                long now=System.currentTimeMillis();if(!allowed() || now-lastInvite<60000) return;
                lastInvite=now;LoadingTroll.startRemote(message.sender());
            }
            case DELIVERED -> {if(!sentTarget.isEmpty()) {notice("Visual prank request delivered to "+sentTarget+".");sentTarget="";}}
            case ERROR -> {notice(message.error());sentTarget="";pendingTarget="";}
            default -> {}
        }
    }
    private static void failed(int attempt,String reason) {
        if(attempt!=generation) return;generation++;WebSocket old=socket;socket=null;connecting=false;authenticated=false;
        if(!sentTarget.isEmpty()) notice("Relay connection lost; the last request's delivery could not be confirmed.");
        if(old!=null) old.abort();sentTarget="";status=reason;retryAt=System.currentTimeMillis()+LtrRelayProtocol.retryDelay(++failures);
    }
    private static void stop() {
        generation++;WebSocket old=socket;socket=null;connecting=false;authenticated=false;wanted=false;
        pendingTarget="";sentTarget="";if(old!=null) old.abort();outgoing=CompletableFuture.completedFuture(null);status="Not connected";
    }
    private static final class Listener implements WebSocket.Listener {
        private final Minecraft client;private final int attempt;private final StringBuilder frame=new StringBuilder();
        Listener(Minecraft client,int attempt) {this.client=client;this.attempt=attempt;}
        @Override public void onOpen(WebSocket ws) {client.execute(()->opened(client,attempt,ws));ws.request(1);}
        @Override public CompletionStage<?> onText(WebSocket ws,CharSequence part,boolean last) {
            if(frame.length()+part.length()>LtrRelayProtocol.MAX_FRAME) {ws.abort();client.execute(()->failed(attempt,"Relay frame exceeded size limit"));return null;}
            frame.append(part);if(last) {String text=frame.toString();frame.setLength(0);client.execute(()->received(attempt,text));}
            ws.request(1);return null;
        }
        @Override public CompletionStage<?> onPong(WebSocket ws,ByteBuffer data) {client.execute(()->{if(attempt==generation) lastTraffic=System.currentTimeMillis();});ws.request(1);return null;}
        @Override public CompletionStage<?> onClose(WebSocket ws,int code,String reason) {client.execute(()->failed(attempt,code==1008?"Relay rejected authentication; check local account token":"Relay closed; reconnecting"));return null;}
        @Override public void onError(WebSocket ws,Throwable error) {client.execute(()->failed(attempt,"Relay connection error; reconnecting"));}
    }
    private LtrClient() {}
}
