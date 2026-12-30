package dev.uns.client;

import java.net.URI;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.*;

/** Merged BetterPV LoadingEggFinale/FakeBanScreen, ported with permission confirmed
 * by the workspace owner. Original design/text: Vyriv (All Rights Reserved).
 * Explicit local invocation retains the original sequence. Remote playback is
 * permission-gated and dismissible; its only server action is the fixed /limbo command. */
public final class LoadingTroll extends Screen {
    enum Action { NONE,CLOSE_PROFILE,SEND_LIMBO,SHOW_SCREEN,REMOTE_SCREEN }
    static final class Timeline {
        private enum Step { CLOSE_PROFILE,WAIT_FIRST,LIMBO,WAIT_SECOND,SHOW,DONE }
        private final int firstWait,secondWait;
        private final boolean remote;
        private Step step=Step.CLOSE_PROFILE;
        private long due;
        Timeline(int firstWait,int secondWait) {
            this(firstWait,secondWait,false);
        }
        Timeline(int firstWait,int secondWait,boolean remote) {
            if(firstWait<900 || firstWait>1100 || secondWait<500 || secondWait>1000) throw new IllegalArgumentException("Invalid original prank timing");
            this.firstWait=firstWait;this.secondWait=secondWait;this.remote=remote;
        }
        Action advance(long now) {
            return advance(now,true);
        }
        Action advance(long now,boolean screenFree) {
            return switch(step) {
                case CLOSE_PROFILE -> {step=Step.WAIT_FIRST;due=now+firstWait;yield remote?Action.NONE:Action.CLOSE_PROFILE;}
                case WAIT_FIRST -> {if(now>=due) step=Step.LIMBO;yield Action.NONE;}
                case LIMBO -> {step=Step.WAIT_SECOND;due=now+secondWait;yield Action.SEND_LIMBO;}
                case WAIT_SECOND -> {if(now>=due) step=Step.SHOW;yield Action.NONE;}
                case SHOW -> {
                    if(remote && !screenFree) yield Action.NONE;
                    step=Step.DONE;yield remote?Action.REMOTE_SCREEN:Action.SHOW_SCREEN;
                }
                case DONE -> Action.NONE;
            };
        }
        boolean done() {return step==Step.DONE;}
    }
    private static final Component TO_SERVER_LIST=Component.translatable("gui.toMenu");
    private static final Component TO_TITLE=Component.translatable("gui.toTitle");
    private static final String APPEAL_LABEL="https://www.hypixel.net/appeal";
    private static final URI RICKROLL=URI.create("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
    private static final String BAN_DURATION="29d 23h 59m 58s";
    private static final char[] BAN_ID_ALPHABET="0123456789ABCDEFGHJKLMNPQRSTUVWXYZ".toCharArray();
    private static Timeline pending;
    private static BooleanSupplier remotePermission=()->false;
    private static boolean remotePending;
    private static Object remoteWorld;
    private static UUID remoteAccount;
    private static boolean remoteLimboSent;
    private static long remoteSettleUntil;
    private static long remoteExpiry;
    private static String pendingSender="";

    private final Screen parent;
    private final String banId;
    private final boolean remote;
    private final String sender;
    private final LinearLayout layout=LinearLayout.vertical();

    private LoadingTroll(Screen parent) {
        this(parent,false,"");
    }
    private LoadingTroll(Screen parent,boolean remote,String sender) {
        super(Component.translatable("disconnect.lost"));
        this.parent=parent;this.banId=randomBanId();this.remote=remote;this.sender=sender;
    }
    static void configureRemotePermission(BooleanSupplier permission) {remotePermission=permission;}
    static void cancelRemote() {if(remotePending) pending=null;}
    static boolean isActive() {return pending!=null && !pending.done();}
    static void startLocal() {
        var client=Minecraft.getInstance();
        client.execute(()->{
            if(client.player!=null && !isActive() && !(client.gui.screen() instanceof LoadingTroll)) {
                remotePending=false;
                pending=new Timeline(jitter(900,1100),jitter(500,1000));
            }
        });
    }
    static void startRemote(String sender) {
        var client=Minecraft.getInstance();
        client.execute(()->{
            if(!remotePermission.getAsBoolean() || client.player==null || client.level==null || isActive() || client.gui.screen() instanceof LoadingTroll) return;
            remotePending=true;remoteWorld=client.level;remoteAccount=client.player.getUUID();remoteLimboSent=false;
            remoteSettleUntil=0;remoteExpiry=System.currentTimeMillis()+30000;pendingSender=sender;
            pending=new Timeline(jitter(900,1100),jitter(500,1000),true);
        });
    }
    static void tick(Minecraft client) {
        if(pending==null) return;
        long now=System.currentTimeMillis();
        if(remotePending) {
            var screen=client.gui.screen();
            if(now>=remoteExpiry || screen instanceof DisconnectedScreen || screen instanceof TitleScreen || screen instanceof JoinMultiplayerScreen
                || (client.player!=null && (!remoteAccount.equals(client.player.getUUID()) || !remotePermission.getAsBoolean()))
                || (!remoteLimboSent && (client.player==null || client.level!=remoteWorld))) {pending=null;return;}
            if(client.player==null || client.level==null) return;
            tickRemote(client,now);
        } else tickLocal(client,now);
        if(pending!=null && pending.done()) pending=null;
    }
    private static void tickLocal(Minecraft client,long now) {
        switch(pending.advance(now)) {
            case CLOSE_PROFILE -> {if(client.gui.screen() instanceof dev.vy.betterpv.client.gui.ProfileViewerScreen) client.gui.setScreen(null);}
            case SEND_LIMBO -> {var connection=client.getConnection();if(client.player!=null && connection!=null) connection.sendCommand("limbo");}
            case SHOW_SCREEN -> showLocal(client);
            default -> {}
        }
    }
    private static void showLocal(Minecraft client) {
        client.disconnect(new LoadingTroll(new JoinMultiplayerScreen(new TitleScreen())),false);
    }
    private static void tickRemote(Minecraft client,long now) {
        switch(pending.advance(now,client.gui.screen()==null && now>=remoteSettleUntil)) {
            case SEND_LIMBO -> {
                var connection=client.getConnection();
                if(!remotePermission.getAsBoolean() || connection==null) {pending=null;return;}
                remoteLimboSent=true;remoteSettleUntil=now+3000;
                connection.sendCommand("limbo");
            }
            case REMOTE_SCREEN -> showRemote(client,pendingSender);
            default -> {}
        }
    }
    private static void showRemote(Minecraft client,String sender) {
        remoteWorld=client.level;
        client.gui.setScreen(new LoadingTroll(client.gui.screen(),true,sender));
    }
    @Override public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partialTick) {
        graphics.fill(0,0,this.width,this.height,0xff202020);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partialTick) {
        extractBackground(graphics,mouseX,mouseY,partialTick);
        super.extractRenderState(graphics,mouseX,mouseY,partialTick);
    }
    @Override protected void init() {
        this.layout.defaultCellSetting().alignHorizontallyCenter().padding(10);
        this.layout.addChild(new StringWidget(this.title,this.font));
        MultiLineTextWidget reasonWidget=new MultiLineTextWidget(reasonMessage(this.banId),this.font).setMaxWidth(this.width-50).setCentered(true);
        reasonWidget.setComponentClickHandler(this::handleStyleClick);
        this.layout.addChild(reasonWidget);
        this.layout.defaultCellSetting().padding(2);
        Button backButton;
        if(this.minecraft!=null && this.minecraft.allowsMultiplayer()) {
            backButton=Button.builder(TO_SERVER_LIST,button->onClose()).width(200).build();
        } else backButton=Button.builder(TO_TITLE,button->onClose()).width(200).build();
        this.layout.addChild(backButton);
        this.layout.arrangeElements();this.layout.visitWidgets(this::addRenderableWidget);this.repositionElements();
    }
    @Override protected void repositionElements() {FrameLayout.centerInRectangle(this.layout,this.getRectangle());}
    @Override public Component getNarrationMessage() {return CommonComponents.joinForNarration(this.title,reasonMessage(this.banId));}
    @Override public boolean shouldCloseOnEsc() {return remote;}
    @Override public boolean isPauseScreen() {return false;}
    @Override public void tick() {
        if(remote && (!remotePermission.getAsBoolean() || minecraft.player==null || minecraft.level!=remoteWorld)) onClose();
    }
    @Override public void onClose() {
        minecraft.gui.setScreen(remote?parent:minecraft.allowsMultiplayer()?parent:new TitleScreen());
        if(remote && minecraft.player!=null) minecraft.gui.hud.getChat().addClientSystemMessage(ChatMessages.message("That was a visual Larp prank from "+sender+". Your connection stayed active."));
    }
    private void handleStyleClick(Style style) {
        if(style!=null && this.minecraft!=null && style.getClickEvent()!=null) defaultHandleClickEvent(style.getClickEvent(),this.minecraft,this);
    }
    static Component reasonMessage(String banId) {
        MutableComponent body=Component.empty();
        body.append(Component.literal("You are temporarily banned for ").withStyle(ChatFormatting.RED));
        body.append(Component.literal(BAN_DURATION).withStyle(ChatFormatting.WHITE));
        body.append(Component.literal(" from this server!").withStyle(ChatFormatting.RED));
        body.append(Component.literal("\n\n"));
        body.append(Component.literal("Reason: ").withStyle(ChatFormatting.GRAY));
        body.append(Component.literal("Cheating through the use of unfair game advantages.").withStyle(ChatFormatting.WHITE));
        body.append(Component.literal("\n"));
        body.append(Component.literal("Find out more: ").withStyle(ChatFormatting.GRAY));
        body.append(Component.literal(APPEAL_LABEL).withStyle(style->style.withColor(ChatFormatting.AQUA).withUnderlined(true).withClickEvent(new ClickEvent.OpenUrl(RICKROLL))));
        body.append(Component.literal("\n"));
        body.append(Component.literal("Ban ID: ").withStyle(ChatFormatting.GRAY));
        body.append(Component.literal("#"+banId).withStyle(ChatFormatting.WHITE));
        body.append(Component.literal("\n"));
        body.append(Component.literal("Sharing your Ban ID may affect the processing of your appeal!").withStyle(ChatFormatting.GRAY));
        return body;
    }
    static String randomBanId() {
        var rng=ThreadLocalRandom.current();StringBuilder id=new StringBuilder(7);boolean letter=false,digit=false;
        for(int i=0;i<7;i++) {char c=BAN_ID_ALPHABET[rng.nextInt(BAN_ID_ALPHABET.length)];id.append(c);if(Character.isLetter(c)) letter=true;else digit=true;}
        if(!letter) id.setCharAt(rng.nextInt(7),(char)('A'+rng.nextInt(26)));
        if(!digit) id.setCharAt(rng.nextInt(7),(char)('0'+rng.nextInt(10)));
        return id.toString();
    }
    private static int jitter(int minimum,int maximum) {return ThreadLocalRandom.current().nextInt(minimum,maximum+1);}
}
