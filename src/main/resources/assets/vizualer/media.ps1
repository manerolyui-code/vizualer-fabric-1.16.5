# Vizualer: reads "now playing" from Windows media sessions (Spotify, Yandex Music, browsers...)
# Prints lines:  S|app|status|b64title|b64artist|posSec|durSec|lastUpdatedUnixMs   and  E  after each pass
$ErrorActionPreference = 'SilentlyContinue'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Add-Type -AssemblyName System.Runtime.WindowsRuntime

$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
})[0]

function Await($op, $type) {
    $m = $asTaskGeneric.MakeGenericMethod($type)
    $t = $m.Invoke($null, @($op))
    $null = $t.Wait(4000)
    return $t.Result
}

function B64($s) {
    if ($null -eq $s) { $s = '' }
    return [Convert]::ToBase64String([System.Text.Encoding]::UTF8.GetBytes([string]$s))
}

$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType = WindowsRuntime]
$mgrType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]
$propType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties]
$mgr = $null

while ($true) {
    $count = 0
    try {
        if ($null -eq $mgr) { $mgr = Await ($mgrType::RequestAsync()) $mgrType }
        if ($null -ne $mgr) {
            foreach ($s in $mgr.GetSessions()) {
                try {
                    $props = Await ($s.TryGetMediaPropertiesAsync()) $propType
                    $info = $s.GetPlaybackInfo()
                    $tl = $s.GetTimelineProperties()
                    $status = [int]$info.PlaybackStatus
                    $pos = [int]$tl.Position.TotalSeconds
                    $dur = [int]($tl.EndTime - $tl.StartTime).TotalSeconds
                    $lu = 0
                    try { $lu = [int64]$tl.LastUpdatedTime.ToUnixTimeMilliseconds() } catch { }
                    Write-Output ('S|' + $s.SourceAppUserModelId + '|' + $status + '|' + (B64 $props.Title) + '|' + (B64 $props.Artist) + '|' + $pos + '|' + $dur + '|' + $lu)
                    $count++
                } catch { }
            }
        }
    } catch { $mgr = $null }

    if ($count -eq 0) {
        # fallback: Spotify window title "Artist - Title"
        try {
            $p = Get-Process -Name Spotify | Where-Object { $_.MainWindowTitle -match ' - ' } | Select-Object -First 1
            if ($null -ne $p) {
                $parts = $p.MainWindowTitle -split ' - ', 2
                Write-Output ('S|spotify.exe|4|' + (B64 $parts[1]) + '|' + (B64 $parts[0]) + '|0|0|0')
            }
        } catch { }
    }

    Write-Output 'E'
    Start-Sleep -Milliseconds 1000
}
