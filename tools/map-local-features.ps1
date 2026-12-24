$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$out=Join-Path $root 'docs/source-feature-map'
New-Item -ItemType Directory -Force -Path $out | Out-Null
$projects=@(
    @{Name='UNS';Path='src';Feature='src/client/java/dev/uns/client/';Config='UnsScreen.java'},
    @{Name='SkyOcean';Path='SKYOCEAN SRC';Feature='/features/';Config='/config/features/'},
    @{Name='Skyblocker';Path='SKYBLOCKER SRC/Skyblocker-main';Feature='/skyblock/';Config='/config/configs/'},
    @{Name='SkyHanni';Path='SkyHanni-beta';Feature='/features/';Config='/config/features/'},
    @{Name='LEGIT';Path='LEGIT SRC';Feature='/controllers/';Config='/ui/'},
    @{Name='IHAUNAT';Path='IHAUNAT SRC';Feature='/controllers/';Config='/GUI/'},
    @{Name='UNS Updater';Path='updater/src';Feature='/updater/';Config=''},
    @{Name='Discord relay';Path='IRC';Feature='IRC/';Config=''},
    @{Name='UI experiment';Path='Uns-UI-Experiment/src';Feature='/client/';Config='UnsScreen.java'},
    @{Name='UI design reference';Path='Nw ui';Feature='/uns-ui/';Config='UnsScreen.java'}
)
$rows=[Collections.Generic.List[object]]::new()
$summaries=[Collections.Generic.List[object]]::new()
function Unescape-Text([string]$value) {
    return $value.Replace('\n',' ').Replace('\"','"').Replace('§','').Trim()
}
foreach($project in $projects) {
    $count=0;$lines=0
    $files=Get-ChildItem -LiteralPath (Join-Path $root $project.Path) -Recurse -File | Where-Object {
        $_.Extension -in '.java','.kt','.js','.tsx','.jsx' -and $_.FullName -notmatch '[\\/](build|node_modules|\.gradle[^\\/]*|\.git)[\\/]'
    }
    foreach($file in $files) {
        $relative=[IO.Path]::GetRelativePath($root,$file.FullName).Replace('\','/')
        $text=[IO.File]::ReadAllText($file.FullName)
        $count++;$lines+=($text.Split("`n").Length)
        $isFeature=$relative.Contains($project.Feature)
        $isConfig=$project.Config -and $relative.Contains($project.Config)
        $kind=if($isConfig){'Configuration'}elseif($isFeature){'Feature source'}else{'Supporting source'}
        $category='Core'
        $tail=''
        if($isConfig -and $project.Config.StartsWith('/')) {$tail=$relative.Split(@($project.Config),[StringSplitOptions]::None)[-1]}
        elseif($isFeature -and $project.Feature.StartsWith('/')) {$tail=$relative.Split(@($project.Feature),[StringSplitOptions]::None)[-1]}
        if($tail.Contains('/')) {$category=$tail.Substring(0,$tail.LastIndexOf('/'))}
        elseif($tail) {$category='General'}
        $title=[regex]::Replace($file.BaseName,'(?<=[a-z0-9])(?=[A-Z])',' ')
        $start=1
        $classMatch=[regex]::Match($text,'(?m)^\s*(?:public\s+|internal\s+|abstract\s+|final\s+|data\s+)*(?:class|object|enum class|interface|record)\s+\w+')
        if($classMatch.Success) {$start=1+($text.Substring(0,$classMatch.Index).Split("`n").Length-1)}
        $rows.Add([pscustomobject]@{project=$project.Name;category=$category;kind=$kind;title=$title;description='Source component; not necessarily an independently toggleable feature.';path=$relative;line=$start})
        foreach($match in [regex]::Matches($text,'(?<![\w.])(?:literal|(?:ClientCommandManager|Commands)\.literal)\(\s*"(?<name>[^"\r\n]+)"')) {
            $line=1+($text.Substring(0,$match.Index).Split("`n").Length-1)
            $rows.Add([pscustomobject]@{project=$project.Name;category='Commands';kind='Command literal';title=$match.Groups['name'].Value;description='Registered command or subcommand literal; inspect the source for its full command path.';path=$relative;line=$line})
        }
        if($file.Name -eq 'UnsScreen.java') {
            $names=[regex]::Match($text,'(?s)MODULE_NAMES\s*=\s*\{(?<values>.*?)\};')
            $descs=[regex]::Match($text,'(?s)MODULE_DESCRIPTIONS\s*=\s*\{(?<values>.*?)\};')
            $labels=[regex]::Matches($names.Groups['values'].Value,'"(?<v>(?:\\.|[^"\\])*)"')
            $details=[regex]::Matches($descs.Groups['values'].Value,'"(?<v>(?:\\.|[^"\\])*)"')
            for($i=0;$i -lt $labels.Count;$i++) {
                $name=Unescape-Text $labels[$i].Groups['v'].Value
                if(!$name){continue}
                $desc=if($i -lt $details.Count){Unescape-Text $details[$i].Groups['v'].Value}else{''}
                $rows.Add([pscustomobject]@{project=$project.Name;category='Module menu';kind='Module label';title=$name;description=$desc;path=$relative;line=(1+$text.Substring(0,$names.Index).Split("`n").Length-1)})
            }
        }
        # Human-facing feature labels, as written in SkyHanni's configuration.
        foreach($match in [regex]::Matches($text,'(?s)@(?:ConfigOption|Category)\s*\(\s*name\s*=\s*"(?<name>(?:\\.|[^"\\])*)"(?:\s*,\s*desc\s*=\s*"(?<desc>(?:\\.|[^"\\])*)")?')) {
            $name=Unescape-Text $match.Groups['name'].Value
            if(!$name){continue}
            $line=1+($text.Substring(0,$match.Index).Split("`n").Length-1)
            $rows.Add([pscustomobject]@{project=$project.Name;category=$category;kind='Setting label';title=$name;description=(Unescape-Text $match.Groups['desc'].Value);path=$relative;line=$line})
        }
        # SkyOcean delegated settings and Skyblocker public config fields.
        if($isConfig) {
            foreach($match in [regex]::Matches($text,'(?m)^\s*(?:var\s+(?<k>\w+)\s+by\s+(?:boolean|int|long|float|double|enum|string)|public\s+(?:boolean|int|float|double|String|Color)\s+(?<j>\w+)\s*=)')) {
                $name=($match.Groups['k'].Value+$match.Groups['j'].Value)
                $line=1+($text.Substring(0,$match.Index).Split("`n").Length-1)
                $rows.Add([pscustomobject]@{project=$project.Name;category=$category;kind='Setting field';title=([regex]::Replace($name,'(?<=[a-z0-9])(?=[A-Z])',' '));description=$match.Value.Trim();path=$relative;line=$line})
            }
        }
    }
    $summaries.Add([pscustomobject]@{project=$project.Name;files=$count;lines=$lines;path=$project.Path})
}
# English descriptions catch features configured through translation keys instead of annotations.
foreach($project in $projects | Where-Object {$_.Name -in 'SkyOcean','Skyblocker'}) {
    $lang=Get-ChildItem -LiteralPath (Join-Path $root $project.Path) -Filter en_us.json -Recurse -File | Where-Object {$_.FullName -notmatch '[\\/]build[\\/]'} | Select-Object -First 1
    if(!$lang){continue}
    $translations=[IO.File]::ReadAllText($lang.FullName) | ConvertFrom-Json -AsHashtable
    $relative=[IO.Path]::GetRelativePath($root,$lang.FullName).Replace('\','/')
    foreach($key in ($translations.Keys | Sort-Object)) {
        if($key -notmatch '(?:^|\.)config\.' -or $translations[$key] -isnot [string]){continue}
        $parts=$key.Split('.')
        $category=if($parts.Length -gt 2){$parts[2]}else{'General'}
        $rows.Add([pscustomobject]@{project=$project.Name;category=$category;kind='Translated setting';title=$translations[$key];description=$key;path=$relative;line=1})
    }
}
$json=ConvertTo-Json -InputObject @($rows.ToArray()) -Depth 5 -Compress
[IO.File]::WriteAllText((Join-Path $out 'catalogue.json'),$json)
$summaries | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath (Join-Path $out 'inventory.json') -Encoding utf8
$html=@'
<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Local mod feature catalogue</title><style>
body{margin:0;background:#101318;color:#e8eaf0;font:15px/1.5 system-ui,sans-serif}main{max-width:1400px;margin:auto;padding:28px}h1{margin:0;color:#c4a1ff}p{max-width:1000px;color:#bbc2d0}header{position:sticky;top:0;background:#101318f5;padding:12px 0;border-bottom:1px solid #424852}input,select,button{font:inherit;padding:10px;background:#232934;color:#fff;border:1px solid #667085;border-radius:6px;margin:3px}input{width:min(500px,85%)}article{padding:13px 15px;border:1px solid #353d49;border-radius:8px;margin:10px 0;background:#191f28}.meta{color:#b99cdd;font-size:13px}h3{margin:3px 0}a{color:#79c8ff}small{color:#aab3c1}.hint{font-size:13px}#count{margin:8px}button{cursor:pointer}</style>
<main><h1>Local mod feature catalogue</h1>
<p>Index of feature implementations, configuration labels, translated options and supporting source files in this workspace. A source component is not automatically a working player feature. Configuration entries include sub-options, so totals are <b>not feature counts</b>. No runtime compatibility testing was performed.</p>
<header><input id="q" placeholder="Search features, descriptions, classes or paths…"><select id="project"><option value="">All projects</option></select><select id="kind"><option value="">Features and settings</option><option>Feature source</option><option>Configuration</option><option>Setting label</option><option>Setting field</option><option>Translated setting</option><option>Module label</option><option>Command literal</option><option>Supporting source</option><option value="all">Everything</option></select><div id="count"></div></header>
<section id="results"></section><button id="more">Show 100 more</button>
<script>const data=__DATA__;
const $=id=>document.getElementById(id),esc=s=>String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
for(const name of [...new Set(data.map(x=>x.project))]){const o=document.createElement('option');o.value=o.textContent=name;$('project').append(o)}
let limit=100,filtered=[];function render(reset=true){if(reset)limit=100;const words=$('q').value.toLowerCase().trim().split(/\s+/).filter(Boolean),p=$('project').value,k=$('kind').value;filtered=data.filter(x=>(!p||x.project===p)&&(k==='all'||(k?x.kind===k:x.kind!=='Supporting source'))&&words.every(w=>(x.project+' '+x.category+' '+x.title+' '+x.description+' '+x.path).toLowerCase().includes(w)));$('count').textContent=`${filtered.length.toLocaleString()} matching entries · showing ${Math.min(limit,filtered.length)}`;$('results').innerHTML=filtered.slice(0,limit).map(x=>`<article><div class="meta">${esc(x.project)} / ${esc(x.category)} · ${esc(x.kind)}</div><h3>${esc(x.title)}</h3><div>${esc(x.description)}</div><small><a href="../../${encodeURI(x.path)}">${esc(x.path)}</a> · line ${x.line}</small></article>`).join('');$('more').hidden=limit>=filtered.length}
for(const id of ['q','project','kind'])$(id).addEventListener('input',()=>render());$('more').onclick=()=>{limit+=100;render(false)};render();</script></main></html>
'@
[IO.File]::WriteAllText((Join-Path $out 'catalogue.html'),$html.Replace('__DATA__',$json.Replace('<','\u003c')))
foreach($project in $projects) {
    $md=[Text.StringBuilder]::new()
    [void]$md.AppendLine('# '+$project.Name+' — local source feature index')
    [void]$md.AppendLine("`nEntries are source/configuration evidence, not verified working features. Support code and individual settings are not counted as standalone features.`n")
    $items=$rows | Where-Object {$_.project -eq $project.Name -and $_.kind -ne 'Supporting source'}
    foreach($group in ($items | Group-Object category | Sort-Object Name)) {
        [void]$md.AppendLine("`n## "+$group.Name+"`n")
        foreach($row in $group.Group) {
            $link='../../'+$row.path.Replace(' ','%20')
            $title=$row.title.Replace("`n",' ').Replace('|','\|')
            $description=$row.description.Replace("`n",' ')
            [void]$md.AppendLine('- **'+$title+'** ('+$row.kind+') — '+$description+' [source](<'+$link+'>), line '+$row.line)
        }
    }
    [IO.File]::WriteAllText((Join-Path $out ($project.Name.Replace(' ','-')+'.md')),$md.ToString())
}
$summaries | Format-Table -AutoSize | Out-String | Write-Output
Write-Output ('Catalogue entries: '+$rows.Count)
