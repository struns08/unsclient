package dev.uns.client;

import com.google.gson.*;
import java.net.URI;

/** Actual protocol inspected in E:\SB RELAY\index.js (2026-12-30).
 * Only presentation invitations are accepted; no remote command field exists. */
final class LtrRelayProtocol {
    static final String ENDPOINT="wss://relay.struns.top";
    static final int MAX_FRAME=4096;
    enum Kind { AUTHENTICATED,OPT_IN,INVITE,DELIVERED,ERROR,IGNORE }
    record Message(Kind kind,String sender,boolean enabled,String error) {}
    static boolean username(String name) {return name!=null && name.matches("[A-Za-z0-9_]{1,16}");}
    static boolean secure(URI uri) {
        return uri!=null && "wss".equalsIgnoreCase(uri.getScheme()) && uri.getHost()!=null && !uri.getHost().isBlank()
            && uri.getRawUserInfo()==null && uri.getRawFragment()==null && uri.getRawQuery()==null
            && (uri.getPort()==-1 || uri.getPort()>=1 && uri.getPort()<=65535);
    }
    static String auth(URI endpoint,String username,String token) {
        if(!secure(endpoint)) throw new IllegalArgumentException("WSS required before authentication");
        if(!username(username) || token==null || token.isBlank() || token.length()>1024 || token.chars().anyMatch(Character::isISOControl)) throw new IllegalArgumentException("Invalid relay credentials");
        var json=new JsonObject();json.addProperty("type","auth");json.addProperty("username",username);json.addProperty("token",token);return json.toString();
    }
    static String optIn(boolean enabled) {var json=new JsonObject();json.addProperty("type","opt_in");json.addProperty("enabled",enabled);return json.toString();}
    static String request(String target) {
        if(!username(target)) throw new IllegalArgumentException("Invalid player name");
        var json=new JsonObject();json.addProperty("type","birthday_request");json.addProperty("target",target);return json.toString();
    }
    private static String string(JsonObject object,String key) {
        var value=object.get(key);return value instanceof JsonPrimitive p && p.isString()?p.getAsString():"";
    }
    static Message read(String text) {
        var ignored=new Message(Kind.IGNORE,"",false,"");
        if(text==null || text.length()>MAX_FRAME) return ignored;
        try {
            var parsed=JsonParser.parseString(text);if(!parsed.isJsonObject()) return ignored;
            var json=parsed.getAsJsonObject();
            return switch(string(json,"type")) {
                case "authenticated" -> new Message(Kind.AUTHENTICATED,"",false,"");
                case "opt_in" -> json.get("enabled") instanceof JsonPrimitive p && p.isBoolean()?new Message(Kind.OPT_IN,"",p.getAsBoolean(),""):ignored;
                case "birthday_invite" -> username(string(json,"from"))?new Message(Kind.INVITE,string(json,"from"),false,""):ignored;
                case "delivered" -> new Message(Kind.DELIVERED,"",false,"");
                case "error" -> {
                    String error=string(json,"message");
                    yield new Message(Kind.ERROR,"",false,error.equals("Cooldown")?"Relay cooldown: wait 30 seconds.":error.equals("Recipient unavailable or not opted in")?"Recipient is offline, has not enabled this feature, or has not allowed your account on the relay.":"Relay rejected the request.");
                }
                default -> ignored;
            };
        } catch(RuntimeException malformed) {return ignored;}
    }
    static long retryDelay(int failures) {return Math.min(30000,1000L<<Math.clamp(failures-1,0,5));}
    private LtrRelayProtocol() {}
}
