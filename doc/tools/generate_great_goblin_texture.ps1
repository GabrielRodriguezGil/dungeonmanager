# Generates the Great Goblin texture (128x128) used by geo/entity/great_goblin.geo.json.
# Usage (from the project root):
#   powershell -ExecutionPolicy Bypass -File doc/tools/generate_great_goblin_texture.ps1
# Same style as the goblin (generate_goblin_texture.ps1): darker, scarred skin, tusks, leather shoulder pads,
# a belt with a skull buckle and a spiked wooden club. Retouch the result freely in Blockbench.

param(
    [string]$Output = "src/main/resources/assets/dungeonmanager/textures/entity/great_goblin.png"
)

Add-Type -AssemblyName System.Drawing

$bmp = New-Object System.Drawing.Bitmap 128, 128, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$rng = New-Object System.Random 4242

function C([string]$hex) { [System.Drawing.ColorTranslator]::FromHtml($hex) }

# Palettes (several shades -> subtle noise so it does not look flat)
$skin      = @((C '#4C7A30'), (C '#48742D'), (C '#507F33'), (C '#46702B'))
$skinDark  = @((C '#3A6025'), (C '#375A22'), (C '#3D6427'))
$skinDeep  = @((C '#284519'), (C '#264117'))
$skinLight = @((C '#5C9040'), (C '#58893C'))
$scar      = C '#8C6A58'
$brown     = @((C '#6B4426'), (C '#664024'), (C '#704829'))
$brownDark = @((C '#45291A'), (C '#40261A'))
$leather   = @((C '#5A3A20'), (C '#56371E'), (C '#5E3D22'))
$metal     = @((C '#8A8F94'), (C '#7F8489'))
$wood      = @((C '#7A5530'), (C '#75512D'), (C '#805933'))
$woodDark  = @((C '#4E3419'), (C '#4A3117'))
$bone      = @((C '#E4DCC4'), (C '#D9D0B6'))
$eye       = C '#F28C28'
$pupil     = C '#1A1A1A'
$mouth     = C '#1E120D'
$earInner  = @((C '#9C6A4C'), (C '#946345'))

function Px([int]$x, [int]$y, $c) {
    if ($c -is [array]) { $c = $c[$rng.Next($c.Length)] }
    $bmp.SetPixel($x, $y, $c)
}

function Fill([int]$x, [int]$y, [int]$w, [int]$h, $c) {
    for ($i = 0; $i -lt $w; $i++) { for ($j = 0; $j -lt $h; $j++) { Px ($x + $i) ($y + $j) $c } }
}

# Paints a whole box-UV region: top, bottom and the four sides (right, front, left, back).
function Box([int]$u, [int]$v, [int]$w, [int]$h, [int]$d, $c) {
    Fill ($u + $d) $v $w $d $c
    Fill ($u + $d + $w) $v $w $d $c
    Fill $u ($v + $d) (2 * ($w + $d)) $h $c
}

# ---------------------------------------------------------------- head (uv 0,0  10x9x9)
Box 0 0 10 9 9 $skin
Fill 9 0 10 9 $skinDark                         # top of the head
foreach ($p in @(@(11,2), @(15,4), @(12,6), @(17,7))) { Px $p[0] $p[1] $skinDeep }   # warts
Fill 28 9 10 9 $skinDark                        # back of the head
Fill 0 9 38 1 $skinDeep                         # heavy brow line all around
$fx = 9; $fy = 9                                # front face origin (10x9)
Fill ($fx + 1) ($fy + 2) 3 1 $skinDeep          # angry brows
Fill ($fx + 6) ($fy + 2) 3 1 $skinDeep
Px ($fx + 3) ($fy + 2) $skinDeep; Px ($fx + 6) ($fy + 2) $skinDeep
Px ($fx + 2) ($fy + 3) $eye; Px ($fx + 3) ($fy + 3) $pupil    # eyes
Px ($fx + 6) ($fy + 3) $pupil; Px ($fx + 7) ($fy + 3) $eye
Fill ($fx + 4) ($fy + 3) 2 2 $skinLight         # nose bridge
Fill ($fx + 2) ($fy + 6) 6 1 $mouth             # wide mouth
Fill ($fx + 3) ($fy + 7) 4 1 $skinDeep
Fill ($fx + 1) ($fy + 8) 8 1 $skinDark          # jaw shadow
Px ($fx + 7) ($fy + 1) $scar; Px ($fx + 8) ($fy + 2) $scar; Px ($fx + 8) ($fy + 4) $scar   # scar over the left eye

# ---------------------------------------------------------------- nose (uv 40,0  3x4x3)
Box 40 0 3 4 3 $skinLight
Px 44 5 $skinDeep

# ---------------------------------------------------------------- tusks (uv 54,0 and 54,4  1x2x1)
Box 54 0 1 2 1 $bone
Box 54 4 1 2 1 $bone

# ---------------------------------------------------------------- ears (uv 60,0 and 60,5  6x3x1)
Box 60 0 6 3 1 $skin
Fill 61 1 6 3 $earInner
Px 66 1 $skinDark; Px 63 2 $skinDeep            # notch
Box 60 5 6 3 1 $skin
Fill 61 6 6 3 $earInner
Px 61 6 $skinDark

# ---------------------------------------------------------------- body (uv 0,20  12x12x7)
# Side rows are 27..38 (h=12): chest on top, belt at rows 33..34, loincloth below.
Box 0 20 12 12 7 $skin
Fill 7 27 12 4 $skinLight                       # chest (front: x 7..18)
Fill 12 28 1 3 $skinDark                        # chest split
Fill 9 31 8 2 $skinDark                         # belly shadow
Fill 0 33 38 2 $brownDark                       # belt (all sides)
Fill 12 33 2 2 $bone                            # skull buckle (front)
Px 12 33 $mouth; Px 13 33 $mouth
Fill 0 35 38 4 $brown                           # loincloth
Fill 11 36 4 3 $brownDark                       # fold in front
Fill 19 20 12 7 $brown                          # bottom face
Fill 26 27 12 6 $skinDark                       # back
Fill 29 28 1 4 $scar; Px 30 29 $scar; Px 31 30 $scar   # old scars on the back
Px 3 28 $scar; Px 4 29 $scar                    # scar on the right side
# Leather strap across the chest (front, diagonal) and the back
for ($i = 0; $i -lt 6; $i++) { Px (7 + 2 * $i) (27 + $i) $leather; Px (8 + 2 * $i) (27 + $i) $leather }
for ($i = 0; $i -lt 6; $i++) { Px (26 + 2 * $i) (32 - $i) $leather; Px (27 + 2 * $i) (32 - $i) $leather }

# ---------------------------------------------------------------- arms (uv 40,20 / 58,20  4x14x4)
foreach ($u in @(40, 58)) {
    Box $u 20 4 14 4 $skin
    Fill ($u + 4) 24 4 6 $skinLight             # biceps (front)
    Fill $u 33 16 3 $leather                    # bracer
    Fill $u 33 16 1 $brownDark
    Fill $u 35 16 1 $metal
    Fill $u 36 16 2 $skinDark                   # hands
    Fill ($u + 8) 20 4 4 $skinDark              # bottom of the hand
}

# ---------------------------------------------------------------- shoulder pads (uv 76,20 / 76,32  5x4x6)
foreach ($v in @(20, 32)) {
    Box 76 $v 5 4 6 $leather
    Fill 82 $v 5 6 $brown                       # top
    Fill 76 ($v + 9) 22 1 $brownDark            # bottom edge
    Px 84 ($v + 2) $metal; Px 84 ($v + 4) $metal  # rivets
    Px 79 ($v + 7) $metal; Px 90 ($v + 7) $metal
}

# ---------------------------------------------------------------- legs (uv 0,42 / 22,42  5x12x5)
foreach ($u in @(0, 22)) {
    Box $u 42 5 12 5 $skin
    Fill $u 47 20 3 $brown                      # loincloth over the thigh
    Fill $u 50 20 1 $brownDark
    Fill $u 55 20 4 $leather                    # wrappings
    Fill $u 56 20 1 $brownDark
    Fill $u 58 20 1 $skinDeep                   # feet
    Fill ($u + 10) 42 5 5 $skinDeep             # sole
}

# ---------------------------------------------------------------- club: handle (uv 44,42  2x2x10), head (uv 70,44  4x4x7)
Box 44 42 2 2 10 $wood
Fill 44 52 24 2 $woodDark                       # grip wrapping (sides)
Fill 54 52 2 2 $leather
Box 70 44 4 4 7 $wood
Fill 70 51 22 4 $wood
foreach ($p in @(@(72,52), @(75,53), @(78,52), @(81,54), @(84,52), @(87,53), @(89,52))) { Px $p[0] $p[1] $metal }   # studs
Fill 77 44 4 7 $woodDark                        # top (end grain)
Fill 81 44 4 7 $woodDark

$full = Join-Path (Get-Location) $Output
New-Item -ItemType Directory -Force -Path (Split-Path $full) | Out-Null
$bmp.Save($full, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
Write-Output "Saved $full"
