package dev.uns.client;

/** Identity of one mining stroke, independent of mutable stack lore and block faces. */
final class MiningSwingTarget {
    private Object world,player,item;
    private long position;
    private int slot;
    private boolean active;

    boolean begin(Object world,Object player,long position,int slot,Object item) {
        if(active && this.world==world && this.player==player && this.position==position && this.slot==slot && this.item==item)return false;
        this.world=world;this.player=player;this.position=position;this.slot=slot;this.item=item;active=true;
        return true;
    }
    boolean belongsTo(Object world,Object player){return active && this.world==world && this.player==player;}
    void clear(){active=false;world=player=item=null;}
}
