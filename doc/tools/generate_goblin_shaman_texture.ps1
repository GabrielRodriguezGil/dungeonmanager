# Generates the goblin shaman texture (64x64) used by geo/entity/goblin_shaman.geo.json, and its glow mask
# (goblin_shaman_glowmask.png: only the staff gem and the eyes, drawn full-bright by GeckoLib's AutoGlowingGeoLayer).
# Usage (from the project root):
#   powershell -ExecutionPolicy Bypass -File doc/tools/generate_goblin_shaman_texture.ps1
# Same skin and UV layout as the goblin archer (generate_goblin_archer_texture.ps1) without the bow and quiver, plus
# an olive hood, a dark scarf over the mouth, bandages, a leather shoulder pad, a skull, a pouch, gold earrings and a
# bandaged wooden staff with a spiked stone head and a mint gem. Retouch the result freely in Blockbench.

param(
    [string]$Output = "src/main/resources/assets/dungeonmanager/textures/entity/goblin_shaman.png",
    [string]$GlowOutput = "src/main/resources/assets/dungeonmanager/textures/entity/goblin_shaman_glowmask.png"
)

Add-Type -AssemblyName System.Drawing

$bmp = New-Object System.Drawing.Bitmap 64, 64, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$glowBmp = New-Object System.Drawing.Bitmap 64, 64, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$rng = New-Object System.Random 2026

function C([string]$hex) { [System.Drawing.ColorTranslator]::FromHtml($hex) }

# Palettes (several shades -> subtle noise so it does not look flat)
$skin      = @((C '#5E9A3C'), (C '#5A9439'), (C '#62A040'), (C '#578F37'))
$skinDark  = @((C '#4A7C2E'), (C '#467629'), (C '#4E8231'))
$skinDeep  = @((C '#36602A'), (C '#335B27'))
$skinLight = @((C '#6FB04A'), (C '#6AA946'))
$brown     = @((C '#7A4F2A'), (C '#734A27'), (C '#80542D'))
$brownDark = @((C '#4E3018'), (C '#4A2D16'))
$gold      = C '#D9B13B'
$goldDark  = C '#A9832A'
$eye       = C '#F2A830'
$pupil     = C '#1A1A1A'
$earInner  = @((C '#B07A5A'), (C '#A8724F'))
$hood      = @((C '#5F6E3E'), (C '#5A6939'), (C '#647443'))
$hoodDark  = @((C '#45512C'), (C '#414C29'))
$scarf     = @((C '#3A3552'), (C '#36314D'), (C '#3E3957'))
$scarfDark = @((C '#2A263D'), (C '#27233A'))
$cloth     = @((C '#D8D1B5'), (C '#D2CBAE'), (C '#DDD6BB'))
$clothDark = @((C '#B5AD8E'), (C '#AEA686'))
$stain     = C '#8A4A2E'
$boot      = @((C '#4F4058'), (C '#4A3B53'), (C '#54455D'))
$bootDark  = @((C '#382D40'), (C '#35293C'))
$wood      = @((C '#6E4A2C'), (C '#694629'), (C '#734E2F'))
$woodDark  = @((C '#4D321C'), (C '#48301A'))
$stone     = @((C '#A8A28A'), (C '#A29C84'), (C '#AEA890'))
$stoneDark = @((C '#7E7966'), (C '#78735F'))
$bone      = @((C '#E3DDC6'), (C '#DCD6BE'))
$boneDark  = C '#3A3328'
$gemCore   = C '#D8FFF1'
$gem       = @((C '#8CF5D2'), (C '#84EDCA'))
$gemDark   = C '#3FB08E'

$target = $bmp
function Px([int]$x, [int]$y, $c) {
    if ($c -is [array]) { $c = $c[$rng.Next($c.Length)] }
    $target.SetPixel($x, $y, $c)
}

function Fill([int]$x, [int]$y, [int]$w, [int]$h, $c) {
    for ($i = 0; $i -lt $w; $i++) { for ($j = 0; $j -lt $h; $j++) { Px ($x + $i) ($y + $j) $c } }
}

# Paints a whole box-UV region: top, bottom and the four sides.
function Box([int]$u, [int]$v, [int]$w, [int]$h, [int]$d, $c) {
    Fill ($u + $d) $v $w $d $c            # top
    Fill ($u + $d + $w) $v $w $d $c       # bottom
    Fill $u ($v + $d) (2 * ($w + $d)) $h $c  # sides (right, front, left, back)
}

# ---------------------------------------------------------------- head (uv 0,0  8x7x7)
Box 0 0 8 7 7 $skin
Fill 7 0 8 7 $skinDark                          # top of the head, darker
foreach ($p in @(@(9,2), @(12,4), @(10,5))) { Px $p[0] $p[1] $skinDeep }   # warts on top
Fill 22 7 8 7 $skinDark                         # back of the head
Fill 0 7 30 1 $skinDark                         # brow line all around
$fx = 7; $fy = 7                                # front face origin
Fill ($fx + 1) ($fy + 2) 2 1 $skinDeep          # heavy, frowning brows
Fill ($fx + 5) ($fy + 2) 2 1 $skinDeep
Px ($fx + 3) ($fy + 2) $skinDeep; Px ($fx + 4) ($fy + 2) $skinDeep
Px ($fx + 1) ($fy + 3) $eye;  Px ($fx + 2) ($fy + 3) $pupil   # amber eyes
Px ($fx + 5) ($fy + 3) $pupil; Px ($fx + 6) ($fy + 3) $eye
Fill ($fx + 1) ($fy + 4) 2 1 $skinDeep          # bags under the eyes
Fill ($fx + 5) ($fy + 4) 2 1 $skinDeep
Fill ($fx + 3) ($fy + 3) 2 2 $skinLight         # nose bridge
Fill ($fx + 1) ($fy + 5) 6 2 $skinDark          # lower face (under the scarf)

# ---------------------------------------------------------------- nose (uv 30,0  2x3x2)
Box 30 0 2 3 2 $skinLight
Px 33 3 $skinDeep                               # wart on the tip

# ---------------------------------------------------------------- ears (uv 40,0 and 40,4  4x2x1)
Box 40 0 4 2 1 $skin
Fill 41 1 4 2 $earInner
Px 44 1 $skinDark
Box 40 4 4 2 1 $skin
Fill 41 5 4 2 $earInner
Px 41 5 $skinDark
Px 47 1 $skinDeep; Px 42 6 $skinDeep             # nicks in the ears

# ---------------------------------------------------------------- body (uv 0,16  6x6x4)
# Sides are rows 20..25 (top to bottom): bandaged tunic, belt on row 22, ragged loincloth below.
Box 0 16 6 6 4 $cloth
Fill 4 16 6 4 $skinDark                         # top (neck)
Fill 0 20 20 2 $cloth
Fill 0 22 20 1 $brownDark                       # belt (all sides)
Px 6 22 $gold; Px 7 22 $gold                    # buckle (front)
Fill 0 23 20 3 $cloth                           # loincloth
Fill 0 25 20 1 $clothDark                       # ragged hem
foreach ($x in @(1, 5, 8, 12, 17)) { Px $x 25 ([System.Drawing.Color]::Transparent) }
Px 7 24 $stain; Px 8 23 $stain                  # brown marks on the front cloth
# Leather strap across the chest (front) and the back
Px 4 20 $brown; Px 5 20 $brown; Px 6 21 $brown; Px 7 21 $brown; Px 8 20 $brown; Px 9 20 $brown
Fill 14 20 6 1 $brown
Fill 10 16 6 4 $clothDark                       # bottom face

# ---------------------------------------------------------------- arms (uv 24,16 / 32,16  2x8x2)
foreach ($u in @(24, 32)) {
    Box $u 16 2 8 2 $skin
    Fill $u 18 8 1 $cloth                       # sleeve at the shoulder
    for ($r = 19; $r -le 22; $r++) {            # bandage wraps
        if ($r % 2 -eq 1) { Fill $u $r 8 1 $cloth } else { Fill $u $r 8 1 $clothDark }
    }
    Fill $u 24 8 2 $skinDark                    # hands
    Fill ($u + 4) 16 2 2 $skinDark              # bottom of the hand
}
Fill 32 21 8 3 $brown                           # big leather gauntlet on the left arm
Fill 32 21 8 1 $brownDark
Px 34 22 $gold

# ---------------------------------------------------------------- legs (uv 0,26 / 12,26  3x5x3)
foreach ($u in @(0, 12)) {
    Box $u 26 3 5 3 $skin
    Fill $u 29 12 1 $cloth                      # loincloth over the thigh
    Fill $u 30 12 1 $clothDark                  # bandage
    Fill $u 31 12 2 $boot                       # wrapped boots
    Fill $u 33 12 1 $bootDark
    Fill ($u + 3) 33 3 1 $skinDeep              # toes poking out (front)
    Fill ($u + 6) 26 3 3 $bootDark              # sole
}

# ---------------------------------------------------------------- hood (uv 0,34  9x6x8)
# Bottom face left transparent, front open in the middle so the face shows.
Fill 8 34 9 8 $hood                             # top
Fill 0 42 8 6 $hood                             # right side
Fill 17 42 8 6 $hood                            # left side
Fill 25 42 9 6 $hood                            # back
Fill 0 47 8 1 $hoodDark                         # hem (sides and back, not the open front)
Fill 17 47 17 1 $hoodDark
Fill 8 42 9 2 $hoodDark                         # brim over the forehead
Fill 8 44 1 4 $hoodDark                         # front edges
Fill 16 44 1 4 $hoodDark
Box 34 34 3 3 1 $hood                           # hanging point (uv 34,34  3x3x1)
Fill 34 37 8 1 $hoodDark

# ---------------------------------------------------------------- scarf (uv 0,48  9x3x8)
Box 0 48 9 3 8 $scarf
Fill 0 58 34 1 $scarfDark                       # lower edge
Fill 17 48 9 8 $scarfDark                       # bottom face
Px 11 56 $scarfDark; Px 14 57 $scarfDark        # folds on the front

# ---------------------------------------------------------------- shoulder pad (uv 40,40  3x2x3)
Box 40 40 3 2 3 $brown
Fill 40 44 12 1 $brownDark
Px 44 41 $gold                                  # rivet on top

# ---------------------------------------------------------------- skull (uv 42,26  2x2x2)
Box 42 26 2 2 2 $bone
Px 44 28 $boneDark; Px 45 28 $boneDark          # eye sockets (front, top row)
Px 44 29 $bone; Px 45 29 (C '#C9C2A8')          # jaw

# ---------------------------------------------------------------- pouch (uv 50,26  3x2x1)
Box 50 26 3 2 1 $brown
Fill 51 27 3 1 $brownDark                       # flap
Px 52 28 (C '#9A9A9A')                          # button

# ---------------------------------------------------------------- earrings (uv 60,26  1x1x1)
Box 60 26 1 1 1 $gold
Px 60 27 $goldDark

# ---------------------------------------------------------------- staff shaft (uv 60,0  1x24x1)
Box 60 0 1 24 1 $wood
for ($r = 1; $r -le 24; $r++) {                 # darker grain
    if ($rng.Next(4) -eq 0) { Px (60 + $rng.Next(4)) $r $woodDark }
}
foreach ($r in @(2, 3, 4, 6, 7, 19, 20, 21, 22)) { Fill 60 $r 4 1 $cloth }   # bandage wraps (top, grip)
foreach ($r in @(5, 21)) { Fill 60 $r 4 1 $clothDark }

# ---------------------------------------------------------------- hanging cloth (uv 56,16  2x5x0)
Fill 56 16 4 5 $cloth
Fill 56 19 4 1 $clothDark
Px 57 20 ([System.Drawing.Color]::Transparent); Px 59 20 ([System.Drawing.Color]::Transparent)

# ---------------------------------------------------------------- staff head (uv 40,8  4x4x4) and spikes (uv 56,8)
Box 40 8 4 4 4 $stone
for ($i = 0; $i -lt 10; $i++) { Px (40 + $rng.Next(16)) (12 + $rng.Next(4)) $stoneDark }   # cracks
Fill 40 15 16 1 $stoneDark                      # shadow at the bottom
Box 56 8 1 1 1 (C '#C4BEA6')

# ---------------------------------------------------------------- gem (uv 56,12  2x2x1)
Box 56 12 2 2 1 $gem
Px 57 13 $gemCore; Px 58 14 $gemDark            # front face: bright spot and dark rim
Px 57 14 $gem; Px 58 13 $gem

# ---------------------------------------------------------------- glow mask: gem and eyes only
$target = $glowBmp
Box 56 12 2 2 1 $gem
Px 57 13 $gemCore; Px 58 14 $gemDark
Px ($fx + 1) ($fy + 3) $eye
Px ($fx + 6) ($fy + 3) $eye

foreach ($pair in @(@($bmp, $Output), @($glowBmp, $GlowOutput))) {
    $full = Join-Path (Get-Location) $pair[1]
    New-Item -ItemType Directory -Force -Path (Split-Path $full) | Out-Null
    $pair[0].Save($full, [System.Drawing.Imaging.ImageFormat]::Png)
    $pair[0].Dispose()
    Write-Output "Saved $full"
}
