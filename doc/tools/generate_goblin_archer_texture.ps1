# Generates the goblin archer texture (64x64) used by geo/entity/goblin_archer.geo.json.
# Usage (from the project root):
#   powershell -ExecutionPolicy Bypass -File doc/tools/generate_goblin_archer_texture.ps1
# Same skin and UV layout as the goblin (generate_goblin_texture.ps1) plus a hood, a quiver and a bow.
# Transparent pixels are see-through in game (open front of the hood). Retouch the result freely.

param(
    [string]$Output = "src/main/resources/assets/dungeonmanager/textures/entity/goblin_archer.png"
)

Add-Type -AssemblyName System.Drawing

$bmp = New-Object System.Drawing.Bitmap 64, 64, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$rng = New-Object System.Random 1337

function C([string]$hex) { [System.Drawing.ColorTranslator]::FromHtml($hex) }

# Palettes (several shades -> subtle noise so it does not look flat)
$skin      = @((C '#5E9A3C'), (C '#5A9439'), (C '#62A040'), (C '#578F37'))
$skinDark  = @((C '#4A7C2E'), (C '#467629'), (C '#4E8231'))
$skinDeep  = @((C '#36602A'), (C '#335B27'))
$skinLight = @((C '#6FB04A'), (C '#6AA946'))
$brown     = @((C '#7A4F2A'), (C '#734A27'), (C '#80542D'))
$brownDark = @((C '#4E3018'), (C '#4A2D16'))
$gold      = C '#D9B13B'
$eye       = C '#F2D23C'
$pupil     = C '#1A1A1A'
$mouth     = C '#2A1A14'
$tooth     = C '#EDE6D0'
$earInner  = @((C '#B07A5A'), (C '#A8724F'))

function Px([int]$x, [int]$y, $c) {
    if ($c -is [array]) { $c = $c[$rng.Next($c.Length)] }
    $bmp.SetPixel($x, $y, $c)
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
Fill ($fx + 1) ($fy + 2) 2 1 $skinDeep          # brows
Fill ($fx + 5) ($fy + 2) 2 1 $skinDeep
Px ($fx + 1) ($fy + 3) $eye;  Px ($fx + 2) ($fy + 3) $pupil   # eyes
Px ($fx + 5) ($fy + 3) $pupil; Px ($fx + 6) ($fy + 3) $eye
Fill ($fx + 3) ($fy + 3) 2 2 $skinLight         # cheeks/nose bridge
Fill ($fx + 2) ($fy + 5) 4 1 $mouth             # mouth
Px ($fx + 2) ($fy + 5) $tooth; Px ($fx + 5) ($fy + 5) $tooth  # fangs
Fill ($fx + 1) ($fy + 6) 6 1 $skinDark          # chin shadow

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

# ---------------------------------------------------------------- body (uv 0,16  6x6x4)
# Sides are rows 20..25 (h=6): skin on top, belt on row 22, loincloth below.
Box 0 16 6 6 4 $skin
Fill 4 20 6 2 $skinLight                        # chest highlight (front)
Fill 0 22 20 1 $brownDark                       # belt (all sides)
Px 6 22 $gold; Px 7 22 $gold                    # buckle (front)
Fill 0 23 20 3 $brown                           # loincloth
Fill 6 24 2 2 $brownDark                        # fold in front
Fill 10 16 6 4 $brown                           # bottom face

# ---------------------------------------------------------------- arms (uv 24,16 / 32,16  2x8x2)
foreach ($u in @(24, 32)) {
    Box $u 16 2 8 2 $skin
    Fill $u 21 8 2 $brown                       # leather bracer (sides rows)
    Fill $u 21 8 1 $brownDark
    Fill $u 24 8 2 $skinDark                    # hands
    Fill ($u + 4) 16 2 2 $skinDark              # bottom of the hand
}

# ---------------------------------------------------------------- archer extras
$hood      = @((C '#2F4A24'), (C '#2C4621'), (C '#334F27'))
$hoodDark  = @((C '#22371A'), (C '#1F3318'))
$leather   = @((C '#6B4426'), (C '#664024'), (C '#704829'))
$wood      = @((C '#8A5F33'), (C '#855B30'), (C '#906437'))
$woodDark  = C '#5C3D1E'
$string    = C '#E6E0CC'
$feather   = @((C '#E8E8E8'), (C '#D6D6D6'))
$featherRed = C '#A83232'

# Leather vest over the chest and the back (body sides rows 20..21, above the belt)
Fill 4 20 6 2 $leather
Fill 14 20 6 2 $leather
Px 6 21 $brownDark; Px 7 21 $brownDark          # laces

# Hood (uv 0,34  9x6x8): bottom face left transparent, front open in the middle so the face shows.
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

# Quiver (uv 40,40  3x7x2) and arrow fletchings (uv 50,40  1x2x1)
Box 40 40 3 7 2 $leather
Fill 40 43 10 1 $brownDark                      # top band
Fill 40 48 10 1 $brownDark                      # bottom band
Fill 42 40 3 2 $brownDark                       # open top (dark inside)
Box 50 40 1 2 1 $feather
Fill 50 42 4 1 $featherRed

# Bow: grip (uv 40,26  1x2x2), limbs (uv 46,26  1x2x1), tips (uv 50,26  1x1x1), string (uv 54,26  1x7x0)
Box 40 26 1 2 2 $brownDark
Box 46 26 1 2 1 $wood
Box 50 26 1 1 1 $woodDark
Fill 54 26 2 7 $string

# ---------------------------------------------------------------- legs (uv 0,26 / 12,26  3x5x3)
foreach ($u in @(0, 12)) {
    Box $u 26 3 5 3 $skin
    Fill $u 29 12 1 $brown                      # loincloth hanging over the thigh
    Fill $u 33 12 1 $skinDeep                   # feet
    Fill ($u + 6) 26 3 3 $skinDeep              # sole
}

$full = Join-Path (Get-Location) $Output
New-Item -ItemType Directory -Force -Path (Split-Path $full) | Out-Null
$bmp.Save($full, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
Write-Output "Saved $full"
