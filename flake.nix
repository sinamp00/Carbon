{
  description = "Carbon — VPN client";

  inputs = {
    nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";
    flake-utils.url = "github:numtide/flake-utils";
  };

  outputs = { self, nixpkgs, flake-utils }:
    flake-utils.lib.eachSystem [ "x86_64-linux" "aarch64-linux" ] (system:
      let
        pkgs = nixpkgs.legacyPackages.${system};
        version = "4.2.0";
        # No Linux build of Carbon is published yet. When one is, put its hashes here.
        tarball = {
          x86_64-linux = { arch = "x86_64"; hash = pkgs.lib.fakeHash; };
          aarch64-linux = { arch = "aarch64"; hash = pkgs.lib.fakeHash; };
        }.${system};

        carbon = pkgs.stdenv.mkDerivation {
          pname = "carbon";
          inherit version;

          src = pkgs.fetchurl {
            url = "https://github.com/sinamp00/Carbon/releases/download/v${version}/Carbon-${version}-linux-${tarball.arch}.tar.gz";
            inherit (tarball) hash;
          };

          nativeBuildInputs = with pkgs; [ autoPatchelfHook makeWrapper copyDesktopItems ];

          buildInputs = with pkgs; [
            alsa-lib at-spi2-atk cairo cups.lib dbus.lib expat fontconfig
            freetype gdk-pixbuf glib gtk3 libGL libxkbcommon nss nspr pango
            stdenv.cc.cc.lib xorg.libX11 xorg.libXext xorg.libXi xorg.libXrender
            xorg.libXtst zlib
          ];

          desktopItems = [
            (pkgs.makeDesktopItem {
              name = "carbon";
              exec = "carbon";
              icon = "carbon";
              desktopName = "Carbon";
              startupWMClass = "carbon-Carbon";
              categories = [ "Network" ];
            })
          ];

          installPhase = ''
            runHook preInstall
            mkdir -p $out/share/carbon $out/bin
            cp -r ./* $out/share/carbon/

            bin=$(find $out/share/carbon/bin -maxdepth 1 -type f -perm -u+x | head -1)
            makeWrapper "$bin" $out/bin/carbon \
              --prefix LD_LIBRARY_PATH : ${pkgs.lib.makeLibraryPath [ pkgs.systemdLibs ]}

            icon=$(find $out/share/carbon -name '*.png' | head -1)
            if [ -n "$icon" ]; then
              install -Dm444 "$icon" $out/share/icons/hicolor/512x512/apps/carbon.png
            fi
            runHook postInstall
          '';

          meta = with pkgs.lib; {
            description = "VPN client with Xray, sing-box and DNS tunnels";
            homepage = "https://github.com/sinamp00/Carbon";
            license = licenses.agpl3Plus;
            platforms = [ "x86_64-linux" "aarch64-linux" ];
            mainProgram = "carbon";
          };
        };
      in
      {
        packages.default = carbon;
        packages.carbon = carbon;

        apps.default = flake-utils.lib.mkApp { drv = carbon; };
      });
}
