# Carbon Share for Windows

Uses the phone's Carbon VPN on a Windows PC over a USB cable, like PdaNet: no root, no USB
debugging, and no proxy settings on the PC.

## Use

1. On the phone, open Carbon, go to Settings > App, and turn on **Share over hotspot and USB**. Then connect the VPN.
2. Connect the phone to the PC with a cable, and turn on **USB tethering** in Android's
   Settings > Network > Hotspot & tethering. Joining the phone's Wi-Fi hotspot also works.
3. On the PC, double-click `CarbonShare.cmd` and answer **Yes** to the Windows prompt.
4. To stop, close the window or press Ctrl+C. Carbon Share also stops by itself if the phone
   becomes unreachable.

## How it works

`CarbonShare.ps1` finds the phone (the gateway of the USB or hotspot network that answers on
port 8899). It then starts sing-box with a TUN adapter called "Carbon Share", which sends all of
the PC's TCP and UDP traffic to the phone's share proxy as SOCKS5. DNS goes over HTTPS through
the same path. The phone and local networks stay outside the adapter.

## Package

Put `sing-box.exe` (SagerNet/sing-box Windows amd64 release, GPL-3.0) next to `CarbonShare.cmd`
and `CarbonShare.ps1`.
