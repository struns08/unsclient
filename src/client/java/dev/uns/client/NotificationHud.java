package dev.uns.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Shared, transient notification cards for modules that offer notification output. */
final class NotificationHud {
    private static final class Notice {
        private Component message;
        private ItemStack stack;
        private long duration;
        private String dropKey;
        private long dropCount=1;
        private float scale;
        private long start;
        private long entranceStart;
        private final DashboardTexture texture=new DashboardTexture("screen_notice_"+nextTextureId++);
        private final SmoothCanvas canvas=new SmoothCanvas();
        private String textureKey="";
        private Notice(Component message,ItemStack stack,long start,long duration,float scale) {
            this.message=message;this.stack=stack;this.start=start;this.duration=duration;this.scale=scale;
        }
        private void close() { texture.close();textureKey=""; }
    }

    private static final ArrayDeque<Notice> notices=new ArrayDeque<>();
    private static final int PANEL_WIDTH=218,HEADER_HEIGHT=25,CARD_HEIGHT=52;
    private static int nextTextureId;
    private static long previewUntil;
    private static final Component PREVIEW=Component.literal("RARE DROP! ")
        .append(Component.literal("Poisonous Potato (+74✯ Magic Find)"));
    private static final Notice PREVIEW_NOTICE=new Notice(PREVIEW,new ItemStack(Items.POISONOUS_POTATO),0,1000,1f);
    private static final Notice FUEL_SAMPLE=new Notice(Component.literal("DRILL FUEL! 10% fuel remaining"),
        new ItemStack(Items.DIAMOND_PICKAXE),0,1000,1f);
    private static final Notice EVENT_SAMPLE=new Notice(Component.literal("DON EXPRESSO LEAVING! Don Expresso leaves in 1 minute"),
        new ItemStack(Items.CLOCK),0,1000,1f);
    private static Notice fuel;

    private NotificationHud() {}

    static void show(Component message,ItemStack stack,int durationMillis) {
        if(durationMillis<=0) return;
        if(notices.size()>=3) notices.removeFirst().close();
        float scale=styleModule(title(message))==23?1f:requestedScale();
        notices.addLast(new Notice(message.copy(),stack.copy(),System.currentTimeMillis(),durationMillis,scale));
    }

    static void showDrop(Component message,ItemStack stack,int durationMillis,String key,long amount) {
        if(durationMillis<=0 || key.isEmpty()) return;
        long now=System.currentTimeMillis();
        for(var iterator=notices.iterator();iterator.hasNext();) {
            Notice notice=iterator.next();
            if(key.equals(notice.dropKey) && (notice.entranceStart==0 || now-notice.start<notice.duration)) {
                iterator.remove();
                notice.dropCount=notice.dropCount>Long.MAX_VALUE-amount?Long.MAX_VALUE:notice.dropCount+amount;
                notice.message=message.copy();
                if(!stack.isEmpty()) notice.stack=stack.copy();
                notice.start=now;
                notice.duration=durationMillis;
                notice.scale=requestedScale();
                notices.addLast(notice);
                return;
            }
        }
        if(notices.size()>=3) notices.removeFirst().close();
        Notice notice=new Notice(message.copy(),stack.copy(),now,durationMillis,requestedScale());
        notice.dropKey=key;
        notice.dropCount=amount;
        notices.addLast(notice);
    }
    static void clearDrops() {
        for(var iterator=notices.iterator();iterator.hasNext();) {
            Notice notice=iterator.next();if(notice.dropKey!=null) {iterator.remove();notice.close();}
        }
    }

    static void show(String title,String detail) {
        show(Component.literal(title+"! "+detail),ItemStack.EMPTY,3000);
    }

    static void show(String title,String detail,ItemStack icon,int durationMillis) {
        show(Component.literal(title+"! "+detail),icon,durationMillis);
    }

    static void showFuel(String title,String detail,ItemStack icon,int durationMillis) {
        if(durationMillis<=0) return;
        if(fuel!=null) fuel.close();
        fuel=new Notice(Component.literal(title+"! "+detail),icon.copy(),System.currentTimeMillis(),durationMillis,1f);
    }

    static HudLayout.Bounds fuelBounds(int w,int h) {
        return HudLayout.bounds(10,w,h,PANEL_WIDTH,CARD_HEIGHT);
    }
    static HudLayout.Bounds eventBounds(int w,int h) {
        HudStyle.use(23);
        return HudLayout.bounds(16,w,h,cardWidth(EVENT_SAMPLE),CARD_HEIGHT);
    }
    static void renderEventPreview(GuiGraphicsExtractor graphics,HudLayout.Bounds bounds) {
        long now=System.currentTimeMillis();EVENT_SAMPLE.start=now-300;
        HudStyle.use(23);
        draw(graphics,bounds,List.of(EVENT_SAMPLE),now,cardWidth(EVENT_SAMPLE));
    }

    static void renderFuelPreview(GuiGraphicsExtractor graphics,HudLayout.Bounds bounds) {
        long now=System.currentTimeMillis();
        FUEL_SAMPLE.start=now-300;
        draw(graphics,bounds,List.of(FUEL_SAMPLE),now,PANEL_WIDTH);
    }

    static void preview() {
        long now=System.currentTimeMillis();previewUntil=now+3000;
        PREVIEW_NOTICE.start=PREVIEW_NOTICE.entranceStart=now;PREVIEW_NOTICE.duration=3000;
    }

    static void render(GuiGraphicsExtractor graphics,DeltaTracker delta) {
        if(Minecraft.getInstance().gui.screen()!=null) return;
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        long now=System.currentTimeMillis();
        if(fuel!=null) {
            if(now-fuel.start>=fuel.duration || !UnsClient.STATS.flag("fuelNotifications",false)) {
                fuel.close();
                fuel=null;
            } else {
                draw(graphics,fuelBounds(graphics.guiWidth(),graphics.guiHeight()),List.of(fuel),now,PANEL_WIDTH);
            }
        }
        for(var iterator=notices.iterator();iterator.hasNext();) {
            Notice notice=iterator.next();
            boolean disabled=notice.dropKey!=null && (!UnsClient.STATS.flag("dropAlerts",false)
                || !UnsClient.STATS.flag("dropCard",true) || UnsClient.STATS.option("dropDisplayMode",1,2)!=0);
            boolean waiting=notice.dropKey!=null && notice.entranceStart==0;
            if(disabled || !waiting && now-notice.start>=notice.duration) {iterator.remove();notice.close();}
        }
        List<Notice> visible=new ArrayList<>(notices.reversed());
        List<Notice> eventNotices=visible.stream().filter(n->styleModule(title(n.message))==23).toList();
        if(!eventNotices.isEmpty()) {
            HudStyle.use(23);
            int eventWidth=eventNotices.stream().mapToInt(n->cardWidth(n)).max().orElse(PANEL_WIDTH);
            int eventHeight=eventNotices.size()*CARD_HEIGHT+(eventNotices.size()-1)*7;
            var eventBounds=HudLayout.bounds(16,graphics.guiWidth(),graphics.guiHeight(),eventWidth,eventHeight);
            draw(graphics,eventBounds,eventNotices,now,eventWidth);
        }
        visible=visible.stream().filter(n->styleModule(title(n.message))!=23).toList();
        if(visible.isEmpty()) return;
        int baseWidth=panelWidth(visible),baseHeight=panelHeight(visible.size());
        var bounds=HudLayout.bounds(6,graphics.guiWidth(),graphics.guiHeight(),baseWidth,baseHeight);
        draw(graphics,bounds,visible,now,baseWidth);
    }

    static void renderScreenPreview(GuiGraphicsExtractor graphics) {
        long now=System.currentTimeMillis();
        if(now>=previewUntil) return;
        PREVIEW_NOTICE.scale=requestedScale();
        var bounds=HudLayout.bounds(6,graphics.guiWidth(),graphics.guiHeight(),previewWidth(),previewHeight());
        draw(graphics,bounds,List.of(PREVIEW_NOTICE),now,previewWidth());
    }

    static void renderPreview(GuiGraphicsExtractor graphics,HudLayout.Bounds bounds) {
        Ui.theme(UnsClient.STATS.option("uiTheme",Ui.DEFAULT_THEME,Ui.THEMES.length));
        long now=System.currentTimeMillis();
        PREVIEW_NOTICE.scale=requestedScale();
        PREVIEW_NOTICE.start=PREVIEW_NOTICE.entranceStart=now-300;
        draw(graphics,bounds,List.of(PREVIEW_NOTICE),now,previewWidth());
    }

    static int previewWidth() { return panelWidth(List.of(PREVIEW_NOTICE)); }
    static int previewHeight() { return panelHeight(1); }
    static void closePreview() {previewUntil=0;PREVIEW_NOTICE.entranceStart=0;PREVIEW_NOTICE.close();FUEL_SAMPLE.close();EVENT_SAMPLE.close();}

    private static String title(Component message) {
        String raw=message.getString().replaceAll("§.","").strip();
        int separator=raw.indexOf('!');
        return (separator<0?raw:raw.substring(0,separator)).strip().toUpperCase(Locale.ROOT);
    }

    private static Component detail(Component message) {
        String raw=message.getString();
        int separator=raw.indexOf('!');
        if(separator<0) return HudFont.styled(message);
        int start=separator+1;
        if(start<raw.length() && raw.charAt(start)==' ') start++;
        final int contentStart=start;
        var result=Component.empty();
        int[] offset={0};
        message.visit((style,part)->{
            int partStart=offset[0],partEnd=partStart+part.length();
            offset[0]=partEnd;
            int keepFrom=Math.max(contentStart,partStart);
            if(partEnd>keepFrom)
                result.append(Component.literal(part.substring(keepFrom-partStart)).setStyle(style));
            return java.util.Optional.empty();
        },net.minecraft.network.chat.Style.EMPTY);
        return HudFont.styled(result);
    }

    private static int cardWidth(Component message) {
        var font=Minecraft.getInstance().font;
        Component heading=HudFont.bold(title(message));
        float width=Math.max(font.width(heading)+42,font.width(detail(message))+44);
        return Math.max(PANEL_WIDTH,Math.round(width));
    }

    private static Component detail(Notice notice) {
        Component line=detail(notice.message);
        return notice.dropCount>1?Component.literal(String.format(Locale.US,"%,d",notice.dropCount)+"x ").append(line):line;
    }

    private static int cardWidth(Notice notice) {
        var font=Minecraft.getInstance().font;
        return Math.max(PANEL_WIDTH,Math.max(font.width(HudFont.bold(title(notice.message)))+42,font.width(detail(notice))+44));
    }

    private static int panelWidth(List<Notice> visible) {
        int width=Math.round(cardWidth(PREVIEW)*requestedScale());
        for(Notice notice:visible) width=Math.max(width,Math.round(cardWidth(notice)*notice.scale));
        return Math.max(1,width);
    }

    private static int panelHeight(int rows) {
        float scale=requestedScale();
        for(Notice notice:notices) scale=Math.max(scale,notice.scale);
        return Math.max(1,Math.round((rows*CARD_HEIGHT+Math.max(0,rows-1)*7)*scale));
    }

    private static float requestedScale() {
        return 2.2f*new float[]{1f,1.5f,2f,2.5f}[UnsClient.STATS.option("dropSize",0,4)];
    }

    private static void draw(GuiGraphicsExtractor graphics,HudLayout.Bounds bounds,List<Notice> visible,
            long now,int baseWidth) {
        var font=Minecraft.getInstance().font;
        float layoutScale=bounds.width()/(float)baseWidth;
        float yOffset=0;
        boolean motion=UnsClient.STATS.flag("uiAnimations",true);
        for(Notice notice:visible) {
            HudStyle.use(styleModule(title(notice.message)));
            boolean rareDrop=notice.dropKey!=null || notice==PREVIEW_NOTICE;
            if(rareDrop && notice.entranceStart==0) notice.start=notice.entranceStart=now;
            float restingScale=notice.scale*layoutScale;
            float age=now-notice.start;
            float enter=motion?Math.min(1,age/220f):1,exit=motion?Math.min(1,(notice.duration-age)/350f):1;
            var frame=DropTitleMotion.at(now-notice.entranceStart,notice.duration-(long)age,
                UnsClient.STATS.flag("dropCardAnimation",true));
            float opacity=rareDrop?frame.alpha():Math.min(enter,exit);
            float scale=restingScale*(rareDrop?frame.scale():1);
            int alpha=Math.max(1,Math.round(255*opacity));
            if(rareDrop && opacity<.02f) {yOffset+=(CARD_HEIGHT+7)*restingScale;continue;}
            String heading=title(notice.message);
            Component line=detail(notice);
            int cardWidth=cardWidth(notice);
            int accent=Ui.ACCENT;
            prepareTexture(notice,cardWidth,accent);
            float x=bounds.x()+bounds.width()/2f-cardWidth*scale/2;
            float y=bounds.y()+yOffset+(rareDrop?frame.y()*restingScale:-8*scale*(1-enter));
            notice.texture.draw(graphics,Math.round(x),Math.round(y),
                Math.round(cardWidth*scale),Math.round(CARD_HEIGHT*scale),rareDrop?opacity:1f);
            var pose=graphics.pose();pose.pushMatrix();pose.translate(x,y);pose.scale(scale,scale);
            Component headingText=HudFont.bold(heading);
            HudFont.draw(graphics,font,headingText,HudStyle.TITLE_X,9,(alpha<<24)|(accent&0xffffff),false);
            if(notice.stack.isEmpty()) HudFont.draw(graphics,font,"✦",8,HEADER_HEIGHT+6,(alpha<<24)|(accent&0xffffff),true);
            else graphics.item(notice.stack,7,HEADER_HEIGHT+3);
            HudFont.draw(graphics,font,line,31,HEADER_HEIGHT+6,(alpha<<24)|0xffffff,true);
            pose.popMatrix();
            yOffset+=(CARD_HEIGHT+7)*restingScale;
        }
    }

    private static int styleModule(String heading) {
        String text=heading.toLowerCase(Locale.ROOT);
        if(text.contains("fuel")) return 27;
        if(text.contains("fetchur")) return 4;
        if(text.contains("puzzler")) return 5;
        if(text.contains("fire sale")) return 25;
        if(text.contains("expresso") || text.contains("event")) return 23;
        if(text.contains("ability") || text.contains("pickobulus")) return 16;
        return 21;
    }
    private static void prepareTexture(Notice notice,int width,int accent) {
        String key=width+"|"+accent+"|"+HudStyle.design();
        if(key.equals(notice.textureKey)) return;
        notice.texture.resize(width*2,CARD_HEIGHT*2);
        notice.canvas.begin(notice.texture.pixels(),width*2,CARD_HEIGHT*2,2);
        HudStyle.panel(notice.canvas,width,CARD_HEIGHT,accent,"bell");
        notice.canvas.end();
        notice.texture.upload();
        notice.textureKey=key;
    }
}
