package dev.uns.client;

final class SlotPairsTest {
    static void check(boolean ok) { if(!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        var pairs=new SlotPairs("");
        check(!pairs.press(0) && pairs.selected()==0 && pairs.save().isEmpty());
        check(pairs.press(39) && pairs.partner(0)==39 && pairs.partner(39)==0);
        check(!pairs.press(8) && !pairs.press(8) && pairs.selected()==-1);
        check(!pairs.press(35) && pairs.press(9));
        for(int invalid:new int[]{-1,40,41,100}) check(!pairs.press(invalid));
        var restored=new SlotPairs(pairs.save()+",4:4,1:x,35:2,41:39,12:40");
        check(restored.save().equals("0:39,9:35"));
        check(restored.press(35) && restored.partner(9)==-1 && restored.partner(35)==-1);
        check(!restored.press(15) && restored.press(0) && restored.selected()==-1);
        check(restored.save().isEmpty());
        System.out.println("Inventory pair checks passed");
    }
}
