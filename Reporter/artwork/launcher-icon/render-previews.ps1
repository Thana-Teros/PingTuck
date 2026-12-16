Add-Type -AssemblyName System.Drawing
Add-Type -AssemblyName System.Windows.Forms
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$indigo = [System.Drawing.ColorTranslator]::FromHtml('#29234F')
$ivory = [System.Drawing.ColorTranslator]::FromHtml('#F6F0DD')
$lavender = [System.Drawing.ColorTranslator]::FromHtml('#B13FE4')
function Draw-Icon($g, [single]$x, [single]$y, [single]$size, [bool]$mono) {
  $state = $g.Save()
  $scale = $size / 108.0
  $g.Transform = [System.Drawing.Drawing2D.Matrix]::new($scale, 0, 0, $scale, $x, $y)
  $bg = [System.Drawing.SolidBrush]::new($indigo)
  $dial = [System.Drawing.SolidBrush]::new($(if ($mono) {[System.Drawing.Color]::White} else {$ivory}))
  $pinColor = $(if ($mono) {[System.Drawing.Color]::White} else {$lavender})
  $g.FillRectangle($bg, 0, 0, 108, 108)
  $g.FillEllipse($dial, 29, 31, 48, 48)
  $cutPen = [System.Drawing.Pen]::new($indigo, 3.7); $cutPen.StartCap = [System.Drawing.Drawing2D.LineCap]::Round; $cutPen.EndCap = [System.Drawing.Drawing2D.LineCap]::Round
  $g.DrawLine($cutPen, 53, 55, 44, 43); $g.DrawLine($cutPen, 53, 55, 53, 64)
    $gapPen = [System.Drawing.Pen]::new($indigo, 4.6); $gapPen.StartCap = [System.Drawing.Drawing2D.LineCap]::Round; $gapPen.EndCap = [System.Drawing.Drawing2D.LineCap]::Round
  $g.DrawLine($gapPen, 79, 39, 72.5, 43.3)
    $pinPen = [System.Drawing.Pen]::new($pinColor, 2.35); $pinPen.StartCap = [System.Drawing.Drawing2D.LineCap]::Round; $pinPen.EndCap = [System.Drawing.Drawing2D.LineCap]::Round
  $g.DrawLine($pinPen, 79, 39, 72.8, 43.2)
  $headPath = [System.Drawing.Drawing2D.GraphicsPath]::new(); $headPath.AddEllipse(75.85,32.85,8.5,7.5)
  $headMatrix = [System.Drawing.Drawing2D.Matrix]::new(); $headMatrix.RotateAt(-24, [System.Drawing.PointF]::new(80.1,36.6)); $headPath.Transform($headMatrix)
  $pinBrush = [System.Drawing.SolidBrush]::new($pinColor); $g.FillPath($pinBrush, $headPath)
  $headPath.Dispose(); $headMatrix.Dispose(); $pinBrush.Dispose(); $pinPen.Dispose(); $gapPen.Dispose(); $cutPen.Dispose(); $dial.Dispose(); $bg.Dispose()
  $g.Restore($state)
}
$hi = 3
$canvas = [System.Drawing.Bitmap]::new(1024*$hi,1024*$hi,[System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$g = [System.Drawing.Graphics]::FromImage($canvas); $g.SmoothingMode=[System.Drawing.Drawing2D.SmoothingMode]::AntiAlias; $g.PixelOffsetMode=[System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality; $g.Clear($indigo)
Draw-Icon $g 0 0 (1024*$hi) $false
$g.Dispose()
$out = [System.Drawing.Bitmap]::new(1024,1024,[System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$og = [System.Drawing.Graphics]::FromImage($out); $og.SmoothingMode=[System.Drawing.Drawing2D.SmoothingMode]::HighQuality; $og.InterpolationMode=[System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic; $og.DrawImage($canvas,0,0,1024,1024); $og.Dispose(); $canvas.Dispose()
$out.Save((Join-Path $root 'preview-couleur-1024.png'),[System.Drawing.Imaging.ImageFormat]::Png); $out.Dispose()
$board = [System.Drawing.Bitmap]::new(1000,340,[System.Drawing.Imaging.PixelFormat]::Format32bppArgb); $b=[System.Drawing.Graphics]::FromImage($board); $b.SmoothingMode=[System.Drawing.Drawing2D.SmoothingMode]::AntiAlias; $b.Clear([System.Drawing.Color]::FromArgb(242,243,246))
$fontTitle=[System.Drawing.Font]::new('Segoe UI',18,[System.Drawing.FontStyle]::Bold); $font=[System.Drawing.Font]::new('Segoe UI',12); $fontNote=[System.Drawing.Font]::new('Segoe UI',13)
$ink=[System.Drawing.SolidBrush]::new($indigo); $fmt=[System.Drawing.StringFormat]::new(); $fmt.Alignment=[System.Drawing.StringAlignment]::Center
$b.DrawString('PingTuck · aperçu des masques à 48 px',$fontTitle,$ink,[System.Drawing.RectangleF]::new(0,12,1000,32),$fmt)
$labels=@('Rond · couleur','Rond · monochrome','Carré arrondi · couleur','Carré arrondi · monochrome'); $centers=@(130,365,625,870)
for($j=0;$j -lt 4;$j++){ $b.DrawString($labels[$j],$font,$ink,[System.Drawing.RectangleF]::new($centers[$j]-115,52,230,22),$fmt) }
$rects=@([System.Drawing.Rectangle]::new(106,80,48,48),[System.Drawing.Rectangle]::new(341,80,48,48),[System.Drawing.Rectangle]::new(601,80,48,48),[System.Drawing.Rectangle]::new(846,80,48,48))
for($j=0;$j -lt 4;$j++){ $st=$b.Save(); if($j -lt 2){$clip=[System.Drawing.Drawing2D.GraphicsPath]::new(); $clip.AddEllipse($rects[$j])}else{$clip=[System.Drawing.Drawing2D.GraphicsPath]::new(); $r=$rects[$j]; $d=22; $clip.AddArc($r.X,$r.Y,$d,$d,180,90); $clip.AddArc($r.Right-$d,$r.Y,$d,$d,270,90); $clip.AddArc($r.Right-$d,$r.Bottom-$d,$d,$d,0,90); $clip.AddArc($r.X,$r.Bottom-$d,$d,$d,90,90); $clip.CloseFigure()}; $b.SetClip($clip); Draw-Icon $b $rects[$j].X $rects[$j].Y 48 ($j % 2 -eq 1); $b.Restore($st); $clip.Dispose() }
$b.DrawString('Aiguilles évidées : deux temps restent distincts, avec la punaise libre près du bord.',$fontNote,$ink,[System.Drawing.RectangleF]::new(30,165,940,24),$fmt)
$b.DrawString('La fente transparente sépare la punaise du cadran en couleur comme en monochrome.',$fontNote,$ink,[System.Drawing.RectangleF]::new(30,190,940,24),$fmt)
$b.Dispose(); $board.Save((Join-Path $root 'preview-masques-48.png'),[System.Drawing.Imaging.ImageFormat]::Png); $board.Dispose(); $fontTitle.Dispose(); $font.Dispose(); $fontNote.Dispose(); $ink.Dispose(); $fmt.Dispose()
