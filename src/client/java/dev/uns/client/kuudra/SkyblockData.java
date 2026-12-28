package dev.uns.client.kuudra;
import java.util.List;
import dev.uns.client.DungeonTools;
import static dev.uns.client.kuudra.KuudraCompat.mc;
public final class SkyblockData {
    public static List<String> getLines() {return DungeonTools.board(mc);}
}
