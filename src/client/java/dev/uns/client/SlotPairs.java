package dev.uns.client;

import java.util.Arrays;
import java.util.StringJoiner;

/** Inventory indices 0..35 and the four armor indices. Menu slot IDs vary between screens. */
final class SlotPairs {
    private final int[] partners=new int[40];
    private int selected=-1;

    SlotPairs(String saved) {
        Arrays.fill(partners,-1);
        for(String entry:saved.split(",")) {
            int split=entry.indexOf(':');
            if(split<1) continue;
            try {
                int a=Integer.parseInt(entry.substring(0,split)),b=Integer.parseInt(entry.substring(split+1));
                if(valid(a) && valid(b) && a!=b && partner(a)<0 && partner(b)<0) link(a,b);
            } catch(NumberFormatException ignored) {}
        }
    }
    static boolean valid(int id) {return id>=0 && id<40;}
    int selected() {return selected;}
    int partner(int id) {return valid(id)?partners[id]:-1;}
    private void link(int a,int b) {partners[a]=b;partners[b]=a;}

    /** Returns true only if the set of saved pairs changed. */
    boolean press(int id) {
        if(!valid(id)) return false;
        if(partners[id]>=0) {
            partners[partners[id]]=-1;
            partners[id]=-1;
            selected=-1;
            return true;
        }
        if(id==selected) {selected=-1;return false;}
        if(selected<0) {selected=id;return false;}
        link(selected,id);
        selected=-1;
        return true;
    }
    String save() {
        StringJoiner out=new StringJoiner(",");
        for(int i=0;i<partners.length;i++) if(partners[i]>i) out.add(i+":"+partners[i]);
        return out.toString();
    }
}
