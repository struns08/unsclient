package dev.uns.client;

/** One delayed refresh after a Forge visit; reopening cancels the previous deadline. */
final class ForgeCloseSyncTimer {
    private boolean open;
    private long dueAt;

    void update(boolean forgeOpen,long now){
        if(forgeOpen){open=true;dueAt=0;}
        else if(open){open=false;dueAt=now+5000;}
    }
    boolean pending(){return dueAt!=0;}
    boolean due(long now){return pending() && now>=dueAt;}
    void submitted(){dueAt=0;}
    void clear(){open=false;dueAt=0;}
}
