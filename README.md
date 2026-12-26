# Delta Launch — HAAVK landscape launcher

A fan-made, one-screen landscape Android launcher for Delta Force. It uses the
HAAVK Earth artwork as its background and a custom Canvas glass slide control.
It is pure Java + a custom View — no WebView, no AndroidX.

- Package: `com.dsh.deltalaunch`
- Label: 三角洲启动
- Version: 2.0 (versionCode 11)
- minSdk 26, targetSdk 34, sensorLandscape
- Background: the supplied HAAVK Earth image, cover-cropped around the centre
  of the HAAVK symbol + wordmark so the branding sits at the centre of the
  screen while the background fills it completely. The crop is the smallest
  that satisfies both.
- App icon: the supplied white-background HAAVK image, padded to a square.
- Language: a glass capsule at the top-left toggles between 中文 and English;
  the choice is remembered. The control labels switch between
  `启动三角洲` / `准备启动…` and `Launch Delta Force` / `Preparing to launch…`.
- Control: the native `GlassSliderView` from the earlier slider build, with
  lens refraction and chromatic dispersion, labels `启动三角洲` /
  `准备启动…`, press feedback, icon animation and haptics. Its printed swatch
  panel is gone; the lens samples the Earth image behind it. The glass has no
  specular highlights, only a light flat tint and thin flat rim.
- Launch: confirming supports Delta Force China (`com.tencent.tmgp.dfm`),
  Global / Level Infinite (`com.proxima.dfm`) and Taiwan / Garena
  (`com.garena.game.df`). If more than one is installed, a native
  liquid-glass server chooser overlays the Earth background. If none is
  installed, it opens the download page
  `https://df.qq.com/cp/a20261030ma5/m.html` in the browser.
- Accessibility: SeekBar semantics, range/CLICK/SCROLL actions; Enter/Space,
  Home/End and arrow-key control.
- Visibility: the manifest declares the game packages in `<queries>`, as
  required by Android 11+ package visibility.
- Immersive fullscreen; display-cutout insets feed the slider positioning.

## Download

See the [Releases](../../releases) page for the signed APK.

## Build

    ./build.sh

Output: `dist/DeltaLaunch.apk` (signed v2/v3).

No keystore is committed. `build.sh` generates a local demo key under
`signing/` if one is absent; replace it with your own release key before any
real distribution. The tool paths near the top of `build.sh` point at one
development environment (Ubuntu/proot, JDK 17, aapt2, d8, apksigner); adjust
them for your setup.

## Credits

Credits and third-party license texts are in `assets/licenses.txt`.

This is an unofficial fan project. HAAVK and Delta Force are trademarks of
their respective rights holders; this project is not affiliated with or
endorsed by them. The artwork was supplied by the project owner and remains
the property of its rights holders.
