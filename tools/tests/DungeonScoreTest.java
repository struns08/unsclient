package dev.uns.client;

import dev.uns.client.dungeon.DungeonScore;
import java.util.List;

public final class DungeonScoreTest {
    private static void expect(int actual,int expected) {
        if(actual!=expected) throw new AssertionError("Expected "+expected+", got "+actual);
    }
    public static void main(String[] args) {
        var s=new DungeonScore();
        expect(s.score("F7"),-1);
        s.read(List.of("Cleared: 90% (123)", "Time Elapsed: 13m 59s"),List.of(
            " Completed Rooms: 18", "Secrets Found: 25%", "Secrets Found: 10", "Crypts: 0", "Ice Fill: [✔] (Tester)"));
        expect(s.seconds,839);
        expect(s.totalRooms(),20);
        expect(s.totalSecrets(),40);
        expect(s.score("F7"),270);
        expect(s.needed("F7",300),30);
        expect(s.minimum("F7",40),40);
        expect(s.minimum("F1",41),13);
        expect(s.minimum("M1",41),41);
        expect(s.minimum("E",41),-1);
        s.crypts=5;s.mimic=true;
        expect(s.minimum("F7",40),33);
        expect(s.needed("F7",300),23);
        s.read(List.of(),List.of("Secrets Found: 82.5%", "Secrets Found: 33"));
        expect(s.score("F7"),300);
        s.read(List.of(),List.of("Deaths: 1","Trivia: [✖] (Tester)", "Blaze: [✦]"));
        expect(s.score("F7"),278);
        s.spirit=true;s.paul=true;s.prince=true;s.bat=true;
        expect(s.score("F7"),291);
        expect(s.deathPenalty(),1);
        expect(s.minimum("F7",40),22);
        s.read(List.of(),List.of("Trivia: [✔]", "Blaze: [✔]"));
        expect(s.score("F7"),311);
        s.blood=true;expect(s.score("F7"),304);
        s.boss=true;expect(s.score("F7"),297);
        var other=new DungeonScore();
        other.rooms=10;other.cleared=100;other.percent=30;
        expect(other.score("E"),210);
        expect(other.score("F1"),300);
        expect(other.score("M1"),272);
        other.percent=85;
        expect(other.score("F6"),300);
        other.percent=100;
        expect(other.score("F7"),302);
        other.seconds=841;expect(other.score("M7"),302);
        other.seconds=1008;expect(other.score("F7"),292);
        other.seconds=576;expect(other.score("M1"),290);
        expect(DungeonScore.speed(20),90);
        expect(DungeonScore.speed(40),85);
        expect(DungeonScore.speed(50),83);
        expect(DungeonScore.speed(60),82);
        expect(DungeonScore.speed(1200),0);
        System.out.println("Dungeon score checks passed");
    }
}
