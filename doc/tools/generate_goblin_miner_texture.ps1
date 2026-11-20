# Generates the goblin miner texture (64x64) used by geo/entity/goblin_miner.geo.json.
# Usage (from the project root):
#   powershell -ExecutionPolicy Bypass -File doc/tools/generate_goblin_miner_texture.ps1
# Same skin, head and arms as the goblin (generate_goblin_texture.ps1), dressed as a poor miner: patched trousers,
# leather suspenders, big boots and a pickaxe. Retouch the result freely in Blockbench.

param(
    [string]$Output = "src/main/resources/assets/dungeonmanager/textures/entity/goblin_miner.png"
)

Add-Type -AssemblyName System.Drawing

$bmp = New-Object System.Drawing.Bitmap 64, 64, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$rng = New-Object System.Random 2024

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

# ---------------------------------------------------------------- miner palettes
$cloth     = @((C '#6E6252'), (C '#685C4D'), (C '#736756'))   # worn trousers
$clothDark = @((C '#4F463A'), (C '#4B4237'))
$patch     = @((C '#8C7A55'), (C '#85744F'))
$leather   = @((C '#5A3A20'), (C '#56371E'))
$boot      = @((C '#3A2A1E'), (C '#36271C'), (C '#3E2D20'))
$bootSole  = C '#1F1712'
$wood      = @((C '#8A5F33'), (C '#855B30'), (C '#906437'))
$woodDark  = C '#5C3D1E'
$iron      = @((C '#8E949B'), (C '#868C93'), (C '#959BA2'))
$ironDark  = C '#5E636A'
$ironEdge  = C '#C9CED4'
$dirt      = @((C '#3B4A27'), (C '#40502A'))

# ---------------------------------------------------------------- body (uv 0,16  6x6x4)
# Sides are rows 20..25 (h=6): bare chest on top, waistband on row 22, trousers below. Front is x 4..9.
Box 0 16 6 6 4 $skin
Fill 4 20 6 2 $skinLight                        # chest highlight (front)
Px 5 21 $dirt; Px 18 20 $dirt                   # dirt stains
Fill 0 22 20 1 $clothDark                       # waistband (all sides)
Fill 0 23 20 3 $cloth                           # trousers
Fill 8 24 2 2 $patch                            # patch on the front
Fill 10 16 6 4 $cloth                           # bottom face
Fill 5 20 1 3 $leather; Fill 8 20 1 3 $leather  # suspenders (front)
Px 5 22 $iron; Px 8 22 $iron                    # buttons
Fill 15 20 1 3 $leather; Fill 18 20 1 3 $leather  # suspenders (back)
Fill 5 16 1 4 $leather; Fill 8 16 1 4 $leather    # over the shoulders (top face)

# ---------------------------------------------------------------- arms (uv 24,16 / 32,16  2x8x2)
foreach ($u in @(24, 32)) {
    Box $u 16 2 8 2 $skin
    Px ($u + 1) 20 $dirt; Px ($u + 5) 22 $dirt  # dirt
    Fill $u 24 8 2 $skinDark                    # hands
    Fill ($u + 4) 16 2 2 $skinDark              # bottom of the hand
}

# ---------------------------------------------------------------- pickaxe: handle (uv 40,16  1x1x8), head (uv 40,26  1x7x1)
Box 40 16 1 1 8 $wood
Fill 48 16 1 3 $woodDark                        # worn grip (top face, near the hand end)
Fill 54 24 4 1 $woodDark                        # grip (sides)
Box 40 26 1 7 1 $iron
Fill 40 27 4 1 $ironDark                        # top tip
Fill 40 33 4 1 $ironDark                        # bottom tip
Px 41 26 $ironEdge; Px 42 26 $ironEdge          # tips catch the light
Fill 40 30 4 1 $ironDark                        # where it meets the handle

# ---------------------------------------------------------------- legs (uv 0,26 / 12,26  3x5x3): trousers
foreach ($u in @(0, 12)) {
    Box $u 26 3 5 3 $cloth
    Fill $u 33 12 1 $clothDark                  # frayed hem
    Px ($u + 4) 30 $patch; Px ($u + 5) 30 $patch; Px ($u + 4) 31 $patch   # knee patch
    Px ($u + 1) 32 $clothDark; Px ($u + 10) 31 $clothDark                  # tears
}

# ---------------------------------------------------------------- boots (uv 0,34 / 16,34  4x2x4)
foreach ($u in @(0, 16)) {
    Box $u 34 4 2 4 $boot
    Fill $u 39 16 1 $bootSole                   # sole (bottom row of the sides)
    Fill ($u + 8) 34 4 4 $bootSole              # bottom face
    Px ($u + 5) 38 $leather; Px ($u + 6) 38 $leather   # laces (front)
}

$full = Join-Path (Get-Location) $Output
New-Item -ItemType Directory -Force -Path (Split-Path $full) | Out-Null
$bmp.Save($full, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
Write-Output "Saved $full"
