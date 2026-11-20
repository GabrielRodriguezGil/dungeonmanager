# Generates the Great Goblin Miner texture (128x128) used by geo/entity/great_goblin_miner.geo.json.
# Usage (from the project root):
#   powershell -ExecutionPolicy Bypass -File doc/tools/generate_great_goblin_miner_texture.ps1
# Same style as the other goblins: muscular bright-green skin, mining helmet with a red lamp, gas mask with ribbed
# tubes, leather harness, belt with a golden buckle, torn purple trousers, bare feet and two steel drills.
# Retouch the result freely in Blockbench.

param(
    [string]$Output = "src/main/resources/assets/dungeonmanager/textures/entity/great_goblin_miner.png"
)

Add-Type -AssemblyName System.Drawing

$bmp = New-Object System.Drawing.Bitmap 128, 128, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$rng = New-Object System.Random 7171

function C([string]$hex) { [System.Drawing.ColorTranslator]::FromHtml($hex) }

# Palettes (several shades -> subtle noise so it does not look flat)
$skin       = @((C '#5A9A34'), (C '#56942F'), (C '#5EA036'), (C '#538E2E'))
$skinDark   = @((C '#3F7424'), (C '#3B6E21'), (C '#427826'))
$skinDeep   = @((C '#2A5218'), (C '#284D16'))
$skinLight  = @((C '#78BC48'), (C '#72B443'))
$metal      = @((C '#4A4D52'), (C '#46494E'), (C '#4E5156'))
$metalLight = @((C '#7A7F86'), (C '#747980'))
$metalDark  = @((C '#2C2E32'), (C '#292B2F'))
$steel      = @((C '#5C6168'), (C '#575C63'))
$steelLight = @((C '#9EA4AC'), (C '#959BA3'))
$lampRed    = C '#D42A22'
$lampLight  = C '#FF8A70'
$eyeGlow    = C '#C8F25A'
$leather    = @((C '#4A3020'), (C '#452C1D'), (C '#4E3322'))
$brown      = @((C '#6B4426'), (C '#664024'))
$gold       = C '#D9A93A'
$goldDark   = C '#9C7424'
$purple     = @((C '#6A3E9A'), (C '#653A94'), (C '#6E42A0'))
$purpleDark = @((C '#4A2A70'), (C '#46286A'))
$earInner   = @((C '#9C6A4C'), (C '#946345'))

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

# Fills a rectangle with alternating stripes (ribbed tubes, drill spirals).
function Stripes([int]$x, [int]$y, [int]$w, [int]$h, $a, $b, [int]$period) {
    for ($i = 0; $i -lt $w; $i++) {
        for ($j = 0; $j -lt $h; $j++) {
            if ((($i + $j) % $period) -eq 0) { Px ($x + $i) ($y + $j) $b } else { Px ($x + $i) ($y + $j) $a }
        }
    }
}

# ---------------------------------------------------------------- head (uv 0,0  9x8x8)
Box 0 0 9 8 8 $skin
$fx = 8; $fy = 8                                # front face origin (9x8); rows 8..10 sit under the helmet rim
Fill $fx ($fy + 2) 9 1 $skinDeep                # heavy brow
Fill ($fx + 1) ($fy + 3) 3 2 $metalDark         # goggle rims
Fill ($fx + 5) ($fy + 3) 3 2 $metalDark
Px ($fx + 2) ($fy + 3) $eyeGlow; Px ($fx + 2) ($fy + 4) $eyeGlow   # glowing eyes
Px ($fx + 6) ($fy + 3) $eyeGlow; Px ($fx + 6) ($fy + 4) $eyeGlow
Fill ($fx + 4) ($fy + 3) 1 2 $skinDark          # nose bridge
Fill $fx ($fy + 5) 9 3 $skinDark                # jaw (mostly behind the mask)
Fill 25 8 9 8 $skinDark                         # back of the head

# ---------------------------------------------------------------- helmet (uv 36,0  10x4x9)
Box 36 0 10 4 9 $metal
Fill 45 0 10 9 $metalLight                      # top (dome highlight)
Fill 47 2 6 5 $metal
Fill 36 9 38 1 $metalLight                      # upper band
Fill 36 12 38 1 $metalDark                      # rim
foreach ($x in @(38, 42, 49, 51, 58, 62, 67, 71)) { Px $x 11 $metalLight }   # rivets

# ---------------------------------------------------------------- lamp (uv 76,0  3x3x2)
Box 76 0 3 3 2 $metalDark
Fill 78 2 3 3 $lampRed                          # front lens
Px 78 2 $lampLight
Fill 78 0 3 2 $metal

# ---------------------------------------------------------------- mask (uv 88,0  4x4x3)
Box 88 0 4 4 3 $metal
Fill 91 3 4 4 $metalLight                       # front
Fill 92 4 2 2 $metalDark                        # filter
Px 92 4 $metal

# ---------------------------------------------------------------- tubes (2x2x8 at 104,0 / 104,10; 2x7x2 at 76,6 / 86,8)
Stripes 104 0 20 10 $metalDark $metalLight 2
Stripes 104 10 20 10 $metalDark $metalLight 2
Stripes 76 6 8 9 $metalDark $metalLight 2
Stripes 86 8 8 9 $metalDark $metalLight 2

# ---------------------------------------------------------------- ears (uv 36,14 / 48,14  5x3x1)
Box 36 14 5 3 1 $skin
Fill 37 15 5 3 $earInner
Box 48 14 5 3 1 $skin
Fill 49 15 5 3 $earInner
Px 39 16 $skinDeep                              # notch

# ---------------------------------------------------------------- body (uv 0,22  14x13x8)
# Side rows are 30..42 (h=13): chest on top, belt at rows 37..38, trousers below.
Box 0 22 14 13 8 $skin
Fill 9 30 5 3 $skinLight                        # pecs (front: x 8..21)
Fill 16 30 5 3 $skinLight
Fill 14 30 2 6 $skinDark                        # chest split
Fill 11 33 8 1 $skinDark                        # under the pecs
foreach ($r in @(34, 35, 36)) { Px 12 $r $skinDark; Px 17 $r $skinDark }   # abs
Fill 30 30 14 7 $skinDark                       # back
Fill 36 30 2 7 $skinDeep                        # spine
# Harness: two straps over the shoulders, down the chest and the back, with a metal ring in front.
Fill 10 30 2 7 $leather; Fill 18 30 2 7 $leather
Fill 33 30 2 7 $leather; Fill 39 30 2 7 $leather
Fill 10 22 2 8 $leather; Fill 18 22 2 8 $leather   # over the shoulders (top face)
Px 14 31 $metalLight; Px 15 31 $metalLight
Fill 0 37 44 2 $brown                           # belt (all sides)
Fill 0 37 44 1 $leather
Fill 14 37 3 2 $gold                            # buckle (front)
Px 15 38 $goldDark
Fill 0 39 44 4 $purple                          # top of the trousers
Fill 10 40 2 2 $skin                            # torn patch
Fill 33 40 2 1 $purpleDark
Fill 22 22 14 8 $purple                         # bottom face

# ---------------------------------------------------------------- arms (uv 48,22 / 68,22  5x15x5)
foreach ($u in @(48, 68)) {
    Box $u 22 5 15 5 $skin
    Fill ($u + 5) 28 5 4 $skinLight             # biceps (front)
    Fill $u 33 20 3 $skinDark                   # forearm shading
    Fill $u 37 20 1 $metal                      # wristband
    Fill $u 38 20 4 $skinDeep                   # fists
    Fill ($u + 10) 22 5 5 $skinDeep             # bottom of the fist
}

# ---------------------------------------------------------------- shoulders (uv 88,22 / 88,34  6x5x6)
foreach ($v in @(22, 34)) {
    Box 88 $v 6 5 6 $skinLight
    Fill 88 ($v + 9) 24 2 $skin                 # lower half
    Fill 94 ($v + 1) 2 4 $leather               # harness strap over the shoulder (top)
}

# ---------------------------------------------------------------- legs (uv 0,46 / 24,46  6x12x6)
foreach ($u in @(0, 24)) {
    Box $u 46 6 12 6 $purple
    Fill $u 52 24 1 $purpleDark                 # waist shadow
    Fill $u 60 24 1 $purpleDark                 # ragged hem
    Fill $u 61 24 3 $skin                       # bare feet
    Fill $u 63 24 1 $skinDark
    Fill ($u + 12) 46 6 6 $skinDark             # soles
    Fill ($u + 6) 54 2 2 $skin                  # torn patches showing skin
    Fill ($u + 15) 56 2 2 $skin
    Px ($u + 8) 58 $purpleDark; Px ($u + 20) 53 $purpleDark
}

# ---------------------------------------------------------------- drills (rows 66 and 76)
foreach ($v in @(66, 76)) {
    Box 0 $v 4 4 4 $metalDark                   # collar (4x4x4)
    Fill 0 ($v + 4) 16 1 $metalLight
    Stripes 16 $v 14 7 $steel $steelLight 3     # body (3x3x4)
    Stripes 30 $v 10 5 $steel $steelLight 3     # tip (2x2x3)
    Box 40 $v 1 1 2 $steelLight                 # point (1x1x2)
}

$full = Join-Path (Get-Location) $Output
New-Item -ItemType Directory -Force -Path (Split-Path $full) | Out-Null
$bmp.Save($full, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
Write-Output "Saved $full"
