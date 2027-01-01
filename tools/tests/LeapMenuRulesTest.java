package dev.uns.client.dungeon;

import java.util.*;

public final class LeapMenuRulesTest {
    private static int checks;
    private static void check(boolean b,String name) {checks++;if(!b)throw new AssertionError(name);}
    public static void main(String[] args) {
        for(int width:new int[]{320,427,640,960,1280}) for(int height:new int[]{240,360,480,720}) {
            int left=(width-176)/2,top=(height-166)/2;
            var b=LeapMenuRules.map(width,height,left,top,176);
            if(b==null) {check(width-left-184<48,"only hide when insufficient room");continue;}
            check(b.x()>=left+180 && b.x()+b.size()<=width,"map right-side fit");
            check(b.y()+b.size()<=height,"map vertical fit");
            check(Math.abs(b.localX(b.x()+b.size()/2)-64)<.001,"scaled X hitbox");
            check(Math.abs(b.localY(b.y()+b.size()/2)-64)<.001,"scaled Y hitbox");
            check(!b.contains(b.x()+b.size(),b.y()),"exclude outside edge");
        }
        var targets=List.of(new LeapMenuRules.Target("alive",64,64,true),new LeapMenuRules.Target("dead",80,80,false));
        check("alive".equals(LeapMenuRules.target(targets,64,64,6)),"exact head click");
        check(LeapMenuRules.target(targets,80,80,6)==null,"dead/offline/unidentified/self excluded");
        check(LeapMenuRules.target(targets,1,1,6)==null,"empty map click");
        check(LeapMenuRules.target(List.of(new LeapMenuRules.Target("a",60,64,true),new LeapMenuRules.Target("b",68,64,true)),64,64,6)==null,"ambiguous overlap");
        check("c".equals(LeapMenuRules.target(List.of(new LeapMenuRules.Target("a",60,64,true),new LeapMenuRules.Target("b",68,64,true),new LeapMenuRules.Target("c",64,64,true)),64,64,6)),"closest after tie");
        var health=LeapMenuRules.health(List.of("§a[M] Alex_1 §a12,345❤","[T] DeadGuy DEAD","NotPlayer 123", "[A] Other 789"));
        check(health.size()==2 && "12,345".equals(health.get("Alex_1")) && "789".equals(health.get("Other")),"server teammate health only");
        for(int width:new int[]{320,427,444,640,960,1280})for(int height:new int[]{240,300,400,480,720})for(int count=1;count<=4;count++) {
            var ui=LeapMenuRules.large(width,height,count);var map=ui.map();
            check(map.size()>128,"replacement map is larger than sidebar");
            check(map.x()>=0&&map.x()+map.size()<=width&&map.y()+map.size()+20<=height,"large map fits screen");
            check(Math.abs(map.x()+map.size()/2-width/2f)<.01,"large map centered");
            check(ui.health().y()+ui.health().height()<map.y(),"single health row above map");
            for(int i=0;i<count;i++) {
                var card=ui.card(i,count);
                check(card.contains(card.x()+card.width()/2,card.y()+card.height()/2),"whole card clickable");
                check(card.x()>=ui.health().x()&&card.x()+card.width()<=ui.health().x()+ui.health().width(),"card stays within health panel");
                check(!card.contains(map.x(),map.y()+map.size()/2),"card does not overlap map");
            }
        }
        check("alive".equals(LeapMenuRules.onlyInRoom(targets,1,t->t.name().equals("alive")?1:2)),"whole room selects only eligible teammate");
        check(LeapMenuRules.onlyInRoom(targets,-1,t->1)==null,"outside room cannot leap");
        check(LeapMenuRules.onlyInRoom(List.of(new LeapMenuRules.Target("a",1,1,true),new LeapMenuRules.Target("b",2,2,true)),1,t->1)==null,"shared room never chooses arbitrarily");
        var members=List.of(new LeapMenuRules.Member("own",0,false),new LeapMenuRules.Member("b",2,false),new LeapMenuRules.Member("a",1,false),new LeapMenuRules.Member("ghost",-1,true));
        check(LeapMenuRules.orderedNames(members,"own",2).equals(List.of("a","b")),"server map follows alive tab order, excluding self/dead");
        check(LeapMenuRules.orderedNames(members,"own",1).isEmpty(),"incomplete map snapshot rejected");
        check(LeapMenuRules.orderedNames(members,"missing",2).isEmpty(),"missing own tab identity rejected");
        check(LeapMenuRules.orderedNames(List.of(new LeapMenuRules.Member("own",0,false),new LeapMenuRules.Member("a",1,false),new LeapMenuRules.Member("b",1,false)),"own",2).isEmpty(),"duplicate tab indices rejected");
        System.out.println("Spirit Leap: "+checks+" checks passed.");
    }
}
