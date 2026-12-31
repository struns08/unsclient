package dev.uns.client;

import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.util.*;
import net.minecraft.world.phys.Vec3;

public final class ChatWaypointLineVerification {
    private static int checks;
    private static void equal(Object actual,Object expected,String name){checks++;if(!Objects.equals(actual,expected))throw new AssertionError(name+": "+actual+" != "+expected);}
    public static void main(String[] args)throws Exception{
        var book=new ChatWaypointBook();var coords=new ChatWaypointRules.Coordinates(-123,64,456);String id=book.offer(coords,0);
        equal(ChatWaypoints.lineTargets(book.snapshot(100),100,true).size(),0,"chat offer does not draw before clicking Show waypoint");
        equal(book.show(id,1000),true,"activate marker");
        equal(ChatWaypoints.lineTargets(book.snapshot(1001),1001,true),List.of(new Vec3(-122.5,64.5,456.5)),"line targets block center");
        equal(ChatWaypoints.lineTargets(book.snapshot(1001),1001,false),List.of(),"toggle hides all lines");
        equal(book.snapshot(1001).size(),1,"toggle leaves marker active");
        equal(ChatWaypoints.lineTargets(book.snapshot(1001),1001,true).size(),1,"toggle restores active marker line");
        equal(ChatWaypoints.lineTargets(book.snapshot(60999),60999,true).size(),1,"line remains until full 60-second lifetime");
        equal(ChatWaypoints.lineTargets(book.snapshot(61000),61000,true).size(),0,"line expires with marker");
        book.show(id,62000);book.remove(id);equal(ChatWaypoints.lineTargets(book.snapshot(62001),62001,true).size(),0,"dismissal removes line");
        book.show(id,63000);book.clearActive();equal(ChatWaypoints.lineTargets(book.snapshot(63001),63001,true).size(),0,"clear command removes line");
        book.show(id,64000);book.clearWorld();equal(ChatWaypoints.lineTargets(book.snapshot(64001),64001,true).size(),0,"world change removes line");
        equal(book.show(id,64002),false,"previous world's button cannot restore line");
        var expired=new ChatWaypointBook.Waypoint("expired",coords,100);
        equal(ChatWaypoints.lineTargets(List.of(expired),100,true),List.of(),"expired entries never render");
        for(int i=0;i<20;i++){String token=book.offer(new ChatWaypointRules.Coordinates(i,64,i),70000);book.show(token,70000);}
        equal(ChatWaypoints.lineTargets(book.snapshot(70001),70001,true).size(),16,"multiple line count respects existing marker limit");
        try(var stream=ChatWaypointLineVerification.class.getClassLoader().getResourceAsStream("dev/uns/client/ChatWaypoints.class")){
            var model=ClassFile.of().parse(Objects.requireNonNull(stream).readAllBytes());
            equal(model.methods().stream().filter(m->m.methodName().stringValue().equals("drawLines")).flatMap(m->m.code().stream()).flatMap(c->c.elementStream())
                .anyMatch(e->e instanceof InvokeInstruction i && i.owner().asInternalName().equals("dev/uns/client/NavigationLineRenderer") && i.name().stringValue().equals("draw")),true,"chat waypoints use the shared navigation renderer");
        }
        System.out.println("Chat waypoint lines: "+checks+" checks passed.");
    }
}
