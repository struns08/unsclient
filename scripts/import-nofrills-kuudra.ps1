# Maintainer reference: imports the upstream baseline. Manual UNS adaptations and fixes follow this step.
$ErrorActionPreference='Stop'
$upstream=Join-Path $PSScriptRoot '../build/nofrills-skyblock/NoFrills-main'
$target=Join-Path $PSScriptRoot '../src/client/java/dev/uns/client/kuudra'
New-Item -ItemType Directory -Force $target | Out-Null
$files=@(Get-ChildItem "$upstream/src/main/java/nofrills/features/kuudra/*.java")
$files+=Get-Item "$upstream/src/main/java/nofrills/misc/KuudraUtil.java"
$files+=Get-Item "$upstream/src/main/java/nofrills/misc/ShardData.java"
foreach($file in $files) {
    $code=Get-Content -LiteralPath $file.FullName -Raw
    $code=$code -replace 'package nofrills\.(features\.kuudra|misc);','package dev.uns.client.kuudra;'
    $code=$code -replace '(?m)^import meteordevelopment\.orbit\..*;\r?\n',''
    $code=$code -replace '(?m)^import nofrills\.(config|events|misc)\..*;\r?\n',''
    $code=$code -replace '(?m)^import nofrills\.hud\.HudManager;\r?\n',''
    $code=$code -replace 'import static nofrills\.Main\.mc;','import static dev.uns.client.kuudra.KuudraCompat.mc;'
    $code=$code -replace 'import static nofrills\.misc\.','import static dev.uns.client.kuudra.'
    $code=$code -replace '(?m)^\s*@Event(?:Listener|Handler)(\([^\r\n]*\))?\s*\r?\n',"`n"
    $code=$code -replace 'private static void on','public static void on'
    $code=$code -replace '(package dev.uns.client.kuudra;)',"`$1`n`nimport dev.uns.client.kuudra.KuudraCompat.*;"
    $code="// Adapted from NoFrills cf4c6d8 (GPL-3.0); see META-INF/licenses/NoFrills-GPL-3.0.txt.`n"+$code
    [IO.File]::WriteAllText((Join-Path $target $file.Name),$code)
}
$utilsFile=Join-Path $target 'Utils.java'
$utils=Get-Content $utilsFile -Raw
if(!$utils.Contains('public static String getMarketId(Component text)')) {
    $original=Get-Content "$upstream/src/main/java/nofrills/misc/Utils.java" -Raw
    $methods=''
    foreach($signature in @('public static String getMarketId(Component text)','public static String getMarketId(ItemStack stack)')) {
        $start=$original.IndexOf($signature)
        $end=$original.IndexOf('{',$start)
        $depth=1
        while($depth -gt 0) {$end++;if($original[$end] -eq '{') {$depth++};if($original[$end] -eq '}') {$depth--}}
        $methods+="`n    "+$original.Substring($start,$end-$start+1)+"`n"
    }
    [IO.File]::WriteAllText($utilsFile,$utils.TrimEnd().TrimEnd('}')+$methods+"}`n")
}
Copy-Item "$upstream/LICENSE" (Join-Path $PSScriptRoot '../licenses/NoFrills-GPL-3.0.txt')
