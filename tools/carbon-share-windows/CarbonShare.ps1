<#
  Carbon Share for Windows - use the phone's Carbon VPN over a USB cable, like PdaNet.

  No root and no USB debugging. On the phone: Carbon -> Settings -> App -> "Share over hotspot
  and USB" on, connect the VPN, then turn on Android's USB tethering. This script finds the
  phone on the USB link (or Wi-Fi hotspot) and sends all of this PC's traffic to Carbon's share
  proxy (port 8899) through a virtual adapter. Close the window (or Ctrl+C) to stop.

  Usage: right-click CarbonShare.cmd -> run, or: powershell -File CarbonShare.ps1 [-Phone 192.168.42.129]
#>
param(
    [string]$Phone = "",
    [int]$Port = 8899
)
$ErrorActionPreference = "Stop"
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$singBox = Join-Path $here "sing-box.exe"

function Test-Admin {
    $id = [Security.Principal.WindowsIdentity]::GetCurrent()
    (New-Object Security.Principal.WindowsPrincipal $id).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
}

if (-not (Test-Admin)) {
    # The virtual adapter needs administrator rights; ask Windows once.
    $args = @("-NoProfile", "-ExecutionPolicy", "Bypass", "-File", "`"$($MyInvocation.MyCommand.Path)`"", "-Port", $Port)
    if ($Phone) { $args += @("-Phone", $Phone) }
    Start-Process powershell -Verb RunAs -ArgumentList $args
    exit
}

if (-not (Test-Path $singBox)) {
    Write-Host "sing-box.exe is missing next to this script." -ForegroundColor Red
    Read-Host "Press Enter to close"; exit 1
}

function Test-Port([string]$ip, [int]$p) {
    $client = New-Object Net.Sockets.TcpClient
    try {
        $task = $client.ConnectAsync($ip, $p)
        return $task.Wait(1500) -and $client.Connected
    } catch { return $false } finally { $client.Dispose() }
}

if (-not $Phone) {
    Write-Host "Looking for the phone (USB tethering or hotspot)..." -ForegroundColor Cyan
    # The phone is the default gateway of the USB / hotspot network; try every IPv4 gateway.
    $gateways = Get-NetIPConfiguration | Where-Object { $_.IPv4DefaultGateway -and $_.NetAdapter.Status -eq "Up" } |
        ForEach-Object { $_.IPv4DefaultGateway.NextHop } | Select-Object -Unique
    foreach ($gw in $gateways) {
        if (Test-Port $gw $Port) { $Phone = $gw; break }
    }
}
if (-not $Phone) {
    Write-Host "Carbon was not found. On the phone: turn on 'Share over hotspot and USB', connect the VPN," -ForegroundColor Yellow
    Write-Host "then turn on USB tethering (or join its hotspot). You can also pass -Phone <address shown in Carbon>." -ForegroundColor Yellow
    Read-Host "Press Enter to close"; exit 1
}
if (-not (Test-Port $Phone $Port)) {
    Write-Host "Cannot reach Carbon at ${Phone}:$Port." -ForegroundColor Red
    Read-Host "Press Enter to close"; exit 1
}
Write-Host "Found Carbon at ${Phone}:$Port" -ForegroundColor Green

$config = @{
    log = @{ level = "warn" }
    dns = @{
        # DNS goes inside the tunnel (DNS over HTTPS through the phone), never to the local network.
        servers = @(@{ type = "https"; tag = "remote"; server = "1.1.1.1"; detour = "phone" })
        strategy = "ipv4_only"
    }
    inbounds = @(@{
        type = "tun"; tag = "tun-in"; interface_name = "Carbon Share"
        address = @("172.19.250.1/30"); mtu = 1500
        auto_route = $true; strict_route = $true; stack = "gvisor"
        # The phone itself and local networks stay outside the virtual adapter.
        route_exclude_address = @("$Phone/32", "10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "169.254.0.0/16", "100.64.0.0/10")
    })
    outbounds = @(
        @{ type = "socks"; tag = "phone"; server = $Phone; server_port = $Port; version = "5" },
        @{ type = "direct"; tag = "direct" }
    )
    route = @{
        rules = @(
            @{ action = "sniff" },
            @{ protocol = "dns"; action = "hijack-dns" },
            # QUIC needs UDP, which the phone's share proxy does not carry yet: refuse it so
            # browsers fall back to TCP at once instead of waiting.
            @{ network = "udp"; port = 443; action = "reject" }
        )
        final = "phone"
        auto_detect_interface = $false
    }
}
$configPath = Join-Path $env:TEMP "carbon-share.json"
# Windows PowerShell's UTF8 adds a BOM, which sing-box rejects.
[IO.File]::WriteAllText($configPath, ($config | ConvertTo-Json -Depth 10), (New-Object Text.UTF8Encoding $false))

Write-Host "This PC now uses Carbon on the phone. Close this window or press Ctrl+C to stop." -ForegroundColor Green
$proc = Start-Process -FilePath $singBox -ArgumentList @("run", "-c", "`"$configPath`"") -NoNewWindow -PassThru
$misses = 0
try {
    # While sharing, every packet goes to the phone. If the cable is pulled or Carbon stops,
    # stop too, so Windows gets its normal internet back instead of a dead adapter.
    while (-not $proc.HasExited) {
        Start-Sleep -Seconds 3
        if (Test-Port $Phone $Port) { $misses = 0 } else { $misses++ }
        if ($misses -ge 3) {
            Write-Host "Lost Carbon on the phone; stopping and restoring this PC's normal connection." -ForegroundColor Yellow
            break
        }
    }
} finally {
    if (-not $proc.HasExited) { Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue }
}
Write-Host "Carbon Share stopped." -ForegroundColor Cyan
Start-Sleep -Seconds 3
