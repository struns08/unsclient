package dev.uns.client;

import java.util.Map;

final class ForgeToastQueueTest {
    private static void check(boolean value,String name) {if(!value) throw new AssertionError(name);}
    public static void main(String[] args) {
        var q=new ForgeToastQueue<String>();
        q.show("Mithril",1,"icon",1000,4000);
        check(q.visible(1000).size()==1,"initial toast");
        q.show("Mithril",2,"icon",2000,4000);
        var first=q.visible(2000).getFirst();
        check(q.visible(2000).size()==1 && first.count==2,"same item merges total");
        check(first.started==1000 && first.expires==6000,"extend stay without replaying entry");
        q.show("Diamond",1,"other icon",2500,3000);
        check(q.visible(2500).size()==2 && q.visible(2500).getLast().key.equals("Diamond"),"different item stacks newest last/top");
        check(first.expires==6000,"different item does not extend older toast");
        q.retainCounts(Map.of("Mithril",1,"Diamond",1));
        check(first.count==1 && first.expires==6000,"claim updates count without restarting time");
        check(q.visible(5500).size()==1 && q.visible(5500).getFirst().key.equals("Mithril"),"independent expiry");
        check(q.visible(6000).isEmpty(),"expiry clears queue");
        q.show("Mithril",3,"icon",7000,6000);q.show("Mithril",3,"icon",8000,6000);
        check(q.visible(8000).getFirst().count==3,"repeated reminder does not inflate count");
        q.retainCounts(Map.of());check(q.visible(8000).isEmpty(),"claimed item removes toast");
        System.out.println("Forge toast queue: 10 checks passed.");
    }
}
