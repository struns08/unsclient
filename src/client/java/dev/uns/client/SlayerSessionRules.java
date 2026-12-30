package dev.uns.client;

final class SlayerSessionRules {
    static Double bankCost(String message) {
        var match=java.util.regex.Pattern.compile("^Took ([\\d,.]+)([kKmM]?) coins from your bank for auto-slayer\\.\\.\\.$").matcher(message);
        if(!match.matches()) return null;
        try {double n=Double.parseDouble(match.group(1).replace(",",""))*(match.group(2).equalsIgnoreCase("k")?1000:match.group(2).equalsIgnoreCase("m")?1000000:1);return n>0 && n<=350000 && Double.isFinite(n)?n:null;}
        catch(NumberFormatException ex) {return null;}
    }
    static final class Session {
        long kills,timed,totalMillis,paidAt;double costs,drops;long spawnedAt;boolean active,finished;
        boolean paid(double amount,long now) {
            if(amount<=0 || amount>350000 || !Double.isFinite(amount) || paidAt>0 && now-paidAt<1500) return false;
            costs+=amount;paidAt=now;return true;
        }
        void start() {active=true;finished=false;spawnedAt=0;}
        void spawn(long now) {if(!finished) {active=true;if(spawnedAt==0) spawnedAt=now;}}
        boolean complete(long now) {
            if(!active || finished) return false;
            kills++;if(spawnedAt>0 && now>=spawnedAt) {timed++;totalMillis+=now-spawnedAt;}
            finished=true;active=false;spawnedAt=0;return true;
        }
        void fail() {active=false;finished=true;spawnedAt=0;}
        double averageSeconds() {return timed==0?0:totalMillis/(1000d*timed);}
    }
    private SlayerSessionRules() {}
}
