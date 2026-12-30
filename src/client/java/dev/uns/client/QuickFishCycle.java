package dev.uns.client;

/** One bite -> one reel -> one cast. Missing acknowledgements never cause retries. */
final class QuickFishCycle {
    enum Action { NONE, REEL, CAST, PAUSE }
    private enum Phase { WAITING, BITE, WAIT_CLEAR, WAIT_NEW, PAUSED }
    private Phase phase=Phase.WAITING;
    private Object tracked,biteHook;
    private long castAt,wetSince=-1,notBefore,phaseAt,clearAt=-1,delay;
    private boolean catchReady,counted;
    boolean busy() {return phase==Phase.BITE || phase==Phase.WAIT_CLEAR || phase==Phase.WAIT_NEW;}
    void reset() {phase=Phase.WAITING;tracked=biteHook=null;castAt=notBefore=phaseAt=0;wetSince=clearAt=-1;catchReady=counted=false;}
    void cancel(Object hook) {phase=Phase.PAUSED;tracked=hook;if(hook!=null) biteHook=hook;catchReady=false;}
    private void adopt(Object hook,boolean wet,long now,long cooldown) {
        tracked=hook;castAt=now;wetSince=hook!=null && wet?now:-1;notBefore=now+cooldown;phase=Phase.WAITING;
    }
    boolean bite(Object hook,long now) {
        if(phase!=Phase.WAITING || hook==null || hook!=tracked || hook==biteHook || now<notBefore
            || now-castAt<750 || wetSince<0 || now-wetSince<750) return false;
        biteHook=hook;phase=Phase.BITE;counted=false;return true;
    }
    Action step(Object hook,boolean wet,long now,long configuredDelay) {
        if(phase==Phase.PAUSED) {
            if(hook!=null && hook!=tracked && hook!=biteHook) adopt(hook,wet,now,1000);
            return Action.NONE;
        }
        if(phase==Phase.WAITING) {
            if(hook!=tracked) adopt(hook,wet,now,0);
            else if(hook!=null) {if(!wet) wetSince=-1;else if(wetSince<0) wetSince=now;}
            return Action.NONE;
        }
        if(phase==Phase.BITE) {
            if(hook!=biteHook) {adopt(hook,wet,now,1000);return Action.NONE;}
            delay=Math.clamp(configuredDelay,100,300);phase=Phase.WAIT_CLEAR;phaseAt=now;clearAt=-1;
            return Action.REEL;
        }
        if(phase==Phase.WAIT_CLEAR) {
            if(hook==biteHook) {clearAt=-1;return now-phaseAt>=3000?pause():Action.NONE;}
            if(!counted) {catchReady=true;counted=true;}
            if(hook!=null) {adopt(hook,wet,now,1000);return Action.NONE;} // Manual cast already did the job.
            if(clearAt<0) clearAt=now;
            if(now-phaseAt<delay || now-clearAt<50) return Action.NONE;
            phase=Phase.WAIT_NEW;phaseAt=now;return Action.CAST;
        }
        if(phase==Phase.WAIT_NEW) {
            if(hook!=null && hook!=biteHook) {adopt(hook,wet,now,1000);return Action.NONE;}
            return now-phaseAt>=3000?pause():Action.NONE;
        }
        return Action.NONE;
    }
    private Action pause() {phase=Phase.PAUSED;return Action.PAUSE;}
    boolean consumeCatch() {boolean result=catchReady;catchReady=false;return result;}
}
