# Generates the textures of the hologram clock (block model models/block/hologram_clock.json, editable in
# Blockbench as "Java Block/Item"): a low dark-stone pedestal with a cyan mana lens on top.
#   textures/block/hologram_clock_side.png   16x16 sides of the pedestal: dark stone, a cyan rune line
#   textures/block/hologram_clock_top.png    16x16 top/bottom of the pedestal: dark stone with a cyan ring
#   textures/block/hologram_clock_lens.png   16x16 glowing cyan mana lens (same cyan as the mana crystals)
# Usage (from the project root):
#   powershell -ExecutionPolicy Bypass -File doc/tools/generate_hologram_clock_textures.ps1

param(
    [string]$Root = "src/main/resources/assets/dungeonmanager/textures"
)

Add-Type -AssemblyName System.Drawing

$rng = New-Object System.Random 1818
function C([string]$hex) {
    $c = [System.Drawing.ColorTranslator]::FromHtml($hex)
    [System.Drawing.Color]::FromArgb(255, $c.R, $c.G, $c.B)
}

$stone = @((C '#2E333B'), (C '#2A2F36'), (C '#33383F'), (C '#272B31'))
$stoneLight = @((C '#454B54'), (C '#40464F'))
$stoneDark = @((C '#1E2227'), (C '#21252A'))
$cyan = C '#6CEBFF'
$cyanHi = C '#CFFFFF'
$cyanDim = C '#3FA9C4'

function Px($bmp, [int]$x, [int]$y, $c) {
    if ($x -lt 0 -or $y -lt 0 -or $x -ge $bmp.Width -or $y -ge $bmp.Height) { return }
    if ($c -is [array]) { $c = $c[$rng.Next($c.Length)] }
    $bmp.SetPixel($x, $y, $c)
}

function NewBmp() {
    New-Object System.Drawing.Bitmap 16, 16, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
}

function Save($bmp, [string]$rel) {
    $path = Join-Path $Root $rel
    New-Item -ItemType Directory -Force (Split-Path $path) | Out-Null
    $bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    Write-Host "Wrote $path"
}

# Sides: the model maps rows 12-15 (bottom of the texture) on the 3 px tall pedestal sides; the whole texture
# is stone so any UV works. Light top edge, dark bottom edge and a cyan rune line in the middle row.
$side = NewBmp
for ($x = 0; $x -lt 16; $x++) {
    for ($y = 0; $y -lt 16; $y++) { Px $side $x $y $stone }
    Px $side $x 12 $stoneLight
    Px $side $x 15 $stoneDark
    if ($x % 4 -eq 1 -or $x % 4 -eq 2) { Px $side $x 13 $cyanDim } else { Px $side $x 13 $stone }
    if ($x % 8 -eq 1) { Px $side $x 14 $cyan }
}
Save $side "block/hologram_clock_side.png"

# Top: stone with a darker rim and a cyan ring around the lens (the lens covers the centre 4x4).
$top = NewBmp
for ($x = 0; $x -lt 16; $x++) {
    for ($y = 0; $y -lt 16; $y++) {
        Px $top $x $y $stone
        if ($x -le 2 -or $y -le 2 -or $x -ge 13 -or $y -ge 13) { Px $top $x $y $stoneDark }
        if ($x -eq 3 -or $y -eq 3) { if ($x -ge 3 -and $y -ge 3 -and $x -le 12 -and $y -le 12) { Px $top $x $y $stoneLight } }
        $dx = [Math]::Abs($x - 7.5); $dy = [Math]::Abs($y - 7.5)
        $d = [Math]::Max($dx, $dy)
        if ($d -ge 3 -and $d -lt 4) { Px $top $x $y $cyanDim }
        if ($d -ge 3 -and $d -lt 4 -and ($dx -lt 1 -or $dy -lt 1)) { Px $top $x $y $cyan }
    }
}
Save $top "block/hologram_clock_top.png"

# Lens: glowing cyan with a bright core and highlights.
$lens = NewBmp
for ($x = 0; $x -lt 16; $x++) {
    for ($y = 0; $y -lt 16; $y++) {
        $d = [Math]::Max([Math]::Abs($x - 7.5), [Math]::Abs($y - 7.5))
        if ($d -lt 3) { Px $lens $x $y $cyanHi } elseif ($d -lt 6) { Px $lens $x $y $cyan } else { Px $lens $x $y $cyanDim }
    }
}
Px $lens 3 3 $cyanHi; Px $lens 4 3 $cyanHi; Px $lens 3 4 $cyanHi
Save $lens "block/hologram_clock_lens.png"
