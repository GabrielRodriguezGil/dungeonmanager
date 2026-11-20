# Generates the textures of the mana crystals (ore of the mines) and the mana shard.
# The crystals are 3D block models made of cubes (models/block/*mana_crystal*.json, editable in Blockbench
# as "Java Block/Item"); these are the textures their faces use:
#   textures/block/mana_crystal.png            16x16 crystal faces: ice-white, cyan glowing core, translucent
#   textures/block/depleted_mana_crystal.png   16x16 dull grey-blue faces of the broken stumps, with cracks
#   textures/block/mana_rock.png               16x16 dark blue-grey rock of the crystal bases
#   textures/item/mana_crystal_large.png       16x16 inventory icon of the large crystal (2 blocks tall)
#   textures/item/mana_shard.png               16x16 mana shard
# Every side face maps the full texture width, so the bright left band, the cyan core and the shaded
# right band show on every cube whatever its size. The top rows are lighter: tips map them.
# Usage (from the project root):
#   powershell -ExecutionPolicy Bypass -File doc/tools/generate_mana_crystal_textures.ps1

param(
    [string]$Root = "src/main/resources/assets/dungeonmanager/textures"
)

Add-Type -AssemblyName System.Drawing

$rng = New-Object System.Random 4242
function C([string]$hex, [int]$a = 255) {
    $c = [System.Drawing.ColorTranslator]::FromHtml($hex)
    [System.Drawing.Color]::FromArgb($a, $c.R, $c.G, $c.B)
}

$ice = @{
    High = (C '#F4FBFF' 240); Light = (C '#D9F2FF' 220); Mid = (C '#ADE0F7' 210); Shade = (C '#82C2E3' 215)
    Edge = (C '#5A97C2' 230); Core = (C '#6CEBFF' 230); CoreHi = (C '#CFFFFF' 245)
}
$dull = @{
    High = (C '#AEB7C0'); Light = (C '#8D97A1'); Mid = (C '#77818C'); Shade = (C '#626C77')
    Edge = (C '#4C545E'); Core = (C '#6B7580'); CoreHi = (C '#8A949E')
}
$rock = @((C '#4A535E'), (C '#434B55'), (C '#525C67'), (C '#3C444D'))
$rockLight = @((C '#66717C'), (C '#5F6A75'))
$rockDark = @((C '#2F363E'), (C '#343B44'))

function Px($bmp, [int]$x, [int]$y, $c) {
    if ($x -lt 0 -or $y -lt 0 -or $x -ge $bmp.Width -or $y -ge $bmp.Height) { return }
    if ($c -is [array]) { $c = $c[$rng.Next($c.Length)] }
    $bmp.SetPixel($x, $y, $c)
}

function NewBmp([int]$w, [int]$h) {
    $bmp = New-Object System.Drawing.Bitmap $w, $h, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    for ($x = 0; $x -lt $w; $x++) { for ($y = 0; $y -lt $h; $y++) { $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(0, 0, 0, 0)) } }
    $bmp
}

function Save($bmp, [string]$rel) {
    $path = Join-Path $Root $rel
    New-Item -ItemType Directory -Force (Split-Path $path) | Out-Null
    $bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    Write-Host "Wrote $path"
}

# Crystal face: vertical bands (highlight | light | core | mid | shade | edge), slanted facet lines and
# a lighter top (tips).
function CrystalFace($pal, [bool]$cracks) {
    $b = NewBmp 16 16
    for ($y = 0; $y -lt 16; $y++) {
        for ($x = 0; $x -lt 16; $x++) {
            $shift = [int][Math]::Floor($y / 5)  # bands drift a little: facets
            $cx = $x - $shift + 1
            if ($cx -le 2) { $col = $pal.High }
            elseif ($cx -le 5) { $col = $pal.Light }
            elseif ($cx -le 9) { $col = $pal.Core }
            elseif ($cx -le 12) { $col = $pal.Mid }
            elseif ($cx -le 14) { $col = $pal.Shade }
            else { $col = $pal.Edge }
            if ($x -eq 15) { $col = $pal.Edge }
            if ($x -eq 0) { $col = $pal.High }
            if (($cx -eq 7 -or $cx -eq 8) -and ($y % 4) -eq 1) { $col = $pal.CoreHi }
            if ((($x + $y) % 7) -eq 0 -and $cx -gt 2 -and $cx -lt 13) { $col = $pal.Light }   # facet glints
            if ($y -le 2 -and $cx -gt 2) { $col = $(if ($y -eq 0) { $pal.High } else { $pal.Light }) }
            Px $b $x $y $col
        }
    }
    if ($cracks) {
        foreach ($p in @(@(3, 4), @(4, 5), @(4, 6), @(5, 7), @(11, 9), @(10, 10), @(10, 11), @(9, 12), @(6, 13), @(7, 14))) {
            Px $b $p[0] $p[1] $pal.Edge
        }
    }
    $b
}

Save (CrystalFace $ice $false) "block/mana_crystal.png"
Save (CrystalFace $dull $true) "block/depleted_mana_crystal.png"

# Rock: noisy stone with light chips and dark cracks.
$b = NewBmp 16 16
for ($y = 0; $y -lt 16; $y++) { for ($x = 0; $x -lt 16; $x++) { Px $b $x $y $rock } }
for ($i = 0; $i -lt 18; $i++) { Px $b $rng.Next(16) $rng.Next(16) $rockLight }
for ($i = 0; $i -lt 14; $i++) { Px $b $rng.Next(16) $rng.Next(16) $rockDark }
foreach ($p in @(@(2, 3), @(3, 4), @(4, 4), @(12, 9), @(13, 10), @(13, 11), @(6, 12), @(7, 12))) { Px $b $p[0] $p[1] $rockDark }
Save $b "block/mana_rock.png"

# ---------------------------------------------------------------- 2D icons

# Vertical tapered shard growing up from (cx, baseY).
function Shard($bmp, [double]$cx, [int]$baseY, [double]$halfW, [int]$h, [double]$lean, $pal) {
    for ($r = 0; $r -lt $h; $r++) {
        $y = $baseY - $r
        $t = $r / [double]$h
        $w = [Math]::Max($halfW * [Math]::Pow(1.0 - $t, 0.85), 0.5)
        $c = $cx + $lean * $t
        for ($x = [int][Math]::Floor($c - $w); $x -le [int][Math]::Ceiling($c + $w); $x++) {
            $rel = ($x + 0.5 - $c) / $w
            if ([Math]::Abs($rel) -gt 1.0) { continue }
            if ($rel -lt -0.45) { $col = $pal.High }
            elseif ($rel -lt 0.05) { $col = $pal.Light }
            elseif ($rel -lt 0.55) { $col = $pal.Mid }
            elseif ($rel -lt 0.85) { $col = $pal.Shade }
            else { $col = $pal.Edge }
            if ([Math]::Abs($rel - 0.1) -lt 0.3 -and $t -gt 0.08 -and $t -lt 0.8) {
                if (($r % 6) -lt 3) { $col = $pal.Core } elseif (($r % 6) -eq 3) { $col = $pal.CoreHi }
            }
            Px $bmp $x $y $col
        }
        if ($r -eq $h - 1) { Px $bmp ([int][Math]::Floor($c)) $y $pal.High }
    }
}

# Shard along any direction, from (x0,y0) to (x1,y1): diamond profile, widest at 35 % of the length.
function ShardLine($bmp, [double]$x0, [double]$y0, [double]$x1, [double]$y1, [double]$halfW, $pal) {
    $dx = $x1 - $x0; $dy = $y1 - $y0
    $len = [Math]::Sqrt($dx * $dx + $dy * $dy)
    $ux = $dx / $len; $uy = $dy / $len
    for ($y = 0; $y -lt $bmp.Height; $y++) {
        for ($x = 0; $x -lt $bmp.Width; $x++) {
            $px = $x + 0.5 - $x0; $py = $y + 0.5 - $y0
            $t = ($px * $ux + $py * $uy) / $len
            if ($t -lt 0 -or $t -gt 1) { continue }
            $d = $px * (-$uy) + $py * $ux
            if ($t -lt 0.35) { $w = $halfW * (0.45 + 0.55 * $t / 0.35) } else { $w = $halfW * (1.0 - ($t - 0.35) / 0.65) }
            $w = [Math]::Max($w, 0.45)
            $rel = $d / $w
            if ([Math]::Abs($rel) -gt 1.0) { continue }
            if ($rel -lt -0.5) { $col = $pal.High }
            elseif ($rel -lt 0.0) { $col = $pal.Light }
            elseif ($rel -lt 0.55) { $col = $pal.Mid }
            elseif ($rel -lt 0.85) { $col = $pal.Shade }
            else { $col = $pal.Edge }
            if ([Math]::Abs($rel - 0.1) -lt 0.3 -and $t -gt 0.15 -and $t -lt 0.75) { $col = $pal.Core }
            Px $bmp $x $y $col
        }
    }
}

function RockLump($bmp, [double]$cx, [double]$cy, [double]$rx, [double]$ry) {
    for ($y = [int][Math]::Floor($cy - $ry); $y -le [int][Math]::Ceiling($cy + $ry); $y++) {
        for ($x = [int][Math]::Floor($cx - $rx); $x -le [int][Math]::Ceiling($cx + $rx); $x++) {
            $nx = ($x + 0.5 - $cx) / $rx; $ny = ($y + 0.5 - $cy) / $ry
            $d = $nx * $nx + $ny * $ny
            if ($d -gt 1.0) { continue }
            if ($d -gt 0.75) { $col = $rockDark } elseif ($ny -lt -0.35 -and $nx -lt 0.2) { $col = $rockLight } else { $col = $rock }
            Px $bmp $x $y $col
        }
    }
}

# Inventory icon of the large crystal (its 3D model is two blocks tall, too big for a slot).
$b = NewBmp 16 16
Shard $b 3.8 14 1.4 7 -1.5 $ice
Shard $b 12.2 14 1.5 9 1.5 $ice
Shard $b 8.0 14 2.4 15 0.2 $ice
RockLump $b 3.0 14.4 2.6 1.6
RockLump $b 12.8 14.6 2.6 1.5
RockLump $b 7.8 15.2 2.0 1.0
Save $b "item/mana_crystal_large.png"

$b = NewBmp 16 16
ShardLine $b 3.0 13.5 13.0 2.5 3.0 $ice
ShardLine $b 2.5 14.0 6.0 9.5 1.2 $ice
Save $b "item/mana_shard.png"
