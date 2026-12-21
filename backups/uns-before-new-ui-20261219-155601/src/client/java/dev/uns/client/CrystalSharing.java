package dev.uns.client;

import com.google.gson.*;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.azureaaron.hmapi.events.HypixelPacketEvents;
import net.azureaaron.hmapi.network.HypixelNetworking;
import net.azureaaron.hmapi.network.packet.v1.s2c.LocationUpdateS2CPacket;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.timeline.Timelines;
import net.fabricmc.loader.api.FabricLoader;
import java.net.URI;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.security.Signature;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/** Opt-in interoperability with Skyblocker's crystal waypoint service. */
final class CrystalSharing {
    private static String lobby="",connectedLobby="",status="Disabled";
    private static boolean registered,activeRegistration,connecting;
    private static volatile int generation;
    private static long retryAt;
    private static WebSocket socket;
    private static CompletableFuture<?> outgoing=CompletableFuture.completedFuture(null);
    private static final Set<HollowsMap.Place> sent=EnumSet.noneOf(HollowsMap.Place.class);
    private static final Gson JSON=new Gson();
    private static final class Network {
        static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }
    static String status() { return status; }
    static boolean inHollowsLobby() { return !lobby.isEmpty(); }
    private static void register() {
        if(!registered) HypixelPacketEvents.LOCATION_UPDATE.register(packet->{
            if(packet instanceof LocationUpdateS2CPacket location)
                Minecraft.getInstance().execute(()->{
                    if(!UnsClient.STATS.crystalSharing()) return;
                    String next=location.serverType().orElse("").equals("SKYBLOCK")
                        && location.mode().orElse("").equals("crystal_hollows")?location.serverName():"";
                    if(!next.equals(lobby)) {stop();lobby=next;}
                });
        });
        registered=true;
        if(!activeRegistration) {
            HypixelNetworking.registerToEvents(new Object2IntOpenHashMap<>(Map.of(LocationUpdateS2CPacket.ID,1)));
            activeRegistration=true;
        }
    }
    static void tick(Minecraft client) {
        if(!UnsClient.STATS.crystalSharing()) {
            if(socket!=null || connecting || !connectedLobby.isEmpty()) stop();
            activeRegistration=false;lobby="";status="Disabled";return;
        }
        if(!UnsClient.STATS.extra(5)) {
            if(socket!=null || connecting || !connectedLobby.isEmpty()) stop();
            activeRegistration=false;lobby="";
            status="Enable the map to share";return;
        }
        register();
        if(client.level==null || client.player==null || !MiningFeatures.inHollows(client)) {
            if(socket!=null || connecting || !connectedLobby.isEmpty()) stop();
            if(client.level==null) {lobby="";activeRegistration=false;}
            status="Waiting for Crystal Hollows";return;
        }
        if(lobby.isEmpty()) {status="Waiting for Hypixel lobby information";return;}
        if(socket!=null || connecting || System.currentTimeMillis()<retryAt) return;
        connect(client,lobby);
    }
    private static void connect(Minecraft client,String server) {
        connecting=true;connectedLobby=server;status="Connecting";int attempt=++generation;
        long closeTime=System.currentTimeMillis()/1000+26*1200L;
        try {
            var timeline=client.level.registryAccess().get(Timelines.OVERWORLD_DAY);
            if(timeline.isPresent()) {
                int days=timeline.get().value().getPeriodCount(client.level.clockManager());
                if(days>=0 && days<26) closeTime=System.currentTimeMillis()/1000+(26-days)*1200L;
            }
        } catch(RuntimeException ignored) {}
        final long expiry=closeTime;
        UUID uuid=client.getUser().getProfileId();
        client.getProfileKeyPairManager().prepareKeyPair().thenCompose(keys->{
            if(keys.isEmpty() || keys.get().publicKey().data().hasExpired())
                return CompletableFuture.<String>failedFuture(new IllegalStateException("No profile key"));
            try {
                var pair=keys.get();var data=pair.publicKey().data();
                byte[] challenge=new byte[16];new java.security.SecureRandom().nextBytes(challenge);
                Signature signer=Signature.getInstance("SHA256withRSA");
                signer.initSign(pair.privateKey());signer.update(challenge);
                Base64.Encoder base=Base64.getEncoder();
                JsonObject key=new JsonObject();
                key.addProperty("uuid",uuid.toString());
                key.addProperty("publicKey",base.encodeToString(data.key().getEncoded()));
                key.addProperty("publicKeySignature",base.encodeToString(data.keySignature()));
                key.addProperty("expiresAt",data.expiresAt().toEpochMilli());
                JsonObject signed=new JsonObject();
                signed.addProperty("original",base.encodeToString(challenge));
                signed.addProperty("signed",base.encodeToString(signer.sign()));
                JsonObject request=new JsonObject();request.add("keyPair",key);request.add("signedData",signed);
                request.addProperty("mod","uns");request.addProperty("minecraftVersion",SharedConstants.getCurrentVersion().name());
                request.addProperty("modVersion",FabricLoader.getInstance().getModContainer("uns")
                    .map(m->m.getMetadata().getVersion().getFriendlyString()).orElse("unknown"));
                var http=HttpRequest.newBuilder(URI.create("https://hysky.de/api/aaron/authenticate"))
                    .timeout(Duration.ofSeconds(15)).header("Content-Type","application/json")
                    .header("User-Agent","Uns-Minecraft-Mod")
                    .POST(HttpRequest.BodyPublishers.ofString(JSON.toJson(request))).build();
                return Network.HTTP.sendAsync(http,HttpResponse.BodyHandlers.ofString()).thenApply(response->{
                    if(response.statusCode()!=200) throw new CompletionException(new IllegalStateException("Authentication rejected"));
                    return JsonParser.parseString(response.body()).getAsJsonObject().get("token").getAsString();
                });
            } catch(Exception ex) {return CompletableFuture.<String>failedFuture(ex);}
        }).thenCompose(token->{
            if(attempt!=generation) return CompletableFuture.<WebSocket>failedFuture(new CancellationException());
            return Network.HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(12))
                .header("Authorization","Bearer "+token).header("User-Agent","Uns-Minecraft-Mod")
                .buildAsync(URI.create("wss://ws.hysky.de"),new Listener(attempt));
        }).whenComplete((ws,error)->client.execute(()->{
            if(attempt!=generation || !UnsClient.STATS.crystalSharing()) {
                if(ws!=null) ws.abort();return;
            }
            connecting=false;
            if(error!=null) {status="Service unavailable or authentication rejected";retryAt=System.currentTimeMillis()+60000;return;}
            socket=ws;status="Connected";sent.clear();
            JsonObject msg=new JsonObject();msg.addProperty("timestamp",expiry);
            send("subscribe",msg);
            MiningFeatures.crystalSpots().forEach(CrystalSharing::publish);
        }));
    }
    static void publish(HollowsMap.Place place,BlockPos pos) {
        if(socket==null || !UnsClient.STATS.crystalSharing() || sent.contains(place) || !HollowsMap.valid(pos)) return;
        JsonObject message=new JsonObject();message.addProperty("name",place.name());
        JsonArray coords=new JsonArray();coords.add(pos.getX());coords.add(pos.getY());coords.add(pos.getZ());
        message.add("coordinates",coords);sent.add(place);send("publish",message);
    }
    private static void send(String type,JsonObject message) {
        WebSocket ws=socket;
        if(ws==null) return;
        JsonObject payload=new JsonObject();payload.addProperty("type",type);
        payload.addProperty("service","CRYSTAL_WAYPOINTS");payload.addProperty("serverId",connectedLobby);
        if(message!=null) payload.add("message",message);
        String text=JSON.toJson(payload);
        outgoing=outgoing.handle((v,e)->null).thenCompose(v->ws.sendText(text,true));
    }
    private static void stop() {
        generation++;connecting=false;
        if(socket!=null) {
            WebSocket old=socket;send("unsubscribe",null);
            outgoing.handle((v,e)->null).thenCompose(v->old.sendClose(WebSocket.NORMAL_CLOSURE,"Leaving lobby"));
        }
        socket=null;connectedLobby="";sent.clear();retryAt=0;outgoing=CompletableFuture.completedFuture(null);
    }
    private static void receive(int attempt,String text) {
        if(attempt!=generation || !UnsClient.STATS.crystalSharing()) return;
        try {
            JsonObject payload=JsonParser.parseString(text).getAsJsonObject();
            if(!payload.has("type") || !payload.has("message") || !payload.has("service")
                || !payload.get("service").getAsString().equals("CRYSTAL_WAYPOINTS")) return;
            if(payload.has("serverId") && !payload.get("serverId").getAsString().equals(connectedLobby)) return;
            String type=payload.get("type").getAsString();
            if(!type.equals("response") && !type.equals("initialMessage")) return;
            JsonElement data=payload.get("message");
            if(data.isJsonArray()) for(JsonElement entry:data.getAsJsonArray()) accept(entry);
            else accept(data);
        } catch(RuntimeException ignored) {}
    }
    private static void accept(JsonElement entry) {
        if(!entry.isJsonObject()) return;
        JsonObject obj=entry.getAsJsonObject();
        if(!obj.has("name") || !obj.has("coordinates")) return;
        HollowsMap.Place place=HollowsMap.Place.named(obj.get("name").getAsString());
        JsonArray c=obj.getAsJsonArray("coordinates");
        if(place==null || c.size()!=3) return;
        BlockPos pos=new BlockPos(c.get(0).getAsInt(),c.get(1).getAsInt(),c.get(2).getAsInt());
        if(HollowsMap.valid(pos)) MiningFeatures.sharedSpot(place,pos);
    }
    private static final class Listener implements WebSocket.Listener {
        private final int attempt;
        private final StringBuilder buffer=new StringBuilder();
        Listener(int attempt) {this.attempt=attempt;}
        @Override public void onOpen(WebSocket ws) {ws.request(1);}
        @Override public CompletionStage<?> onText(WebSocket ws,CharSequence part,boolean last) {
            if(buffer.length()+part.length()>65536) {buffer.setLength(0);ws.abort();return null;}
            buffer.append(part);
            if(last) {String text=buffer.toString();buffer.setLength(0);Minecraft.getInstance().execute(()->receive(attempt,text));}
            ws.request(1);return null;
        }
        @Override public CompletionStage<?> onClose(WebSocket ws,int code,String reason) {failed();return null;}
        @Override public void onError(WebSocket ws,Throwable error) {failed();}
        private void failed() {
            Minecraft.getInstance().execute(()->{
                if(attempt==generation) {
                    socket=null;connecting=false;connectedLobby="";sent.clear();
                    status="Connection closed";retryAt=System.currentTimeMillis()+60000;
                }
            });
        }
    }
}
