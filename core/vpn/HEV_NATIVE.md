# hev-socks5-tunnel native binaries

The bundled `libhev-socks5-tunnel.so` files are built from
[`heiher/hev-socks5-tunnel`](https://github.com/heiher/hev-socks5-tunnel) commit
`180cda8b304b71b9d9ef8ea93aeb0e4e00e15f7d` with Android NDK r28 (`28.2.13676358`, `APP_PLATFORM=android-26`)
and local latency patches (`TCP_NODELAY`, `lwip` `tcp_nagle_disable`, and `MSG_MORE` limited to pipelined handshakes).

Build flags:

```text
APP_ABI=armeabi-v7a arm64-v8a x86_64
APP_CFLAGS=-O3 -DPKGNAME=org/amnezia/awg/hevtunnel -DCLSNAME=TProxyService
```

The binaries use the boolean start/stop ABI and export native registration for
`TProxyIsRunning()`. All load segments are aligned to 16 KiB.

| ABI | SHA-256 |
| --- | --- |
| armeabi-v7a | `6dc43704c58976da5fd85c91f7094a1e45973d1bd077bbf477d1d72804fcd5ec` |
| arm64-v8a | `0ffcb68fc78f708559e9b339404aaa0ce3a67b2b848df5a5d8d5975ce64d1bfb` |
| x86_64 | `d7df0ac54f2b79ef7db4bb6511a776962e2737b109fd1014aaeac2d81324a68f` |
