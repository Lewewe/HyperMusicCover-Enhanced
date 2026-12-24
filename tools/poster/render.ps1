# Renders a CoolApk feature poster: PNG always, plus MP4 when any media is a video.
# Usage: powershell -File tools\poster\render.ps1 <config.json>   (see README.md)
param([Parameter(Mandatory)][string]$Config)
$ErrorActionPreference = 'Stop'

$cfgPath = (Resolve-Path $Config).Path
$cfgDir = Split-Path $cfgPath
$cfg = [IO.File]::ReadAllText($cfgPath, [Text.Encoding]::UTF8) | ConvertFrom-Json
$at = { param($p) if ([IO.Path]::IsPathRooted($p)) { $p } else { Join-Path $cfgDir $p } }
$uri = { param($p) if ($p) { ([Uri](Resolve-Path (& $at $p)).Path).AbsoluteUri } else { '' } }  # images the page loads; empty, not $null, which JSON writes as {}
$out = & $at $cfg.out
New-Item -ItemType Directory -Force (Split-Path $out) | Out-Null
$still = if ($cfg.still) { [double]$cfg.still } else { 3 }

# 1. Probe each media file.
$media = @(foreach ($d in $cfg.devices) {
  $file = (Resolve-Path (& $at $d.media)).Path
  $p = (& ffprobe -v error -select_streams v:0 -show_entries stream=width,height:format=duration -of json $file | Out-String) | ConvertFrom-Json
  $isVideo = $file -notmatch '\.(png|jpe?g|webp|bmp)$'
  [pscustomobject]@{ file = $file; type = $d.type; label = $d.label; w = $p.streams[0].width; h = $p.streams[0].height
    video = $isVideo; dur = if ($isVideo) { [double]$p.format.duration } else { 0 } }
})  # @() so one device still has .Count in PowerShell 5.1

# Footer: config "footer", else the latest release tag of this repo.
$footer = if ($cfg.footer) { $cfg.footer } else { (& git -C $PSScriptRoot describe --tags --abbrev=0 2>$null) }

# Canvas: config "size": [w, h], else 16:9 when the screens side by side are wide, else 3:4 portrait.
$wide = ($media | ForEach-Object { $_.w / $_.h } | Measure-Object -Sum).Sum -gt 1.5
$size = if ($cfg.size) { @($cfg.size) } elseif ($wide) { 2560, 1440 } else { 1500, 2000 }

# 2. Render the layers with headless Edge and read the screen slots.
$edge = @("${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe", "$env:ProgramFiles\Google\Chrome\Application\chrome.exe") |
  Where-Object { Test-Path $_ } | Select-Object -First 1
$tmp = Join-Path $env:TEMP "hmce-poster-$PID"
New-Item -ItemType Directory -Force $tmp | Out-Null
$page = ([Uri](Join-Path $PSScriptRoot 'poster.html')).AbsoluteUri
function Invoke-Edge($layer, [string[]]$extra, $only = -1) {
  $c = [ordered]@{ layer = $layer; layout = $cfg.layout; extension = @{ name = $cfg.extension.name; tagline = $cfg.extension.tagline; icon = (& $uri $cfg.extension.icon) }; badge = $cfg.badge; name = $cfg.name; icon = (& $uri $cfg.icon); hero = (& $uri $cfg.hero); title = @($cfg.title); accent = $cfg.accent; bullets = @($cfg.bullets); size = $size; only = $only
    footer = $footer; tagline = $cfg.tagline; theme = $cfg.theme; devices = @($media | ForEach-Object { @{ type = $_.type; w = $_.w; h = $_.h; label = $_.label } }) }
  $b64 = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes(($c | ConvertTo-Json -Depth 5 -Compress)))
  # Own profile dir so a running Edge does not swallow the call; Start-Process -Wait because Edge is a GUI exe.
  $argv = @('--headless', '--disable-gpu', '--hide-scrollbars', '--force-device-scale-factor=1', "--window-size=$($size[0]),$($size[1])",
    "--user-data-dir=$tmp\profile", '--allow-file-access-from-files', '--virtual-time-budget=3000') + $extra + "`"$page#$b64`""
  Start-Process $edge -ArgumentList $argv -Wait -NoNewWindow -RedirectStandardOutput "$tmp\stdout.txt" -RedirectStandardError "$tmp\stderr.txt"
}
Invoke-Edge 'bg' @('--dump-dom')
$dom = Get-Content "$tmp\stdout.txt" -Raw -Encoding UTF8
if ($dom -notmatch 'data-slots="([^"]+)"') { throw "No slots in Edge output, see $tmp" }
$slots = @(([Net.WebUtility]::HtmlDecode($Matches[1]) | ConvertFrom-Json) | ForEach-Object { $_ })  # back to front; .i = index in devices
Invoke-Edge 'bg' @("--screenshot=$tmp\bg.png")
if (-not $media) {  # no devices: the background layer is the whole picture
  Copy-Item "$tmp\bg.png" "$out.png"; Write-Host "wrote $out.png"; Remove-Item -Recurse -Force $tmp -ErrorAction SilentlyContinue; return
}
Invoke-Edge 'mask' @("--screenshot=$tmp\mask.png")
# One frame layer per device so a front device's bezel and shadow land on top of the screens behind it.
for ($z = 0; $z -lt $slots.Count; $z++) { Invoke-Edge 'frame' @("--screenshot=$tmp\frame$z.png", '--default-background-color=00000000') $z }
foreach ($f in @('bg', 'mask') + (0..($slots.Count - 1) | ForEach-Object { "frame$_" })) {
  if (-not (Test-Path "$tmp\$f.png")) { throw "Edge did not write $f.png, see $tmp" }
}

# 3. Back to front: each media clipped to its rounded screen by the mask, then that device's frame.
function Invoke-Ffmpeg([bool]$asVideo, [string]$dest) {
  $in = @('-loop', '1', '-framerate', '30', '-i', "$tmp\bg.png")
  foreach ($m in $media) {
    if (-not $m.video) { $in += '-loop', '1', '-framerate', '30' }
    elseif (-not $asVideo) { $in += '-ss', [string][Math]::Min($still, $m.dur - 0.1) }  # only the PNG seeks
    elseif (-not $cfg.loop) { $in += '-stream_loop', '-1' }  # shorter clips restart until the longest ends
    $in += '-i', $m.file
  }
  $n = $media.Count
  $in += '-loop', '1', '-framerate', '30', '-i', "$tmp\mask.png"
  for ($z = 0; $z -lt $n; $z++) { $in += '-loop', '1', '-framerate', '30', '-i', "$tmp\frame$z.png" }
  $f = @("[$($n + 1):v]format=gray,split=$n" + (-join (0..($n - 1) | ForEach-Object { "[k$_]" }))); $last = '0:v'
  for ($i = 0; $i -lt $n; $i++) {
    $s = $slots[$i]
    $hold = if ($asVideo -and $cfg.loop -and $media[$s.i].video) { ',tpad=stop_mode=clone:stop_duration=3600' } else { '' }  # shorter clips hold their last frame
    $f += "[$($s.i + 1):v]scale=$($s.w):$($s.h):flags=lanczos,setsar=1,fps=30$hold,format=rgb24[v$i]"
    $f += "[k$i]crop=$($s.w):$($s.h):$($s.x):$($s.y)[c$i]"
    $f += "[v$i][c$i]alphamerge[m$i]"
    $f += "[$last][m$i]overlay=$($s.x):$($s.y)[u$i]"
    $f += "[u$i][$($n + 2 + $i):v]overlay[t$i]"; $last = "t$i"
  }
  $videos = $media | Where-Object video
  $len = ($videos | Measure-Object dur -Maximum).Maximum
  if ($asVideo -and $cfg.loop) {
    # Seamless loop: run to the longest clip, then fade the last $x s into the first $x s.
    # Plays from $x to the end and lands back on frame $x, so a looping player never cuts.
    $x = 0.6; $t = [Math]::Round($len, 2)
    $f += "[$last]trim=duration=$t,setpts=PTS-STARTPTS,split[la][lb]"
    $f += "[la]trim=start=$x,setpts=PTS-STARTPTS[lc]"
    $f += "[lb]trim=duration=$x,setpts=PTS-STARTPTS[ld]"
    $f += "[lc][ld]xfade=transition=fade:duration=${x}:offset=$($t - 2 * $x)[lv]"; $last = 'lv'
  }
  $f += "[$last]format=$(if ($asVideo) { 'yuv420p' } else { 'rgb24' })[v]"
  $o = if ($asVideo) {
    @('-t', [string]$len, '-c:v', 'libx264', '-preset', 'slow', '-crf', '16',
      '-pix_fmt', 'yuv420p', '-movflags', '+faststart', '-an')
  } else { @('-frames:v', '1') }
  & ffmpeg -v error -y @in -filter_complex ($f -join ';') -map '[v]' @o $dest
  if ($LASTEXITCODE) { throw "ffmpeg failed for $dest" }
  Write-Host "wrote $dest"
}
Invoke-Ffmpeg $false "$out.png"
if ($media | Where-Object video) { Invoke-Ffmpeg $true "$out.mp4" }
# Optional GIF (config "gif": width in px), made from the MP4 with one palette for the whole clip.
if ($cfg.gif -and (Test-Path "$out.mp4")) {
  & ffmpeg -v error -y -i "$out.mp4" -vf "fps=15,scale=$($cfg.gif):-1:flags=lanczos,split[a][b];[a]palettegen=stats_mode=diff[p];[b][p]paletteuse=dither=bayer:bayer_scale=4:diff_mode=rectangle" "$out.gif"
  if ($LASTEXITCODE) { throw "ffmpeg failed for $out.gif" }
  Write-Host "wrote $out.gif"
}
# Optional animated WebP (config "webp": width in px): full colour, so glows and gradients stay smooth.
if ($cfg.webp -and (Test-Path "$out.mp4")) {
  & ffmpeg -v error -y -i "$out.mp4" -vf "fps=12,scale=$($cfg.webp):-1:flags=lanczos" -c:v libwebp -q:v 55 -compression_level 6 -loop 0 -an "$out.webp"
  if ($LASTEXITCODE) { throw "ffmpeg failed for $out.webp" }
  Write-Host "wrote $out.webp"
}
Remove-Item -Recurse -Force $tmp -ErrorAction SilentlyContinue
