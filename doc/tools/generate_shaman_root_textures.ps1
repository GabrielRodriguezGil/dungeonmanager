# Generates the textures of the goblin shaman's roots:
#   textures/entity/shaman_root.png           32x32, bark for geo/entity/shaman_root.geo.json
#   textures/entity/shaman_root_glowmask.png  glowing mint tips and thorns (GeckoLib AutoGlowingGeoLayer)
#   textures/mob_effect/rooted.png            18x18 icon of the "Rooted" effect
# Usage (from the project root):
#   powershell -ExecutionPolicy Bypass -File doc/tools/generate_shaman_root_textures.ps1

param(
    [string]$Root = "src/main/resources/assets/dungeonmanager/textures"
)

Add-Type -AssemblyName System.Drawing

$rng = New-Object System.Random 77
function C([string]$hex) { [System.Drawing.ColorTranslator]::FromHtml($hex) }

$bark      = @((C '#5A3B22'), (C '#553720'), (C '#603F25'), (C '#4F341E'))
$barkDark  = @((C '#3A2514'), (C '#352212'))
$barkLight = @((C '#7A5634'), (C '#734F30'))
$moss      = @((C '#4E6B2E'), (C '#47622A'))
$mint      = @((C '#8CF5D2'), (C '#84EDCA'))
$mintCore  = C '#D8FFF1'

function Px($bmp, [int]$x, [int]$y, $c) {
    if ($c -is [array]) { $c = $c[$rng.Next($c.Length)] }
    $bmp.SetPixel($x, $y, $c)
}
function Fill($bmp, [int]$x, [int]$y, [int]$w, [int]$h, $c) {
    for ($i = 0; $i -lt $w; $i++) { for ($j = 0; $j -lt $h; $j++) { Px $bmp ($x + $i) ($y + $j) $c } }
}
function Box($bmp, [int]$u, [int]$v, [int]$w, [int]$h, [int]$d, $c) {
    Fill $bmp ($u + $d) $v $w $d $c
    Fill $bmp ($u + $d + $w) $v $w $d $c
    Fill $bmp $u ($v + $d) (2 * ($w + $d)) $h $c
}
function Grain($bmp, [int]$u, [int]$v, [int]$w, [int]$h) {
    # vertical bark grooves
    for ($x = $u; $x -lt $u + $w; $x++) {
        if ($rng.Next(3) -eq 0) { for ($y = $v; $y -lt $v + $h; $y++) { if ($rng.Next(4) -ne 0) { Px $bmp $x $y $barkDark } } }
        elseif ($rng.Next(4) -eq 0) { for ($y = $v; $y -lt $v + $h; $y++) { if ($rng.Next(3) -eq 0) { Px $bmp $x $y $barkLight } } }
    }
}
function New-Bmp([int]$w, [int]$h) {
    return New-Object System.Drawing.Bitmap $w, $h, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
}
function Save($bmp, [string]$path) {
    $full = Join-Path (Get-Location) $path
    New-Item -ItemType Directory -Force -Path (Split-Path $full) | Out-Null
    $bmp.Save($full, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    Write-Output "Saved $full"
}

# ---------------------------------------------------------------- root texture (32x32)
$tex = New-Bmp 32 32
$glow = New-Bmp 32 32
Box $tex 0 0 3 9 3 $bark                 # base segment (uv 0,0  3x9x3)
Grain $tex 0 3 12 9
Fill $tex 0 9 12 1 $moss                 # moss where it comes out of the ground (y = 0)
Fill $tex 0 11 12 1 $barkDark
Box $tex 12 0 2 6 2 $bark                # middle segment (uv 12,0  2x6x2)
Grain $tex 12 2 8 6
Box $tex 20 0 1 5 1 $bark                # tip (uv 20,0  1x5x1): bark turning into glowing mint
Fill $tex 20 1 4 2 $mint
Px $tex 21 0 $mintCore
Fill $tex 20 3 4 1 $barkLight
Box $tex 24 0 1 1 1 $mint                # thorns (uv 24,0  1x1x1)
Box $tex 0 12 6 3 6 $bark                # stump (uv 0,12  6x3x6)
Grain $tex 0 18 24 3
Fill $tex 6 12 6 6 $barkDark             # top of the stump: rings
Fill $tex 7 13 4 4 $barkLight
Fill $tex 8 14 2 2 $barkDark
Px $tex 3 19 $mint; Px $tex 15 20 $mint  # magic veins

Box $glow 20 0 1 5 1 ([System.Drawing.Color]::Transparent)
Fill $glow 20 1 4 2 $mint
Px $glow 21 0 $mintCore
Box $glow 24 0 1 1 1 $mint
Px $glow 3 19 $mint; Px $glow 15 20 $mint
Save $tex "$Root/entity/shaman_root.png"
Save $glow "$Root/entity/shaman_root_glowmask.png"

# ---------------------------------------------------------------- effect icon (18x18): roots coiling around a foot
$icon = New-Bmp 18 18
$g = [System.Drawing.Graphics]::FromImage($icon)
$g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::None
$outline = New-Object System.Drawing.Pen (C '#1E140A'), 3
$barkPen = New-Object System.Drawing.Pen (C '#6B4628'), 1.6
$mintPen = New-Object System.Drawing.Pen (C '#8CF5D2'), 1
$curves = @(
    @(@(3, 17), @(4, 11), @(9, 9), @(13, 5)),
    @(@(14, 17), @(13, 12), @(7, 10), @(5, 4)),
    @(@(9, 17), @(10, 13), @(9, 8), @(9, 2))
)
foreach ($pen in @($outline, $barkPen)) {
    foreach ($c in $curves) {
        $pts = $c | ForEach-Object { New-Object System.Drawing.PointF ([float]$_[0]), ([float]$_[1]) }
        $g.DrawCurve($pen, [System.Drawing.PointF[]]$pts)
    }
}
foreach ($c in $curves) {
    $tip = $c[3]
    $g.DrawLine($mintPen, [float]$tip[0], [float]$tip[1], [float]$tip[0], [float]($tip[1] + 1))
}
$g.Dispose()
Save $icon "$Root/mob_effect/rooted.png"
