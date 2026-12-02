Add-Type -AssemblyName System.Drawing
$root = Split-Path -Parent $PSScriptRoot
$output = Join-Path $root "app\assets"
New-Item -ItemType Directory -Force -Path $output | Out-Null

function New-PedroflixIcon([int]$size, [string]$path) {
    $bitmap = New-Object System.Drawing.Bitmap $size, $size
    $graphics = [System.Drawing.Graphics]::FromImage($bitmap)
    $graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $graphics.Clear([System.Drawing.Color]::FromArgb(5, 5, 5))
    $fontSize = [single]($size * 0.72)
    $font = New-Object System.Drawing.Font "Arial Black", $fontSize, ([System.Drawing.FontStyle]::Bold), ([System.Drawing.GraphicsUnit]::Pixel)
    $brush = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(229, 9, 20))
    $format = New-Object System.Drawing.StringFormat
    $format.Alignment = [System.Drawing.StringAlignment]::Center
    $format.LineAlignment = [System.Drawing.StringAlignment]::Center
    $rect = [System.Drawing.RectangleF]::new([single]0, -[single]($size * 0.03), [single]$size, [single]$size)
    $graphics.DrawString("P", $font, $brush, $rect, $format)
    $bitmap.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $format.Dispose(); $brush.Dispose(); $font.Dispose(); $graphics.Dispose(); $bitmap.Dispose()
}

New-PedroflixIcon 80 (Join-Path $output "icon.png")
New-PedroflixIcon 130 (Join-Path $output "large-icon.png")

$splash = New-Object System.Drawing.Bitmap 1920, 1080
$g = [System.Drawing.Graphics]::FromImage($splash)
$g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
$g.Clear([System.Drawing.Color]::Black)
$pFont = New-Object System.Drawing.Font "Arial Black", 250, ([System.Drawing.FontStyle]::Bold), ([System.Drawing.GraphicsUnit]::Pixel)
$wordFont = New-Object System.Drawing.Font "Arial Black", 92, ([System.Drawing.FontStyle]::Bold), ([System.Drawing.GraphicsUnit]::Pixel)
$red = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(229, 9, 20))
$white = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::White)
$g.DrawString("P", $pFont, $red, 500, 350)
$g.DrawString("PEDROFLIX", $wordFont, $white, 760, 455)
$splash.Save((Join-Path $output "splash.png"), [System.Drawing.Imaging.ImageFormat]::Png)
$white.Dispose(); $red.Dispose(); $wordFont.Dispose(); $pFont.Dispose(); $g.Dispose(); $splash.Dispose()
Write-Host "Assets webOS gerados em $output"
