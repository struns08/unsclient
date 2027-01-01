package dev.uns.client;

import dev.uns.client.dungeon.DungeonManager;
import net.minecraft.client.Minecraft;
import java.util.*;

/** One local set of options for all Dungeon modules. No companion-mod config is changed. */
public final class DungeonTools {
    public static final int INFO=75, DOORS=76, RADAR=77, STAR_BOXES=78, MIMIC=79, PARTY_STATS=80, HISTORY=81, ROOM_EDITOR=82;
    static final int[] GROUPS={59,66,INFO,DOORS,RADAR,STAR_BOXES,MIMIC,PARTY_STATS,HISTORY,ROOM_EDITOR,67,68,69,70,71,72,73,74};
    static boolean isModule(int index) {return index==59 || index>=66 && index<=ROOM_EDITOR;}
    static void toggle(int index) {
        boolean enabled=!group(index);
        UnsClient.STATS.setFlag("dungeons.group."+index,enabled);
        if(index==RADAR && enabled) {
            UnsClient.STATS.setFlag("dungeons.group.66",true);
            UnsClient.STATS.setFlag("dungeons.dungeonMap.enableMap",true);
        }
        if(index==ROOM_EDITOR) dev.uns.client.dungeon.DungeonCatalog.reidentify();
    }

    record Option(int group,String path,boolean initial,String title,String detail) {
        String key() {return "dungeons."+path;}
        boolean enabled() {return UnsClient.STATS.flag(key(),initial);}
    }
    static final List<Option> OPTIONS=List.of(
        new Option(59,"scoreMilestones",false,"Local score messages","Print 270 and 300 milestones in local chat."),
        new Option(59,"dungeonScore.enableScoreHUD",true,"Score HUD","Estimate the final score and remaining secrets for S and S+."),
        new Option(59,"copilot",true,"Dungeon Copilot","Show the next objective for the current phase."),
        new Option(59,"splits",true,"Run splits","Track blood open, clear, boss entry and boss phases."),
        new Option(59,"milestones",true,"Class milestone","Display current class and milestone."),
        new Option(59,"deaths",true,"Death counter","Track deaths and the first Spirit pet exemption."),
        new Option(59,"playerSecretsTracker",true,"Player secrets","Show nearby and shared finds per player. Remote totals require UNS sync."),
        new Option(59,"dungeonScore.enableDungeonScore270Title",false,"270 title","Display a title on reaching S rank."),
        new Option(59,"dungeonScore.enableDungeonScore270Sound",false,"270 sound","Play a sound on reaching S rank."),
        new Option(59,"dungeonScore.enableDungeonScore270Message",false,"270 party message","Send the S milestone to party chat."),
        new Option(59,"dungeonScore.enableDungeonScore300Title",true,"300 title","Display a title on reaching S+ rank."),
        new Option(59,"dungeonScore.enableDungeonScore300Sound",true,"300 sound","Play a sound on reaching S+ rank."),
        new Option(59,"dungeonScore.enableDungeonScore300Message",false,"300 party message","Send the S+ milestone to party chat."),
        new Option(59,"dungeonScore.enableDungeonCryptsMessage",false,"Crypt message","Report missing crypts to party chat at the selected score."),
        new Option(66,"darkenUnexplored",true,"Dim unvisited rooms","Brighten a room when any party member enters it."),
        new Option(66,"hideInBoss",false,"Hide in boss","Hide the map when the boss fight starts."),
        new Option(66,"scanInfo",false,"Scan summary","Print secrets, crypts and puzzle names when the floor is scanned."),
        new Option(INFO,"showTotalCrypts",true,"Total crypts","Include crypts identified by room scans."),
        new Option(66,"showPuzzleNames",false,"Always label puzzles","Show puzzle and trap labels even with other names hidden."),
        new Option(66,"roomNameCheckmarkColor",false,"Status colors","Tint room names to match checkmarks."),
        new Option(66,"showSecretsProgress",true,"Secret progress","Replace checks with found / total for rooms with secrets."),
        new Option(66,"changePuzzleColor",false,"Puzzle status text","Color puzzle names instead of checkmarks."),
        new Option(66,"centerCheckmarks",true,"Center checkmarks","Center markers within multi-tile rooms."),
        new Option(66,"numberCheckmarks",false,"Number markers","Show secret counts instead of checkmarks."),
        new Option(66,"whiteCheckBlood",true,"Watcher check","White check once the Watcher has finished spawning enemies."),
        new Option(DOORS,"greenKey",true,"Green with a key","Highlight doors you can unlock in green."),
        new Option(66,"useVanillaOwnHead",false,"Own arrow","Replace your head with a bright rotating arrow with contrasting borders."),
        new Option(66,"headBorder",true,"Player borders","Frame player heads on the map."),
        new Option(66,"spiritLeapNames",true,"Spirit Leap names","Show player names when holding a leap."),
        new Option(66,"showPlayerNames",false,"Player names","Always display teammate names."),
        new Option(66,"showPlayerRanks",false,"Player ranks","Use rank prefixes available in the tab list."),
        new Option(66,"showOwnName",false,"Own name","Include yourself in name labels."),
        new Option(66,"dungeonMap.enableMap",true,"Minimap","Scan loaded rooms on entry. Unvisited rooms appear slightly darker."),
        new Option(66,"dungeonMap.fancyMap",true,"Fancy map","Draw room tiles, doors, status and class markers."),
        new Option(66,"dungeonMap.showRoomLabels",true,"Room labels","Show matched room names and secrets."),
        new Option(66,"dungeonMap.showSelfHead",true,"Player heads","Use heads for players shown on the map."),
        new Option(66,"dungeonMap.showOutline",true,"Outline","Frame the map."),
        new Option(66,"dungeonMap.hideCheckmarks",false,"Hide checkmarks","Hide the map completion symbols."),
        new Option(66,"dungeonMap.showScoreMap",false,"End map","Keep displaying the map on the score screen."),
        new Option(66,"dungeonMap.backgroundBlur",false,"Dim background","Darken the backdrop for better contrast."),
        new Option(DOORS,"highlightDoorKeys",true,"Door keys","Highlight dropped Wither and Blood keys."),
        new Option(66,"rareRoomAlert.enabled",true,"Rare room alerts","Notify when a rare NPC is discovered."),
        new Option(66,"rareRoomAlert.showForTrinity",true,"Trinity","Alert and highlight the potion seller."),
        new Option(66,"rareRoomAlert.showForTomioka",true,"Tomioka","Alert when Tomioka is nearby."),
        new Option(66,"rareRoomAlert.showForDuncan",true,"Duncan","Alert when Duncan is nearby."),
        new Option(66,"possibleTrinity",false,"Possible Trinity","Warn at the start of a five-puzzle run."),
        new Option(66,"trinityParty",false,"Trinity party message","Share the room coordinates when Trinity appears."),
        new Option(67,"secretWaypoints.enableRoomMatching",true,"Room matching","Scan room blocks for secrets. Map labels and puzzles also request room matches."),
        new Option(67,"customPins",true,"Show personal markers","Display your own saved markers in matched rooms."),
        new Option(67,"secretWaypoints.enableSecretWaypoints",true,"Secret waypoints","Match dungeon rooms and rotate their waypoints."),
        new Option(67,"secretWaypoints.showSecretText",true,"Waypoint names","Display the secret number and label."),
        new Option(67,"secretWaypoints.adaptiveBoxSize",false,"Adaptive boxes","Scale boxes with distance."),
        new Option(67,"secretWaypoints.enableEntranceWaypoints",true,"Entrances","Paths to secrets."),
        new Option(67,"secretWaypoints.enableSuperboomWaypoints",true,"Superboom","Breakable walls."),
        new Option(67,"secretWaypoints.enableChestWaypoints",true,"Chests","Secret chests and trapped chests."),
        new Option(67,"secretWaypoints.enableItemWaypoints",true,"Items","Secret pickups."),
        new Option(67,"secretWaypoints.enableBatWaypoints",true,"Bats","Bat spawns."),
        new Option(67,"secretWaypoints.enableWitherWaypoints",true,"Wither essence","Essence skulls."),
        new Option(67,"secretWaypoints.enableRedstoneKeyWaypoints",true,"Redstone keys","Keys for locked secrets."),
        new Option(67,"secretWaypoints.enableLeverWaypoints",true,"Levers","Secret levers."),
        new Option(67,"secretWaypoints.enableFairySoulWaypoints",true,"Fairy souls","Hidden fairy souls."),
        new Option(67,"secretWaypoints.enableStonkWaypoints",true,"Dungeonbreaker and Stonk","Shortcuts through blocks."),
        new Option(67,"secretWaypoints.enableAotvWaypoints",true,"AOTV","Teleport shortcuts."),
        new Option(67,"secretWaypoints.enablePearlWaypoints",true,"Ender pearls","Pearl routes."),
        new Option(67,"secretWaypoints.enablePrinceWaypoints",true,"Prince","Prince locations."),
        new Option(67,"secretWaypoints.enableDefaultWaypoints",true,"Other waypoints","Miscellaneous room hints."),
        new Option(67,"clickedBlocks",true,"Clicked blocks","Mark opened chests, clicked levers and essence."),
        new Option(67,"clickedText",true,"Interaction labels","Label opened or locked secrets."),
        new Option(67,"randomClicked",false,"Random colors","Use a stable random color for each clicked block."),
        new Option(67,"secretCompass",true,"Secret compass","Project the Secret Tracker's particle trail to the reported distance."),
        new Option(67,"secretTracer",false,"Secret tracer","Draw a line to the nearest remaining secret."),
        new Option(67,"secretChime",true,"Secret chime","Chime on a secret click, pickup or room counter increase."),
        new Option(67,"muteChest",false,"Mute chest sounds","Mute vanilla chest sounds in dungeons."),
        new Option(67,"muteLever",false,"Mute lever sounds","Mute vanilla lever clicks in dungeons."),
        new Option(67,"syncSend",false,"Share secret progress","Send room and secret updates to party chat for other UNS players."),
        new Option(67,"secretSync.receiveRoomMatch",false,"Receive room matches","Use validated room data shared by your party."),
        new Option(67,"secretSync.receiveRoomSecretCount",false,"Receive secret counts","Sync the number of found secrets with your party."),
        new Option(67,"secretSync.hideReceivedWaypoints",false,"Hide shared secrets","Hide secrets found by other UNS party members."),
        new Option(68,"puzzleSolvers.solveThreeWeirdos",true,"Three Weirdos","Read NPC clues and mark the correct chest."),
        new Option(68,"puzzleSolvers.blazeSolver",true,"Higher or Lower","Mark the next two blazes in order."),
        new Option(68,"puzzleSolvers.creeperSolver",true,"Creeper Beams","Link matching prismarine targets through the creeper."),
        new Option(68,"puzzleSolvers.solveTrivia",true,"Ouro Trivia","Highlight the correct answer to each question."),
        new Option(68,"puzzleSolvers.solveTicTacToe",true,"Tic-Tac-Toe","Calculate the best legal move."),
        new Option(68,"puzzleSolvers.waterboardOneFlow",true,"Waterboard One Flow","Identify the variant and time every lever."),
        new Option(68,"puzzleSolvers.previewWaterPath",true,"Water preview","Trace the current water path."),
        new Option(68,"puzzleSolvers.previewLeverEffects",true,"Lever preview","Preview how a lever changes the board."),
        new Option(68,"puzzleSolvers.solveSilverfish",true,"Silverfish Ice Path","Calculate the shortest slide sequence."),
        new Option(68,"puzzleSolvers.solveIceFill",true,"Ice Fill","Solve all three ice floors."),
        new Option(68,"puzzleSolvers.solveBoulder",true,"Boulder","Compute a push sequence for the current board."),
        new Option(68,"puzzleSolvers.solveTeleportMaze",true,"Teleport Maze","Eliminate used pads and mark the exit."),
        new Option(RADAR,"starMobBorder",true,"Radar dot border","Outline the radar dots."),
        new Option(RADAR,"minibossColors",true,"Miniboss colors","Distinguish miniboss types by color."),
        new Option(RADAR,"radarHeads",false,"Radar heads","Use the mob's head if its skin is available."),
        new Option(RADAR,"radarHeadsBorder",true,"Radar head border","Frame radar heads."),
        new Option(69,"starredMobGlow",true,"Starred mob glow","Highlight enemies required for room completion."),
        new Option(69,"classBasedPlayerGlow",false,"Class glow","Color teammates by dungeon class."),
        new Option(69,"hideGlowLivid",true,"Disable class glow in Livid","Avoid confusing teammates with clones."),
        new Option(69,"highlightDeathmites",true,"Deathmites","Highlight lethal silverfish."),
        new Option(69,"fel",true,"Fels","Mark hidden Fels."),
        new Option(69,"felLine",false,"Fel tracer","Draw a line to nearby Fels."),
        new Option(69,"shadowAssassin",true,"Shadow Assassin","Warn when an assassin jumps to you."),
        new Option(69,"highlightSkeletonSkull",true,"Skeleton skulls","Mark the skulls of undead skeletons."),
        new Option(69,"hideSkeletonSkull",false,"Hide skeleton skulls","Hide skeleton skulls instead of highlighting them."),
        new Option(69,"hideSoulweaverSkulls",false,"Hide Soulweaver skulls","Hide Soulweaver Glove projectiles."),
        new Option(69,"hideSuperboomTNT",false,"Hide Superboom TNT","Hide dropped Superboom TNT."),
        new Option(69,"hideBlessing",false,"Hide blessings","Hide dropped blessings."),
        new Option(69,"hideReviveStone",false,"Hide revive stones","Hide dropped revive stones."),
        new Option(69,"hidePremiumFlesh",false,"Hide premium flesh","Hide premium flesh drops."),
        new Option(69,"hideJournalEntry",false,"Hide journals","Hide journal entries."),
        new Option(69,"hideHealerOrbs",false,"Hide healer orbs","Hide support orbs."),
        new Option(69,"hideHealerFairy",false,"Hide healer fairy","Hide the floating healing fairy."),
        new Option(MIMIC,"showMimic",true,"Mimic room","Mark the suspected room and report the chest opening."),
        new Option(70,"bloodCampTimer",true,"Blood timer","Track the Watcher countdown and clear time."),
        new Option(70,"bloodCampHelper",false,"Blood camp helper","Predict the landing position of flying Watcher mobs."),
        new Option(70,"theProfessor.fireFreezeStaffTimer",true,"Fire Freeze timer","Show the freeze window for the Professor."),
        new Option(70,"theProfessor.floor3GuardianHealthDisplay",true,"Guardian health","List health and respawn timers during F3 and M3."),
        new Option(70,"livid.enableLividColorBoundingBox",true,"Livid box","Mark the real Livid using the ceiling color."),
        new Option(70,"livid.enableLividColorGlow",false,"Livid glow","Give the real Livid a matching outline."),
        new Option(70,"livid.enableLividColorTitle",false,"Livid title","Announce the correct color."),
        new Option(70,"livid.enableLividColorText",false,"Livid chat","Print the Livid color in local chat."),
        new Option(70,"livid.solid",false,"Custom Livid color","Use a fixed color for the real boss."),
        new Option(70,"livid.hideWrong",false,"Hide clones","Hide the other Livids once the real one is known."),
        new Option(70,"terracotta.hideParticles",false,"Hide Terracotta particles","Suppress particle bursts in the Terracotta phase."),
        new Option(70,"terracotta.hideDamageSplash",false,"Hide Terracotta damage","Hide floating damage numbers in the Terracotta phase."),
        new Option(70,"damageSplashBoss",false,"Hide boss damage","Hide floating damage numbers during boss fights."),
        new Option(70,"cleanEnd",false,"Clean end","Hide remaining dungeon entities after a clear."),
        new Option(70,"cleanGuardians",false,"Ignore Guardians","Keep Guardians visible after the Professor fight."),
        new Option(71,"terminals.solveOrder",true,"Click in order","Mark the next three panes."),
        new Option(71,"terminals.solveColor",true,"Select a color","Match dyes, wool, glass and special dye items."),
        new Option(71,"terminals.solveStartsWith",true,"Starts with","Highlight items beginning with the requested letter."),
        new Option(71,"terminals.solveSameColor",true,"Same color","Show signed left and right click counts."),
        new Option(71,"terminals.solvePanes",true,"Correct all panes","Highlight remaining red panes."),
        new Option(71,"terminals.blockIncorrectClicks",false,"Block incorrect clicks","Prevent wrong answers and wrong rotation directions."),
        new Option(71,"terminals.hideWrong",false,"Hide wrong items","Hide non-matching items in color and letter terminals."),
        new Option(71,"devices.solveSimonSays",true,"Simon Says","Show the next buttons in the displayed sequence."),
        new Option(71,"devices.solveLightsOn",true,"Lights On","Highlight the switches for inactive lamps."),
        new Option(71,"devices.solveArrowAlign",true,"Arrow Align","Display rotations needed on each frame."),
        new Option(71,"devices.solveTargetPractice",true,"Target Practice","Show which targets have already been hit."),
        new Option(71,"goldor.enableGoldorWaypoints",true,"Goldor waypoints","Show unfinished terminals, devices and levers in this section."),
        new Option(71,"terminalHud.enableTerminalHud",true,"Terminal HUD","Show current section and progress."),
        new Option(71,"terminalHud.showTerminalStatus",true,"Completion status","Mark completed tasks."),
        new Option(71,"terminalHud.showPlayerAtTerminal",true,"Player names","Show the closest player at each task."),
        new Option(71,"terminalHud.showTerminals",true,"Terminals","List section terminals."),
        new Option(71,"terminalHud.showDevice",true,"Devices","List section devices."),
        new Option(71,"terminalHud.showLevers",true,"Levers","List section levers."),
        new Option(71,"terminalHud.showGate",true,"Gate","Show gate progress."),
        new Option(71,"springBoots",true,"Spring Boots","Notify at full charge."),
        new Option(PARTY_STATS,"showPlayerPerformances",false,"End of run report","Show the party report in local chat at the end of a run."),
        new Option(72,"fancyPartyFinder",true,"Party Finder","Filter listings, display requirements and missing classes."),
        new Option(72,"partyLevel",true,"Class levels","Color class levels in listings."),
        new Option(72,"partyFloor",true,"Floor number","Display the floor as a stack count."),
        new Option(72,"partyCarry",true,"Paid carries","Flag paid carry listings."),
        new Option(72,"partyNonPug",true,"Non-public groups","Flag guild and private listings."),
        new Option(72,"partyIneligible",true,"Ineligible groups","Mark groups you cannot join."),
        new Option(72,"partyMissing",true,"Missing classes","Show which classes a group needs."),
        new Option(72,"tabLevels",true,"Tab class colors","Color dungeon class levels in the tab list."),
        new Option(72,"leapOverlay.enableLeapOverlay",true,"Spirit Leap","Show teammate class, health and status in the leap menu."),
        new Option(72,"leapOverlay.showMap",true,"Leap map","Display the map when choosing a teammate."),
        new Option(72,"leapOverlay.largeMap",true,"Large Spirit Leap map","Replace the inventory grid with a large map and clickable teammate cards."),
        new Option(72,"leapOverlay.clickMap",true,"Clickable leap map","Click an identified teammate on the map to Spirit Leap to them."),
        new Option(72,"leapOverlay.healthPanel",true,"Leap health panel","Show teammate health centered above the Spirit Leap menu."),
        new Option(72,"leapOverlay.leapKeybinds",true,"Leap keybinds","Use keys 1–4 to choose a teammate."),
        new Option(72,"leapOverlay.enableLeapMessage",false,"Leap message","Announce the destination in party chat."),
        new Option(72,"lowHealth",false,"Low teammate health","Sound an alert when a teammate needs healing."),
        new Option(72,"healerOnly",true,"Healer only","Limit low-health alerts to the Healer class."),
        new Option(72,"mimicMessage.sendMimicMessage",false,"Mimic message","Report a killed mimic in party chat."),
        new Option(72,"princeMessage.sendPrinceMessage",false,"Prince message","Report a killed prince in party chat."),
        new Option(72,"batMessage.sendBatMessage",false,"Bat message","Report a killed secret bat in party chat."),
        new Option(72,"acceptReparty",false,"Accept reparty","Rejoin your previous leader after a disband."),
        new Option(73,"dungeonChestProfit.enableProfitCalculator",true,"Chest profit","Subtract the opening cost from reward value."),
        new Option(73,"dungeonChestProfit.includeEssence",true,"Include essence","Count essence at its Bazaar price."),
        new Option(73,"dungeonChestProfit.includeKismet",false,"Include Kismet","Subtract a Kismet Feather after rerolling."),
        new Option(73,"dungeonChestProfit.croesusProfit",true,"Croesus profit","Compare chest profits in Croesus."),
        new Option(73,"croesusHelper",true,"Croesus helper","Mark unopened runs and the most profitable chest."),
        new Option(73,"croesusLimit",true,"Run limit","Warn when the Croesus history is almost full."),
        new Option(73,"croesusUnopened",true,"Unopened tracker","Count runs with unclaimed chests."),
        new Option(73,"showUsedKismets",true,"Used Kismets","Track rerolled chests for each run."),
        new Option(73,"kismetStackSize",true,"Kismet count","Display remaining feathers on the reroll button."),
        new Option(73,"salvageHelper",true,"Salvage helper","Highlight salvageable dungeon equipment."),
        new Option(73,"onlyHighlightDonatedItems",false,"Donated only","Restrict salvage hints to museum donations."),
        new Option(73,"sellableItemsHighlighter",true,"Sellable items","Mark common dungeon drops at merchants."),
        new Option(73,"rareEffects",true,"Rare drops","Show a title and sound for rare dungeon rewards."),
        new Option(HISTORY,"logDungeonChatInfo",false,"Layout score","Show the layout rating in local chat after a scan."),
        new Option(ROOM_EDITOR,"autoFetchRooms",false,"Refresh room data","Check GitHub for new room signatures and ratings once per launch."),
        new Option(ROOM_EDITOR,"notifyMapUpdates",false,"Map update alerts","Check GitHub for newer IllegalMap reference releases."),
        new Option(74,"architectNotifier",true,"Architect milestone","Notify when an Architect puzzle reset is available."),
        new Option(74,"creationCooldown",true,"Instance cooldown","Track the cooldown after starting a dungeon."),
        new Option(74,"showOutside",false,"Show outside","Show cooldown elsewhere on SkyBlock."),
        new Option(74,"entranceOnly",true,"Entrance only","Only display the timer in the entrance room during runs."),
        new Option(74,"cooldownChat",false,"Ready message","Print a local message when the cooldown expires."),
        new Option(74,"blockCreation",false,"Prevent early creation","Block a new instance while the cooldown is active."),
        new Option(74,"raceGuide",true,"Dungeon Hub races","Show the next points of the selected race route."),
        new Option(74,"rainbowRace",true,"Rainbow route","Use different colors for consecutive race points."),
        new Option(74,"filterRare",false,"Filter rare drops","Hide common dungeon drop spam."),
        new Option(74,"filterBoss",false,"Boss dialogue","Hide boss chat after processing phase changes."),
        new Option(74,"filterKeys",false,"Filter keys and doors","Hide key pickup and door messages."),
        new Option(74,"filterClass",false,"Filter solo class","Hide unique class bonus messages."),
        new Option(74,"filterStats",false,"Filter solo stats","Hide solo class bonus stats."),
        new Option(74,"filterFairy",false,"Filter fairy messages","Hide healing fairy messages.")
    );
    private static final Map<String,Option> BY_PATH=new HashMap<>();
    static {for(var o:OPTIONS) if(BY_PATH.put(o.path,o)!=null) throw new IllegalStateException(o.path);}
    public static boolean group(int index) {
        return UnsClient.STATS.flag("dungeons.group."+index,UnsClient.STATS.flag("dungeons",false));
    }
    static boolean enabled() {
        for(int group:GROUPS) if(group(group)) return true;
        return false;
    }
    private static final Map<String,Integer> MODULE_SWITCHES=Map.of(
        "dungeonInfo",INFO, "doorHighlight.enableDoorHighlight",DOORS, "radar",RADAR,
        "starredMobBoundingBoxes",STAR_BOXES, "scanMimic",MIMIC, "logDungeons",HISTORY);
    public static boolean on(String path) {
        var module=MODULE_SWITCHES.get(path);
        if(module!=null) return group(module);
        Option setting=Objects.requireNonNull(BY_PATH.get(path),path);
        return group(setting.group) && setting.enabled();
    }
    public static int number(String path,int fallback,int count) {return UnsClient.STATS.option("dungeons."+path,fallback,count);}
    public static String text(String path,String fallback) {
        String value=UnsClient.STATS.textOption("dungeons."+path,fallback).strip();
        return value.isEmpty()?fallback:value;
    }
    public static List<String> board(Minecraft mc) {return SkyblockContext.scoreboardLines(mc);}
    public static void leapPanel(net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,int w,int h) {
        HudStyle.use(72);HudStyle.graphicsFrame(g,x,y,w,h);
    }
    public static net.minecraft.network.chat.Component leapText(String value) {return HudFont.text(value);}
    public static List<String> tab(Minecraft mc) {return SkyblockContext.tabLines(mc);}
    public static int color(String path,int fallback) {
        return VisualFeatures.color(number(path,fallback,VisualFeatures.PALETTE.length));
    }
    static void reset(int index) {
        for(var option:OPTIONS) if(option.group()==index) UnsClient.STATS.setFlag(option.key(),option.initial());
        String extra=switch(index) {
            case 59 -> "cryptsThreshold message270 message300 cryptMessage";
            case 66 -> "mapSize roomLabels preview mapBackground mapBackgroundAlpha borderStyle borderColor borderSpeed borderWidth trapColor headSize ownArrowSize headBorderColor checkStyle markScale";
            case 67 -> "markerName markerIndex markerCoords waypointStyle chime pitch clicked.chest clicked.trapped clicked.locked clicked.wither clicked.lever";
            case 69 -> "starColor felColor";
            case INFO -> "infoPosition infoBackground infoBackgroundAlpha";
            case DOORS -> "doorStyle witherColor doorColor doorsAhead";
            case RADAR -> "radarSize radarBorderColor radarColor";
            case STAR_BOXES -> "boxColor";
            case MIMIC -> "mimicColor extraMimic";
            case HISTORY -> "historyFloor";
            case ROOM_EDITOR -> "editorName editorType editorSecrets editorClear";
            case 70 -> "lividColor lividText";
            case 71 -> "goldorStyle";
            case 72 -> "partyFilter partyLevelMin messageMimic messagePrince messageBat leapMessage lowSound lowRepeat lowPitch";
            case 73 -> "price neutral profitColor lossColor unknownColor";
            case 74 -> "race mode return lookAhead raceColor";
            default -> "";
        };
        for(String path:extra.split(" ")) if(!path.isEmpty()) UnsClient.STATS.resetDungeonOption(path);
    }
    public static String id(net.minecraft.world.item.ItemStack stack) {return Diana.itemId(stack);}
    static void tick() {
        var mc=Minecraft.getInstance();
        DungeonManager.tick(mc,enabled(),mc.player!=null && SkyblockContext.onSkyblock(mc));
    }
    private DungeonTools() {}
}
