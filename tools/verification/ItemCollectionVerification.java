package dev.uns.client;

import java.util.Map;

public final class ItemCollectionVerification {
    private static int checks;
    private static void check(boolean condition,String message) {checks++;if(!condition)throw new AssertionError(message);}
    public static void main(String[] args) {
        var state=new ItemChangeFeedState();
        state.inventory(Map.of("MITHRIL_ORE",100L),0);
        state.tick(2000,5000,6,true,true);
        check(state.rows().isEmpty(),"Existing holdings must not be pickups");
        state.inventory(Map.of("MITHRIL_ORE",104L),2000);
        state.tick(2749,5000,6,true,true);
        check(state.rows().isEmpty(),"Wait for signed sack and inventory changes to settle");
        state.tick(2750,5000,6,true,true);
        check(state.rows().size()==1 && state.rows().getFirst().amount()==4,"Only the four new items count");
        check(ItemChangeFeedState.opacity(state.rows().getFirst(),2750,5000)==0,"Fade begins transparent");
        check(ItemChangeFeedState.opacity(state.rows().getFirst(),3000,5000)==1,"Fade finishes at 250ms");
        state.inventory(Map.of("MITHRIL_ORE",106L),3000);
        state.tick(3750,5000,6,true,true);
        check(state.rows().size()==1 && state.rows().getFirst().amount()==6,"Combine repeated same-item gains");
        check(state.rows().getFirst().appearedAt()==2750 && state.rows().getFirst().refreshedAt()==3750,"Refresh lifetime without replaying entry fade");
        state.inventory(Map.of("MITHRIL_ORE",105L),4000);
        state.tick(4750,5000,6,true,true);
        check(state.rows().getFirst().amount()==-1,"Losses have a negative signed amount");
        check(state.rows().size()==2,"Loss and gain rows are separate");
        state.inventory(Map.of(),5000);
        state.change("MITHRIL_ORE",105,5100);
        state.tick(6000,5000,6,true,true);
        check(state.rows().size()==2,"Inventory-to-sack transfers cancel out");
        state.change("MITHRIL_ORE",-10,6200);
        state.inventory(Map.of("MITHRIL_ORE",10L),6300);
        state.tick(7100,5000,6,true,true);
        check(state.rows().size()==2,"Sack-to-inventory transfers cancel out in reverse event order");
        state.change("GLACITE_JEWEL",2,7200);
        state.tick(7950,5000,6,true,true);
        check(state.rows().getFirst().amount()==2 && state.rows().getFirst().id().equals("GLACITE_JEWEL"),"Sack-only pickups appear once");
        var row=state.rows().getFirst();
        check(Math.abs(ItemChangeFeedState.opacity(row,12750,5000)-.5f)<.001,"Fade-out runs over final 400ms");
        state.tick(12950,5000,6,true,true);
        check(state.rows().isEmpty(),"Entries expire completely");
        state.baseline(Map.of("OLD",400L));
        state.tick(15000,5000,6,true,true);
        check(state.rows().isEmpty(),"Rejoin baseline does not show cached possessions");
        state.change("HIDDEN_GAIN",1,15000);state.change("LOSS",-2,15000);
        state.tick(15750,5000,6,false,true);
        check(state.rows().size()==1 && state.rows().getFirst().amount()==-2,"Gain visibility setting");
        state.change("HIDDEN_LOSS",-1,16000);state.change("GAIN",2,16000);
        state.tick(16750,5000,6,true,false);
        check(state.rows().size()==2 && state.rows().getFirst().amount()==2,"Loss visibility setting");
        for(int i=0;i<15;i++)state.change("item"+i,1,17000);
        state.tick(17750,5000,6,true,true);
        check(state.rows().size()==6,"Feed stays bounded");
        state.clear();state.change("ignored",1,18000);state.tick(20000,5000,6,true,true);
        check(state.rows().isEmpty(),"Disconnected/uninitialized changes are ignored");
        check(AutoJoinSkyblock.mainLobby("§e§lHYPIXEL"),"Formatted Hypixel main lobby");
        check(AutoJoinSkyblock.mainLobby("Hypixel Network"),"Main lobby variant");
        check(!AutoJoinSkyblock.mainLobby("SKYBLOCK"),"Never join again from SkyBlock");
        check(!AutoJoinSkyblock.mainLobby("BED WARS"),"Do not pull the player out of another game");
        check(!AutoJoinSkyblock.mainLobby(""),"Wait for initial scoreboard sync");
        System.out.println("Item feed and lobby recognition: "+checks+" checks passed.");
    }
}
