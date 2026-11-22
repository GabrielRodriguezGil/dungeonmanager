# Generates the two layers of the goblin shaman's magic circle (256x256, transparent background):
#   textures/effect/shaman_circle_outer.png  outer rings with a band of runes and tick marks
#   textures/effect/shaman_circle_inner.png  hexagram, inner rings and a smaller band of runes
# Both layers are drawn on the same quad by ShamanCircleRenderer and spin in opposite directions.
# Usage (from the project root):
#   powershell -ExecutionPolicy Bypass -File doc/tools/generate_shaman_circle_textures.ps1
# Every line is drawn twice: a wide translucent stroke (glow) and a thin bright one (core).
# -Palette fire draws the goblin pyromancer's orange circles instead (pyromancer_circle_outer/inner.png):
#   powershell -ExecutionPolicy Bypass -File doc/tools/generate_shaman_circle_textures.ps1 -Palette fire

param(
    [string]$OutputDir = "src/main/resources/assets/dungeonmanager/textures/effect",
    [ValidateSet("mint", "fire")] [string]$Palette = "mint"
)

Add-Type -AssemblyName System.Drawing

$size = 256
$c = $size / 2
if ($Palette -eq "fire") {
    $prefix = "pyromancer_circle"
    $glow = [System.Drawing.Color]::FromArgb(100, 0xFF, 0x5A, 0x10)
    $core = [System.Drawing.Color]::FromArgb(255, 0xFF, 0xE6, 0x9A)
    $mid  = [System.Drawing.Color]::FromArgb(230, 0xFF, 0x9A, 0x2E)
} else {
    $prefix = "shaman_circle"
    $glow = [System.Drawing.Color]::FromArgb(90, 0x3F, 0xE0, 0xB0)
    $core = [System.Drawing.Color]::FromArgb(255, 0xC8, 0xFF, 0xEC)
    $mid  = [System.Drawing.Color]::FromArgb(230, 0x7F, 0xF5, 0xCF)
}

function New-Canvas {
    $bmp = New-Object System.Drawing.Bitmap $size, $size, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.Clear([System.Drawing.Color]::Transparent)
    return @($bmp, $g)
}

function Pens([float]$width) {
    $p1 = New-Object System.Drawing.Pen $glow, ($width * 3.0)
    $p2 = New-Object System.Drawing.Pen $core, $width
    foreach ($p in @($p1, $p2)) {
        $p.StartCap = [System.Drawing.Drawing2D.LineCap]::Round
        $p.EndCap = [System.Drawing.Drawing2D.LineCap]::Round
        $p.LineJoin = [System.Drawing.Drawing2D.LineJoin]::Round
    }
    return @($p1, $p2)
}

function Ring($g, [float]$r, [float]$width) {
    foreach ($p in (Pens $width)) { $g.DrawEllipse($p, $c - $r, $c - $r, 2 * $r, 2 * $r) }
}

function Line($g, [float]$x1, [float]$y1, [float]$x2, [float]$y2, [float]$width) {
    foreach ($p in (Pens $width)) { $g.DrawLine($p, $x1, $y1, $x2, $y2) }
}

function Polar([float]$r, [float]$deg) {
    $a = $deg * [Math]::PI / 180.0
    return @(($c + $r * [Math]::Sin($a)), ($c - $r * [Math]::Cos($a)))
}

# A rune: 2-4 strokes between the points of a 3x3 grid, drawn upright at (0, -r) after rotating the canvas.
function Rune($g, $rng, [float]$r, [float]$deg, [float]$cell, [float]$width) {
    $state = $g.Save()
    $g.TranslateTransform($c, $c)
    $g.RotateTransform($deg)
    $strokes = $rng.Next(2, 5)
    for ($i = 0; $i -lt $strokes; $i++) {
        $a = @($rng.Next(0, 3), $rng.Next(0, 3))
        $b = @($rng.Next(0, 3), $rng.Next(0, 3))
        if ($a[0] -eq $b[0] -and $a[1] -eq $b[1]) { $b[1] = ($b[1] + 1) % 3 }
        $x1 = ($a[0] - 1) * $cell; $y1 = -$r + ($a[1] - 1) * $cell
        $x2 = ($b[0] - 1) * $cell; $y2 = -$r + ($b[1] - 1) * $cell
        foreach ($p in (Pens $width)) { $g.DrawLine($p, [float]$x1, [float]$y1, [float]$x2, [float]$y2) }
    }
    if ($rng.Next(0, 3) -eq 0) {
        $dot = New-Object System.Drawing.SolidBrush $core
        $g.FillEllipse($dot, -1.5, (-$r + $cell * 1.2), 3, 3)
    }
    $g.Restore($state)
}

New-Item -ItemType Directory -Force $OutputDir | Out-Null
$rng = New-Object System.Random 4242

# ---------- Outer layer ----------
$bmp, $g = New-Canvas
Ring $g 117 2.2
Ring $g 111 1.2
Ring $g 93 1.6
Ring $g 88 1.0
# Band of runes between the two pairs of rings.
$runes = 24
for ($i = 0; $i -lt $runes; $i++) {
    Rune $g $rng 102 ($i * 360.0 / $runes) 4.2 1.3
}
# Tick marks on the outermost ring and 6 small node circles.
for ($i = 0; $i -lt 72; $i++) {
    $len = if ($i % 6 -eq 0) { 6 } else { 3 }
    $p1 = Polar 117 ($i * 5)
    $p2 = Polar (117 + $len) ($i * 5)
    Line $g $p1[0] $p1[1] $p2[0] $p2[1] 0.9
}
for ($i = 0; $i -lt 6; $i++) {
    $p = Polar 117 ($i * 60 + 30)
    foreach ($pen in (Pens 1.4)) { $g.DrawEllipse($pen, $p[0] - 5, $p[1] - 5, 10, 10) }
}
$bmp.Save((Join-Path $OutputDir "$prefix`_outer.png"), [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $bmp.Dispose()

# ---------- Inner layer ----------
$bmp, $g = New-Canvas
# Hexagram (two triangles) inscribed in r = 84.
for ($t = 0; $t -lt 2; $t++) {
    for ($i = 0; $i -lt 3; $i++) {
        $p1 = Polar 84 ($t * 60 + $i * 120)
        $p2 = Polar 84 ($t * 60 + ($i + 1) * 120)
        Line $g $p1[0] $p1[1] $p2[0] $p2[1] 1.6
    }
}
Ring $g 84 1.4
Ring $g 48 1.4
Ring $g 26 1.8
# Small runes between the inner rings, and a dotted ring near the centre.
for ($i = 0; $i -lt 12; $i++) {
    Rune $g $rng 37 ($i * 30 + 15) 3.0 1.1
}
$dot = New-Object System.Drawing.SolidBrush $mid
for ($i = 0; $i -lt 16; $i++) {
    $p = Polar 18 ($i * 22.5)
    $g.FillEllipse($dot, $p[0] - 1.5, $p[1] - 1.5, 3, 3)
}
# Spokes from the inner ring to the hexagram corners.
for ($i = 0; $i -lt 6; $i++) {
    $p1 = Polar 48 ($i * 60)
    $p2 = Polar 84 ($i * 60)
    Line $g $p1[0] $p1[1] $p2[0] $p2[1] 0.9
}
$bmp.Save((Join-Path $OutputDir "$prefix`_inner.png"), [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $bmp.Dispose()

Write-Host "Written $prefix`_outer.png and $prefix`_inner.png to $OutputDir"
