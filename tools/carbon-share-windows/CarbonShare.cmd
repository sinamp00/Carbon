@echo off
rem Double-click to share the phone's Carbon VPN with this PC over USB (asks for admin once).
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0CarbonShare.ps1" %*
