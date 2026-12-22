param(
  [string]$Path = 'snoop\popup-msg.txt',
  [int]$Seconds = 90
)
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing

$lines = @()
if (Test-Path -LiteralPath $Path) {
  $lines = Get-Content -LiteralPath $Path -Encoding UTF8
}
$title = 'MaMa snoop'
$msg = 'Please do the action now.'
if ($lines.Count -ge 1 -and $lines[0].Trim() -ne '') { $title = $lines[0] }
if ($lines.Count -ge 2) { $msg = ($lines[1..($lines.Count - 1)] -join "`r`n") }

$form = New-Object System.Windows.Forms.Form
$form.Text = $title
$form.Width = 700
$form.Height = 300
$form.StartPosition = 'CenterScreen'
$form.TopMost = $true
$form.BackColor = [System.Drawing.Color]::FromArgb(18, 22, 30)
$form.Font = New-Object System.Drawing.Font('Malgun Gothic', 15)

$label = New-Object System.Windows.Forms.Label
$label.Text = $msg
$label.Dock = 'Fill'
$label.TextAlign = 'MiddleCenter'
$label.ForeColor = [System.Drawing.Color]::White
$form.Controls.Add($label)

$timer = New-Object System.Windows.Forms.Timer
$timer.Interval = $Seconds * 1000
$timer.Add_Tick({ $timer.Stop(); $form.Close() })
$timer.Start()

[void]$form.ShowDialog()
