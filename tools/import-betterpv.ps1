# The workspace owner confirmed permission to port BetterPV on 2026-12-29.
# Preserve the upstream namespace, UI assets and licenses. Resolve its original
# Stonecutter 26.2/26.3 switches for the Minecraft 26.3 build used by UNS.
$ErrorActionPreference='Stop'
$projectRoot=Split-Path -Parent $PSScriptRoot
$sourceRoot=Join-Path $projectRoot 'BetterPV-master'
$targetRoot=Join-Path $projectRoot 'profile-viewer'
function Convert-VersionSource([string]$value) {
    $pattern='(?ms)^[ \t]*//\? if >=(26\.[23]) \{\r?\n(.*?)(?=^[ \t]*(?:\*/)?//\?\})'
    # All four upstream conditional files use >=26.2 or >=26.3; both are true.
    $value=[regex]::Replace($value,'(?ms)^[ \t]*//\? if >=26\.[23] \{\r?\n(.*?)(?:\*/)?//\?\} else \{\r?\n.*?(?:\*/)?//\?\}',{param($match) $match.Groups[1].Value -replace '^([ \t]*)/\*','$1'})
    $value=[regex]::Replace($value,'(?ms)^[ \t]*//\? if >=26\.[23] \{\r?\n(.*?)(?:\*/)?//\?\}',{param($match) $match.Groups[1].Value -replace '^([ \t]*)/\*','$1'})
    $value=$value.Replace('com.mojang.blaze3d.GpuFormat','com.mojang.renderpearl.api.GpuFormat')
    $value=$value.Replace('com.mojang.blaze3d.textures.FilterMode','com.mojang.renderpearl.api.textures.FilterMode')
    $value=$value.Replace('com.mojang.blaze3d.textures.GpuTexture','com.mojang.renderpearl.api.textures.GpuTexture')
    $value=$value.Replace('MinecraftSessionService','SessionService').Replace('InputConstants.isKeyDown(mc.getWindow(), ','InputConstants.isKeyDown(')
    return $value
}
foreach($relative in @('src/main/java','pricing-client/src/main/java','update-client/src/main/java')) {
    $from=Join-Path $sourceRoot $relative
    Get-ChildItem -LiteralPath $from -Recurse -File -Filter '*.java' | ForEach-Object {
        $suffix=[IO.Path]::GetRelativePath($from,$_.FullName)
        if($suffix -in @('dev\vy\betterpv\client\gui\LoadingEggFinale.java','dev\vy\betterpv\client\gui\FakeBanScreen.java')) {return}
        $destination=Join-Path $targetRoot ('src/main/java/'+$suffix)
        New-Item -ItemType Directory -Path (Split-Path -Parent $destination) -Force | Out-Null
        $value=Convert-VersionSource ([IO.File]::ReadAllText($_.FullName))
        if($suffix -eq 'dev\vy\betterpv\client\BetterPVClient.java') {
            # Retain the viewer lifecycle; UNS manages distribution and updates.
            $value=$value.Replace('VyaddonsUpdateChecker.initialize();','// Integrated release updates are managed by UNS.')
            $value=$value.Replace('BetterPvCosmetics.initialize();','// Standalone in-world cosmetics are not part of the profile viewer.')
            $value=$value.Replace('BetterPvCosmetics.onResourceReload();','').Replace('BetterPvCosmetics.close();','')
        }
        if($suffix -eq 'dev\vy\betterpv\client\ProfileViewerOpener.java') {
            $value=$value.Replace('public final class ProfileViewerOpener {',"public final class ProfileViewerOpener {`n    /** Larp integration: all entry points follow the module toggle. */`n    public static java.util.function.BooleanSupplier canOpen = () -> true;")
            $value=$value.Replace('private static void open(String name, PvTab tab, PvSubTab sub, boolean catInvasion) {',"private static void open(String name, PvTab tab, PvSubTab sub, boolean catInvasion) {`n        if (!canOpen.getAsBoolean()) return;")
            $value=$value.Replace('public static boolean tryHandleStyle(Style style) {',"public static boolean tryHandleStyle(Style style) {`n        if (!canOpen.getAsBoolean()) return false;")
            $value=$value.Replace('public static boolean tryHandleChatCommand(String command) {',"public static boolean tryHandleChatCommand(String command) {`n        if (!canOpen.getAsBoolean()) return false;")
            $value=$value.Replace('public static void tick(Minecraft client) {',"public static void tick(Minecraft client) {`n        if (!canOpen.getAsBoolean()) {pendingName = null;openDelayTicks = 0;return;}")
        }
        # The two original prank classes were merged into UNS's LoadingTroll.
        # Profile loading itself must never trigger the local command sequence.
        $value=$value.Replace('import dev.vy.betterpv.client.gui.LoadingEggFinale;','')
        $value=$value.Replace('ClientTickEvents.END_CLIENT_TICK.register(LoadingEggFinale::tick);','')
        $value=$value.Replace(' || LoadingEggFinale.isActive()','').Replace('LoadingEggFinale.isActive()','false')
        $value=$value.Replace('LoadingEggFinale.start();','// Automatic loading-screen pranks remain disabled.')
        if($suffix -eq 'dev\vy\betterpv\client\gui\SecretBanTrigger.java') {
            $value=$value.Replace('return "B4nM3".equalsIgnoreCase(name);','return false; // Larp port: no fake-ban profile names.')
        }
        if($suffix -eq 'dev\vy\betterpv\client\BetterPVClient.java') {
            $value=$value.Replace('if (client.player != null) client.player.sendSystemMessage(', 'if (client.player != null) client.gui.hud.getChat().addClientSystemMessage(')
            $value=$value.Replace('net.minecraft.network.chat.Component.literal("§c[BetterPV] §r" + message)','UnsChat.message(message,0xFF5555)')
            $value=[regex]::Replace($value,'net\.minecraft\.network\.chat\.Component\.literal\(\s*"BetterPV: another mod uses /pv\. Use /betterpv pv \[name\] instead\."\s*\)\.withColor\(0xFFD36A\)','UnsChat.message("Another mod uses /pv. Use /uns pv [name] instead.",0xFFD36A)')
        }
        if($suffix -eq 'dev\vy\betterpv\client\PartyJoinPvNotifier.java') {
            $value=$value.Replace('Component.literal("[BPV] ").withStyle(Style.EMPTY.withColor(0x5B8CFF).withBold(true))','UnsChat.prefix()')
        }
        if($suffix -eq 'dev\vy\betterpv\client\api\BetterPvSessionAuth.java') {
            $value=$value.Replace('Component.literal("[BetterPV] Profile lookup failed: your system clock is out of sync. ")','dev.vy.betterpv.client.UnsChat.message("Profile lookup failed: your system clock is out of sync. ",0xAAAAAA)')
            $value=[regex]::Replace($value,'Component\.literal\(failure\.userMessage\(\) \+ " "\)\s*\.setStyle\(Style\.EMPTY\.withColor\(0xFFAAAAAA\)\)','dev.vy.betterpv.client.UnsChat.message(failure.userMessage().replaceFirst("^BetterPV ","Profile viewer ")+" ",0xAAAAAA)')
        }
        if($suffix -eq 'dev\vy\betterpv\client\cosmetics\CosmeticRenderer.java') {
            $value=$value.Replace('addClientSystemMessage(Component.literal(text))','addClientSystemMessage(dev.vy.betterpv.client.UnsChat.message(text,0xFFFFFF))')
        }
        $value=$value.Replace('[BetterPV]','[UNS]').Replace('[BPV]','[UNS]')
        [IO.File]::WriteAllText($destination,$value,[Text.UTF8Encoding]::new($false))
    }
}
$resourceSource=Join-Path $sourceRoot 'src/main/resources'
$resourceTarget=Join-Path $targetRoot 'src/main/resources'
New-Item -ItemType Directory -Path $resourceTarget -Force | Out-Null
foreach($directory in @('assets','data','vypv')) {
    Copy-Item -LiteralPath (Join-Path $resourceSource $directory) -Destination $resourceTarget -Recurse -Force
}
$mixins=Get-Content -LiteralPath (Join-Path $resourceSource 'betterpv.mixins.json') -Raw | ConvertFrom-Json
$mixins.client=@($mixins.client | Where-Object {$_ -notmatch 'Cosmetics|SkyHanni|UpdaterTooltip'})
[IO.File]::WriteAllText((Join-Path $resourceTarget 'betterpv.mixins.json'),($mixins | ConvertTo-Json -Depth 10),[Text.UTF8Encoding]::new($false))
$licenseTarget=Join-Path $resourceTarget 'META-INF/licenses/betterpv'
New-Item -ItemType Directory -Path $licenseTarget -Force | Out-Null
Copy-Item -LiteralPath (Join-Path $sourceRoot 'LICENSE') -Destination $licenseTarget -Force
Copy-Item -LiteralPath (Join-Path $sourceRoot 'THIRD_PARTY_NOTICES.md') -Destination $licenseTarget -Force
if(Test-Path (Join-Path $sourceRoot 'LICENSES')) {Copy-Item -LiteralPath (Join-Path $sourceRoot 'LICENSES') -Destination $licenseTarget -Recurse -Force}
Write-Output 'Imported the original BetterPV viewer and assets for Minecraft 26.3.'
