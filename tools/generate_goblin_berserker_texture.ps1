# Generates the Goblin Berserker texture (128x128) used by geo/entity/goblin_berserker.geo.json (also by the thrown
# axe, geo/entity/berserker_axe.geo.json), its glowmask (red eyes, drawn only while enraged) and the icon of the
# Bleeding effect (18x18, textures/mob_effect/bleeding.png).
# To regenerate only the glowmask without overwriting a retouched texture, pass -Output to a scratch path.
# Usage (from the project root):
#   powershell -ExecutionPolicy Bypass -File tools/generate_goblin_berserker_texture.ps1
# Based on goblin_berserker.webp (reference image in the Obsidian vault, Adjuntos/): green scarred skin, brown fur cape, spiked dark iron pauldrons,
# chainmail, a loincloth with a skull and bandages, white fur cuffs, iron boots, two axes and a spear with two
# skulls on the back. Retouch the result freely in Blockbench.

param(
    [string]$Output = "src/main/resources/assets/dungeonmanager/textures/entity/goblin_berserker.png",
    [string]$GlowOutput = "src/main/resources/assets/dungeonmanager/textures/entity/goblin_berserker_glowmask.png",
    [string]$IconOutput ="src/main/resources/assets/dungeonmanager/textures/mob_effect/bleeding.png"
)

Add-Type -AssemblyName System.Drawing

$bmp = New-Object System.Drawing.Bitmap 128, 128, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$rng = New-Object System.Random 1515

function C([string]$hex) { [System.Drawing.ColorTranslator]::FromHtml($hex) }

# Palettes (several shades -> subtle noise so it does not look flat)
$skin      = @((C '#6E9A3A'), (C '#699437'), (C '#73A03E'), (C '#668F35'))
$skinDark  = @((C '#557A2B'), (C '#517428'), (C '#59802E'))
$skinDeep  = @((C '#3B5A1D'), (C '#38561B'))
$skinLight = @((C '#86B24C'), (C '#80AC47'))
$scar      = C '#9C7A62'
$fur       = @((C '#5A3E2A'), (C '#523825'), (C '#634430'), (C '#4A3221'), (C '#6B4A33'))
$furDark   = @((C '#3A2718'), (C '#34231A'))
$furLight  = @((C '#7D5A3E'), (C '#86634A'))
$white     = @((C '#E8E4DA'), (C '#DCD7CB'), (C '#F0ECE4'))
$iron      = @((C '#4E5257'), (C '#484C51'), (C '#53575C'))
$ironDark  = @((C '#2E3135'), (C '#2A2D30'))
$ironLight = @((C '#7A7F85'), (C '#868B91'))
$mail      = @((C '#5F6368'), (C '#3C3F43'))
$leather   = @((C '#5A3A20'), (C '#56371E'), (C '#5E3D22'))
$leatherDk = @((C '#3E2715'), (C '#3A2413'))
$cloth     = @((C '#6E5A44'), (C '#665240'), (C '#74604A'))
$bandage   = @((C '#C9BCA0'), (C '#BFB294'), (C '#D2C6AB'))
$wood      = @((C '#6E4A2A'), (C '#694628'), (C '#734E2D'))
$woodDark  = @((C '#47301A'), (C '#432D18'))
$steel     = @((C '#8E949A'), (C '#868C92'), (C '#959BA1'))
$steelDark = @((C '#55595E'), (C '#4F5358'))
$edge      = C '#D4D8DC'
$bone      = @((C '#E4DCC4'), (C '#D9D0B6'), (C '#EDE6D2'))
$boneDark  = @((C '#A89E84'), (C '#9E947A'))
$hole      = C '#1E1712'
$eye       = C '#E8B020'
$pupil     = C '#1A1A1A'
$mouth     = C '#1E120D'
$earInner  = @((C '#A0704E'), (C '#986846'))
$blood     = C '#7A1010'

function Px([int]$x, [int]$y, $c) {
    if ($c -is [array]) { $c = $c[$rng.Next($c.Length)] }
    $bmp.SetPixel($x, $y, $c)
}

function Fill([int]$x, [int]$y, [int]$w, [int]$h, $c) {
    for ($i = 0; $i -lt $w; $i++) { for ($j = 0; $j -lt $h; $j++) { Px ($x + $i) ($y + $j) $c } }
}

function Clear([int]$x, [int]$y) { $bmp.SetPixel($x, $y, [System.Drawing.Color]::Transparent) }

# Paints a whole box-UV region: top, bottom and the four sides (right, front, left, back).
function Box([int]$u, [int]$v, [int]$w, [int]$h, [int]$d, $c) {
    Fill ($u + $d) $v $w $d $c
    Fill ($u + $d + $w) $v $w $d $c
    Fill $u ($v + $d) (2 * ($w + $d)) $h $c
}

# Chainmail: alternating light/dark rings on a dark base.
function Mail([int]$x, [int]$y, [int]$w, [int]$h) {
    for ($i = 0; $i -lt $w; $i++) {
        for ($j = 0; $j -lt $h; $j++) {
            if ((($i + $j) % 2) -eq 0) { Px ($x + $i) ($y + $j) $mail[0] } else { Px ($x + $i) ($y + $j) $ironDark }
        }
    }
}

# ---------------------------------------------------------------- head (uv 0,0  11x11x10)
Box 0 0 11 11 10 $skin
Fill 10 0 11 10 $skinDark                       # top of the head
foreach ($p in @(@(12,2), @(16,5), @(13,7), @(18,8), @(14,3))) { Px $p[0] $p[1] $skinDeep }   # warts
Fill 31 10 11 11 $skinDark                      # back of the head
Fill 0 10 42 1 $skinDeep                        # heavy brow line all around
$fx = 10; $fy = 10                              # front face origin (11x11)
Fill ($fx + 1) ($fy + 2) 4 1 $skinDeep          # angry brows, slanted
Fill ($fx + 6) ($fy + 2) 4 1 $skinDeep
Px ($fx + 4) ($fy + 3) $skinDeep; Px ($fx + 6) ($fy + 3) $skinDeep
Px ($fx + 2) ($fy + 4) $eye; Px ($fx + 3) ($fy + 4) $pupil    # small mean eyes
Px ($fx + 7) ($fy + 4) $pupil; Px ($fx + 8) ($fy + 4) $eye
Fill ($fx + 4) ($fy + 4) 3 3 $skinLight         # nose bridge
Fill ($fx + 2) ($fy + 7) 7 1 $mouth             # wide snarl
Px ($fx + 2) ($fy + 6) $bone; Px ($fx + 8) ($fy + 6) $bone    # upper fangs
Fill ($fx + 3) ($fy + 8) 5 1 $skinDeep
Fill ($fx + 1) ($fy + 10) 9 1 $skinDark         # jaw shadow
Px ($fx + 1) ($fy + 1) $scar; Px ($fx + 2) ($fy + 2) $scar; Px ($fx + 2) ($fy + 3) $scar; Px ($fx + 3) ($fy + 5) $scar   # scar over the right eye
Fill 0 18 42 3 $skinDark                        # neck shadow

# ---------------------------------------------------------------- nose (uv 110,0  3x4x3)
Box 110 0 3 4 3 $skinLight
Px 114 5 $skinDeep; Px 115 4 $skinDeep

# ---------------------------------------------------------------- tusks (uv 106,0  1x3x1)
Box 106 0 1 3 1 $bone

# ---------------------------------------------------------------- ears (uv 42,14 and 58,14  7x4x1)
foreach ($u in @(42, 58)) {
    Box $u 14 7 4 1 $skin
    Fill ($u + 1) 15 7 3 $earInner
    Px ($u + 7) 15 $skinDark
}
Px 46 16 $skinDeep; Px 47 15 $skinDeep          # notch in one ear

# ---------------------------------------------------------------- torso (uv 0,21  16x16x9)
# Side rows 30..45: iron breastplate on top, chainmail below.
Box 0 21 16 16 9 $iron
Fill 9 21 16 9 $fur                             # top (under the mantle)
Fill 25 21 16 9 $leatherDk                      # bottom
Mail 0 36 50 10                                 # chainmail all around (rows 36..45)
Fill 0 30 50 6 $iron                            # breastplate band (rows 30..35)
Fill 9 30 16 1 $ironLight                       # top rim (front)
Fill 9 35 16 1 $ironDark                        # bottom rim (front)
Fill 16 31 2 4 $ironDark                        # center ridge
foreach ($p in @(@(11,32), @(22,32), @(11,34), @(22,34))) { Px $p[0] $p[1] $ironLight }   # rivets
# Leather strap across the chest (front, diagonal)
for ($i = 0; $i -lt 8; $i++) { Px (9 + 2 * $i) (37 + $i % 9) $leather; Px (10 + 2 * $i) (37 + $i % 9) $leather }
Fill 34 30 16 16 $fur                           # back is covered by fur (cape hides most of it)

# ---------------------------------------------------------------- belt (uv 0,88  17x2x10)
Box 0 88 17 2 10 $leather
Fill 0 98 54 1 $leatherDk
Fill 16 98 3 2 $ironLight                       # buckle (front)
Px 17 98 $ironDark

# ---------------------------------------------------------------- chainmail skirt (uv 0,100  17x6x10)
Box 0 100 17 6 10 $iron
Mail 0 110 54 6
for ($i = 0; $i -lt 54; $i += 3) { Clear $i 115 }   # ragged hem

# ---------------------------------------------------------------- fur mantle (uv 50,21  20x5x12)
Box 50 21 20 5 12 $fur
for ($i = 0; $i -lt 60; $i++) { Px ($rng.Next(50, 114)) ($rng.Next(21, 38)) $furDark }
for ($i = 0; $i -lt 30; $i++) { Px ($rng.Next(50, 114)) ($rng.Next(21, 38)) $furLight }

# ---------------------------------------------------------------- cape (uv 0,46  18x18x2)
Box 0 46 18 18 2 $fur
for ($i = 0; $i -lt 80; $i++) { Px ($rng.Next(0, 40)) ($rng.Next(46, 66)) $furDark }
for ($i = 0; $i -lt 40; $i++) { Px ($rng.Next(0, 40)) ($rng.Next(46, 66)) $furLight }
for ($i = 0; $i -lt 40; $i++) {                 # ragged, torn hem
    if ($rng.Next(3) -eq 0) { Clear $i 65; Clear $i 64 } elseif ($rng.Next(2) -eq 0) { Clear $i 65 }
}

# ---------------------------------------------------------------- loincloth (uv 104,52  8x10x1)
Box 104 52 8 10 1 $cloth
for ($y = 53; $y -le 62; $y += 3) { Fill 104 $y 18 1 $bandage }   # bandage wraps
Px 107 60 $blood; Px 108 61 $blood              # old blood stain
foreach ($x in @(104, 107, 110, 113, 116, 119)) { Clear $x 62 }   # torn edge

# ---------------------------------------------------------------- skull on the loincloth (uv 104,46  4x4x2)
Box 104 46 4 4 2 $bone
Px 106 49 $hole; Px 108 49 $hole                # eye sockets (front: x 106..109, y 48..51)
Px 107 50 $boneDark
Fill 106 51 4 1 $boneDark                       # teeth line

# ---------------------------------------------------------------- pauldrons (uv 42,0 / 72,0  7x5x8)
foreach ($u in @(42, 72)) {
    Box $u 0 7 5 8 $iron
    Fill ($u + 8) 0 7 8 $ironLight              # top plate, polished
    Fill ($u + 9) 1 5 6 $iron
    Fill $u 12 30 1 $ironDark                   # bottom rim
    Fill $u 8 30 1 $ironLight                   # upper rim
    Px ($u + 3) 10 $ironLight; Px ($u + 11) 10 $ironLight; Px ($u + 19) 10 $ironLight; Px ($u + 26) 10 $ironLight   # rivets
}

# ---------------------------------------------------------------- spikes (uv 102,0  1x3x1)
Box 102 0 1 3 1 $ironLight
Px 103 0 $edge

# ---------------------------------------------------------------- arms (uv 40,46 / 60,46  5x15x5)
foreach ($u in @(40, 60)) {
    Box $u 46 5 15 5 $skin
    Fill ($u + 5) 52 5 5 $skinLight             # biceps (front)
    Fill $u 57 20 2 $bandage                    # wraps on the forearm
    Fill $u 59 20 1 $leatherDk
    Fill $u 63 20 3 $skinDark                   # hands
    Fill ($u + 10) 46 5 5 $skinDeep             # bottom of the hand
    Px ($u + 2) 53 $scar; Px ($u + 3) 54 $scar
}

# ---------------------------------------------------------------- white fur cuffs (uv 80,46  6x3x6)
Box 80 46 6 3 6 $white
for ($i = 0; $i -lt 10; $i++) { Px ($rng.Next(80, 104)) ($rng.Next(52, 55)) $boneDark }

# ---------------------------------------------------------------- legs (uv 0,66 / 24,66  6x15x6)
foreach ($u in @(0, 24)) {
    Box $u 66 6 15 6 $leatherDk                 # dark trousers
    Mail $u 72 24 4                             # chainmail at the thigh
    Fill $u 79 24 2 $iron                       # knee guard
    Fill ($u + 6) 78 6 1 $ironLight
    Fill $u 81 24 2 $skin                       # shin
    Fill $u 83 24 1 $bandage
    Fill ($u + 6) 66 6 6 $leatherDk             # top
}

# ---------------------------------------------------------------- iron boots (uv 48,66  7x5x8)
Box 48 66 7 5 8 $iron
Fill 48 74 30 1 $ironLight                      # top rim
Fill 48 78 30 1 $ironDark                       # sole edge
Fill 63 66 7 8 $ironDark                        # sole
Px 59 76 $ironLight; Px 61 76 $ironLight        # toe rivets

# ---------------------------------------------------------------- axe handles (uv 54,88  2x2x20)
Box 54 88 2 2 20 $wood
foreach ($x in @(54, 58, 62, 96)) { Px $x 108 $woodDark; Px $x 109 $woodDark }
Fill 72 108 4 2 $leather                        # grip wrap
Fill 92 108 4 2 $leather
Fill 74 88 2 20 $wood
Fill 74 104 2 4 $leather

# ---------------------------------------------------------------- axe blades (uv 98,88  1x9x7)
Box 98 88 1 9 7 $steel
foreach ($x in @(98, 106)) {                    # the two flat faces (7 wide, rows 95..103)
    Fill $x 95 7 9 $steel
    Fill ($x + 2) 97 3 5 $steelDark             # dark worn core
    Fill $x 95 1 9 $edge                        # sharp bright edge
    Px ($x + 4) 99 $blood; Px ($x + 5) 100 $blood
}
Fill 105 95 1 9 $edge                           # front edge
Fill 113 95 1 9 $steelDark                      # back edge

# ---------------------------------------------------------------- spear on the back: shaft (uv 122,88  1x34x1), head (uv 114,94  1x7x3)
Box 122 88 1 34 1 $wood
for ($y = 89; $y -lt 123; $y += 6) { Fill 122 $y 4 1 $woodDark }
Box 114 94 1 7 3 $steel
Fill 114 97 8 1 $edge

# ---------------------------------------------------------------- skulls on the spear (uv 98,104  5x5x5)
Box 98 104 5 5 5 $bone
foreach ($x in @(98, 103, 108, 113)) {          # a face on every side (rows 109..113)
    Px ($x + 1) 110 $hole; Px ($x + 3) 110 $hole
    Px ($x + 2) 111 $boneDark
    Fill ($x + 1) 112 3 1 $boneDark
    Px ($x + 2) 112 $hole
}
Px 104 105 $boneDark; Px 106 107 $boneDark      # cracks on top

$full = [System.IO.Path]::Combine((Get-Location).Path, $Output)
New-Item -ItemType Directory -Force -Path (Split-Path $full) | Out-Null
$bmp.Save($full, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
Write-Output "Saved $full"

# ---------------------------------------------------------------- glowmask: red eyes, only drawn while enraged
$glow = New-Object System.Drawing.Bitmap 128, 128, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$rage = C '#FF2A1A'; $rageCore = C '#FFB0A0'
foreach ($x in @(12, 13, 17, 18)) { $glow.SetPixel($x, 14, $rage) }   # both eyes, whole socket (front face row fy+4)
$glow.SetPixel(13, 14, $rageCore); $glow.SetPixel(17, 14, $rageCore)
$glowFull = [System.IO.Path]::Combine((Get-Location).Path, $GlowOutput)
$glow.Save($glowFull, [System.Drawing.Imaging.ImageFormat]::Png)
$glow.Dispose()
Write-Output "Saved $glowFull"

# ---------------------------------------------------------------- Bleeding effect icon (18x18): a blood drop
$icon = New-Object System.Drawing.Bitmap 18, 18, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$dropDark = C '#5A0808'; $dropMid = C '#A01818'; $dropLight = C '#E05050'
# Rows of the drop: [y, xStart, xEnd]
$rows = @(@(2,8,9), @(3,8,9), @(4,7,10), @(5,7,10), @(6,6,11), @(7,6,11), @(8,5,12), @(9,4,13), @(10,4,13),
          @(11,4,13), @(12,4,13), @(13,5,12), @(14,6,11), @(15,7,10))
foreach ($r in $rows) {
    for ($x = $r[1]; $x -le $r[2]; $x++) {
        $c = $dropMid
        if ($x -eq $r[1] -or $x -eq $r[2] -or $r[0] -eq 15) { $c = $dropDark }
        $icon.SetPixel($x, $r[0], $c)
    }
}
$icon.SetPixel(6, 10, $dropLight); $icon.SetPixel(6, 11, $dropLight); $icon.SetPixel(7, 9, $dropLight)
$iconFull = [System.IO.Path]::Combine((Get-Location).Path, $IconOutput)
New-Item -ItemType Directory -Force -Path (Split-Path $iconFull) | Out-Null
$icon.Save($iconFull, [System.Drawing.Imaging.ImageFormat]::Png)
$icon.Dispose()
Write-Output "Saved $iconFull"
