package dev.uns.client;

/** One full phone refresh five seconds after closing a menu; reopening cancels the deadline. */
final class ForgeCloseSyncTimer {
    private boolean open;
    private long dueAt;

    void update(boolean menuOpen,long now){
        if(menuOpen){open=true;dueAt=0;}
        else if(open){open=false;dueAt=now+5000;}
    }
    boolean pending(){return dueAt!=0;}
    boolean due(long now){return pending() && now>=dueAt;}
    void submitted(long now){if(due(now))dueAt=0;}
    void clear(){open=false;dueAt=0;}
}
