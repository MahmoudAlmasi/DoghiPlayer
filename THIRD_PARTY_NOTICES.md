# Third-party notices

DoghiPlayer is distributed under the GNU General Public License, version 3 or (at your option) any
later version (GPL-3.0-or-later), with the additional permission for OpenSSL in
[LICENSE-OPENSSL-EXCEPTION.md](LICENSE-OPENSSL-EXCEPTION.md). It also contains or depends on the
components below. Their copyrights remain with their respective authors, and their licence terms
continue to apply.

The Android app (televisions, phones and tablets) and the web player (LG and Samsung televisions and
any browser) ship different components, so each has its own section. Libraries they share are listed
once, under "Shared".

## The program DoghiPlayer is a modified version of

- Copyright (C) 2026 Nevil Krishna K. Licence: GPL-3.0-or-later, with the additional permission for
  OpenSSL.
- Modified since 22 December 2026 by Mahmoud Almasi, whose changes are Copyright (C) 2026 Mahmoud
  Almasi and under the same licence. The full notice is in `COPYRIGHT` and `NOTICE.md` of the source:
  <https://github.com/MahmoudAlmasi/DoghiPlayer>

## Android

### The Persian voice

- sherpa-onnx 1.13.8, with ONNX Runtime (MIT) and espeak-ng (GPL-3.0-or-later) inside. Licence:
  Apache-2.0. Source: <https://github.com/k2-fsa/sherpa-onnx/tree/v1.13.8>
- Apache Commons Compress 1.20. Licence: Apache-2.0. Source:
  <https://github.com/apache/commons-compress/tree/rel/1.20>
- Silero VAD, the speech detector's model. Licence: MIT. Source:
  <https://github.com/snakers4/silero-vad>
- The voices are not in the app: they are fetched on first use from the sherpa-onnx project's
  release. `fa_IR-ganji_adabi-medium`: its model card gives the recordings as CC0.
  `haaniye_low`: from <https://github.com/MycroftAI/mimic3-voices>, CC-BY-SA-4.0.
- How a subtitle is laid over speech follows the idea of ffsubsync (MIT),
  <https://github.com/smacke/ffsubsync>; no code of it is used.

### NextLib Media3 Extensions 1.11.1-0.16.0

- Author: Anil Kumar Beesetti and contributors
- Licence: GNU General Public License version 3
- Source: <https://github.com/anilbeesetti/nextlib/tree/v1.11.1-0.16.0>
- Exact commit: `2dc77cd2d9352bc308aa26782f9c77a320df510b`

The published APKs carry NextLib's own AAR from Maven Central, unmodified. Its native codec libraries
are built by its `ffmpeg/setup.sh` from these upstream sources:

- FFmpeg 9.0.1 (libavcodec, libavutil, libswresample, libswscale): LGPL-3.0-or-later for the
  configuration used by NextLib (`--enable-version3`, without `--enable-gpl` or non-free
  components): <https://ffmpeg.org/releases/ffmpeg-9.0.1.tar.gz>
- dav1d 1.5.4 (the AV1 decoder, linked statically into libavcodec): BSD-2-Clause:
  <https://github.com/videolan/dav1d/tree/1.5.4>
- Mbed TLS 3.6.7: Apache-2.0 selected from its dual licence:
  <https://github.com/Mbed-TLS/mbedtls/tree/mbedtls-3.6.7>. NextLib builds it for FFmpeg's TLS
  protocol in libavformat, which the AAR does not ship, so none of its code is in the app.

A build may instead carry an AAR made from the same source by `scripts/build-media3ext.sh`, with the
patch `scripts/media3ext/doghiplayer-decoders.patch` applied: more of FFmpeg's LGPL decoders for old
video and audio formats, a light video mode for weak devices, and a container reader. FFmpeg stays
LGPL v3 there, with no GPL part and nothing non-free. `scripts/build-nextlib-source.sh` puts the
corresponding source of such a build in one archive.

The VP8 and VP9 decoders are FFmpeg's own; libvpx is not part of the build.

### TDLib with OpenSSL 1.1.1w

tdl-coroutines' Android artifact (see "Shared") bundles TDLib 1.8.70 native libraries
(`libtdjsonjava.so`), which link OpenSSL 1.1.1w statically.

- OpenSSL 1.1.1w: OpenSSL License and the original SSLeay License (dual licence):
  <https://www.openssl.org/source/old/1.1.1/openssl-1.1.1w.tar.gz>

As the OpenSSL License requires: this product includes software developed by the OpenSSL Project
for use in the OpenSSL Toolkit (<https://www.openssl.org/>). This product includes cryptographic
software written by Eric Young (eay@cryptsoft.com).

Because the OpenSSL License is not compatible with the GPL, DoghiPlayer's own code carries an
additional permission to be combined with it; see
[LICENSE-OPENSSL-EXCEPTION.md](LICENSE-OPENSSL-EXCEPTION.md).

### libVLC for Android 3.7.8 and libmpv (not shipped)

A build made with `-PdoghiVlc=true` carries libVLC as an optional second playback engine:
`org.videolan.android:libvlc-all:3.7.8` from Maven Central, unmodified (libVLC 3.0.25). The binding
and libVLC are LGPL-2.1-or-later; the prebuilt `libvlc.so` links in parts under GPL-2.0-or-later, so
the library as shipped is under GPL-2.0-or-later, which GPL-3.0-or-later is compatible with. Source:
<https://code.videolan.org/videolan/libvlcjni/-/tree/3.7.8> and
<https://code.videolan.org/videolan/vlc/-/tree/3.0.25>. No published build is made with it, and none
carries libmpv, for which the code has an entry as well.

### Android libraries

- AndroidX Core, Activity, Compose, TV Material, Lifecycle, Media3 1.11.1, Leanback, Fragment, Biometric and
  DataStore: Apache License 2.0: <https://github.com/androidx/androidx>
- Sentry Android SDK 8.67.0 (crash reports, see the privacy page): MIT:
  <https://github.com/getsentry/sentry-java>
- AndroidX MediaRouter 1.8.1 (casting to a TV): Apache License 2.0:
  <https://github.com/androidx/androidx>
- Google Play services Cast framework 22.3.1 (casting to a Chromecast or Google TV). Google's
  own terms: <https://developers.google.com/terms>, with the Android Software Development Kit
  License for the Play services libraries: <https://developer.android.com/studio/terms>
- Google Play services Auth API Phone 18.3.1 (SMS User Consent, which offers the sign in code from
  an SMS after the viewer allows it), under the same Google terms
- Android desugared library (`desugar_jdk_libs_nio`) 2.1.5, which brings newer Java APIs to
  Android 6 and 7: GNU General Public License version 2 with the Classpath Exception:
  <https://github.com/google/desugar_jdk_libs>

### Manrope (headings and text titles)

Every client sets headings and the text title of a video without a logo in Manrope, weights 500 to
800, cut to Latin, Latin Extended, Cyrillic, Greek and Vietnamese (other scripts use the system's
face). SIL Open Font License 1.1, Copyright 2018 The Manrope Project Authors:
<https://github.com/googlefonts/manrope>. The files are Google Fonts' variable Manrope with the
weight axis fixed at each weight and the glyphs cut down; nothing else changed. The licence text is
`OFL-Manrope.txt` in the Android app's `assets/fonts/`, and in the web player's `/licenses.txt`.

### Fonts for subtitles

So a subtitle in any script draws where the system has no font for it, the players bundle Noto Sans
cut to one script each by `ui/fonts/subtitle-fonts.py` (the Regular instance, only that script's
Unicode blocks; nothing else changed). SIL Open Font License 1.1, Copyright 2022-2025 The Noto
Project Authors: <https://github.com/notofonts>. The licence text with each font's copyright line is
`OFL.txt` beside the fonts.

- Android (`assets/fonts/`): Malayalam, used only on a device whose system has no Malayalam font.
- Web player: Tamil, Telugu, Kannada, Sinhala, Gujarati, Gurmukhi, Oriya, Thai, Lao, Myanmar, Khmer,
  Ethiopic, Georgian, Armenian, Hebrew, Malayalam, Devanagari, Bengali and Arabic, as WOFF2 files a
  browser fetches only for a line that needs them (listed in its `/licenses.txt` too).

## Web player (webapp/)

The SolidJS web player writes its own complete list at build time, served as `/licenses.txt` and linked from its Settings (`webapp/notices.config.ts`): every
npm package in its built files with the package's licence text, all MIT, Apache-2.0, BSD-3-Clause
or MPL-2.0 (Mediabunny and its coders, whose source ships in each npm package), plus:

- FFmpeg (libavcodec, libavutil): LGPL-2.1-or-later, inside Mediabunny's AC-3 and E-AC-3, DTS and
  AAC coders (configured with only those coders, no GPL parts). They are separate files loaded
  only when a video needs them. Source: <https://ffmpeg.org/download.html>; how they are built:
  <https://github.com/Vanilagy/mediabunny/tree/main/packages>.
- FFmpeg 9.0 (libavformat, libavcodec, libavutil, libswresample): LGPL-2.1-or-later, in DoghiPlayer's
  own two libav.js 6.10.9.0 builds (0BSD-style wrapper, with emfiberthreads 1.3, 0BSD): the engine
  build reads AVI, FLV, ASF/WMV, RealMedia and MPEG-PS and decodes the pictures and sound the
  browser cannot, the sound build decodes AAC, MPEG audio, Opus, Vorbis and FLAC where the browser
  cannot. `webapp/public/libav/`, loaded only when a video needs them, no GPL parts; every module
  and its licence is in `webapp/licenses/libav-modules.txt`. Built by `webapp/libav/build.sh`;
  every deploy serves the exact sources at `/libav/sources/` (`webapp/libav/sources.sh`).
- Kotlin standard library: Apache-2.0, inside the app's rules compiled from `:core`.

## Shared

### tdl-coroutines 18.0.0 and TDLib 1.8.70

- Author: Georgii Ippolitov and contributors
- Licence: Apache License 2.0
- Source: <https://github.com/g000sha256/tdl-coroutines/tree/18.0.0>
- Exact commit: `f05b53609447a902247201d6929aa2251d4fdadc`
- TDLib 1.8.70: Boost Software License 1.0:
  <https://github.com/tdlib/td/tree/23383aef218a3123f02b744bfa91bde21056a814>

The exact tdl-coroutines and TDLib source revisions are linked here for reproducibility. Both are
under permissive licences. The OpenSSL each platform links is listed in its own section above.

### Kotlin and other libraries

- Kotlin standard library, kotlinx.coroutines and kotlinx.serialization: Apache License 2.0:
  <https://github.com/JetBrains/kotlin> and <https://github.com/Kotlin/kotlinx.coroutines>
- ZXing Core 3.5.4: Apache License 2.0: <https://github.com/zxing/zxing/tree/zxing-3.5.4>
- JetBrains annotations: Apache License 2.0: <https://github.com/JetBrains/java-annotations>
- Region to calling code table (`DialCodes.kt`, generated by `scripts/dial-codes.py`): data from libphonenumber v8.13.50, Apache License 2.0: <https://github.com/google/libphonenumber/tree/v8.13.50>

The Gradle wrapper scripts are provided under Apache License 2.0. Test-only dependencies are not
packaged in any build.

## Data from online services

Nothing below ships in a build: it is looked up while online metadata is on, cached on the device
and credited in About.

- TMDB (<https://www.themoviedb.org>): posters, overviews, cast and the TMDB score. This product
  uses the TMDB API but is not endorsed or certified by TMDB.
- TVmaze (<https://www.tvmaze.com>): shows, episodes and the TVmaze score, CC BY-SA 4.0.
- AniList (<https://anilist.co>): anime and the AniList score.
- OMDb, the Open Movie Database (<https://www.omdbapi.com>): the IMDb, Rotten Tomatoes and
  Metacritic scores on a detail page, asked by IMDb id with the build's key or the viewer's own.
  OMDb's data is CC BY-NC 4.0 (<https://creativecommons.org/licenses/by-nc/4.0/>); DoghiPlayer is
  free to use.
- Wikidata (<https://www.wikidata.org>): the Rotten Tomatoes and Metacritic scores on a detail
  page when OMDb cannot answer, and a title's logo when TMDB and fanart.tv have none, asked by
  IMDb id on the Wikidata Query Service. Wikidata's data is CC0 1.0
  (<https://creativecommons.org/publicdomain/zero/1.0/>).
- Wikipedia (<https://en.wikipedia.org>): the order of the ten films that earned most this year on Home, from the
  table of its page "<year> in film", which cites Box Office Mojo and The Numbers. CC BY-SA 4.0
  (<https://creativecommons.org/licenses/by-sa/4.0/>).
- fanart.tv (<https://fanart.tv>): community title logos when TMDB has none, asked by TMDB or
  TheTVDB id through DoghiPlayer's web helper with the project's key.

## Visual assets

- The dog in the app's icon, splash, banner and pictures: Mahmoud Almasi's own photo.
- Hugeicons free icons (`@hugeicons/core-free-icons`, Stroke Rounded), MIT License, Copyright (c)
  2025 Hugeicons (<https://hugeicons.com>, <https://www.npmjs.com/package/@hugeicons/core-free-icons>):
  every icon in the app (`DoghiIcons.kt` and the player and notification `ic_*.xml` drawables),
  converted to Compose and Android vectors. Permission is hereby granted, free of charge, to any
  person obtaining a copy of this software and associated documentation files (the "Software"),
  to deal in the Software without restriction, including without limitation the rights to use,
  copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to
  permit persons to whom the Software is furnished to do so, subject to the following conditions:
  The above copyright notice and this permission notice shall be included in all copies or
  substantial portions of the Software. THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY
  KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS
  FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS
  BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR
  OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS
  IN THE SOFTWARE. The phone's morphing play and pause glyph (`PlayPauseIcon.kt`) is drawn in code
  by DoghiPlayer.
- The TMDB logo in About is TMDB's own (<https://www.themoviedb.org/about/logos-attribution>),
  shown with the notice their terms ask for: this product uses the TMDB API but is not endorsed or
  certified by TMDB.
- The screenshot fixture's (promo build only, never released) Big Buck Bunny poster and landscape
  (`promo_bbb_*.webp`) are (c) Blender Foundation, peach.blender.org, CC BY 3.0
  (<https://creativecommons.org/licenses/by/3.0/>), via Wikimedia Commons, scaled down.
- The screenshot fixture's demo artwork (promo build only, never released; `promo_*_poster`,
  `_backdrop` and `_e1` to `_e4` WebPs) is cut from photos on Unsplash, used under the Unsplash
  License (<https://unsplash.com/license>): Atul Vinayak, NASA, Fabio Sasso, Carolina Garcia
  Tavizon, Athanasios Papazacharias and Jason Mavrommatis.

- The demo mode's three sample videos (Google Play build only), 60 second re-encoded excerpts, are
  from the Blender Foundation's open videos, CC BY 3.0
  (<https://creativecommons.org/licenses/by/3.0/>): Big Buck Bunny, (c) 2008 Blender Foundation,
  peach.blender.org; Sintel, (c) Blender Foundation, durian.blender.org; Tears of Steel, (CC)
  Blender Foundation, mango.blender.org. The credit line is shown on each video's page and in the
  player. The Sintel and Tears of Steel backdrops (`demo_clip_*_backdrop.webp`) are stills from those
  videos, scaled down, under the same licence.

## Licence texts

- GPL-3.0: <https://www.gnu.org/licenses/gpl-3.0.html> (also the `LICENSE` file)
- GPL-2.0: <https://www.gnu.org/licenses/old-licenses/gpl-2.0.html>
- LGPL-3.0: <https://www.gnu.org/licenses/lgpl-3.0.html>
- LGPL-2.1: <https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html>
- GCC Runtime Library Exception 3.1: <https://www.gnu.org/licenses/gcc-exception-3.1.html>
- Classpath Exception: <https://openjdk.org/legal/gplv2+ce.html>
- Apache-2.0: <https://www.apache.org/licenses/LICENSE-2.0>
- MIT: <https://opensource.org/license/mit>
- BSD-2-Clause and BSD-3-Clause: <https://opensource.org/license/bsd-2-clause> and
  <https://opensource.org/license/bsd-3-clause>
- ISC: <https://opensource.org/license/isc-license-txt>
- Zlib: <https://opensource.org/license/zlib>
- MPL-1.1: <https://www.mozilla.org/en-US/MPL/1.1/>
- FreeType Project License: <https://gitlab.freedesktop.org/freetype/freetype/-/blob/master/docs/FTL.TXT>
- libpng: <http://www.libpng.org/pub/png/src/libpng-LICENSE.txt>
- OpenSSL 1.1.1 (OpenSSL and SSLeay): <https://www.openssl.org/source/license-openssl-ssleay.txt>
- Boost-1.0: <https://www.boost.org/LICENSE_1_0.txt>
- CC BY 3.0: <https://creativecommons.org/licenses/by/3.0/legalcode>
- CC BY 4.0: <https://creativecommons.org/licenses/by/4.0/legalcode>
- SIL OFL-1.1: <https://openfontlicense.org>
