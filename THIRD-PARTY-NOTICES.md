# Third-party notices

Lissen uses the open-source components that follow. This file gives the notices that
the licenses of these components require. The license of Lissen itself is in
[LICENSE](LICENSE).

The list covers the components that the app declares in
[`app/build.gradle.kts`](app/build.gradle.kts) and
[`gradle/libs.versions.toml`](gradle/libs.versions.toml). Transitive dependencies are
not listed one by one.

The full text of each license is in the [`licenses/`](licenses) directory:

- [`licenses/Apache-2.0.txt`](licenses/Apache-2.0.txt)
- [`licenses/EPL-2.0.txt`](licenses/EPL-2.0.txt)
- [`licenses/GPL-3.0.txt`](licenses/GPL-3.0.txt)

## Important: the FFmpeg decoder is GPL-3.0

`org.jellyfin.media3:media3-ffmpeg-decoder` declares the **GNU General Public License
v3.0** in its POM. The app links this component into the release APK.

This matters because the source of Lissen is under the MIT License. GPL-3.0 is a
copyleft license. When you distribute a binary that includes a GPL-3.0 component, the
license of GPL-3.0 applies to the combined work that you distribute. As a result, you
must give the recipients the full corresponding source and the GPL-3.0 rights.

This is a property of the upstream project, not of the Android TV changes in this fork.
If you distribute a build of this app, get legal advice, or remove the component.

- Component: `org.jellyfin.media3:media3-ffmpeg-decoder`
- Project: https://github.com/jellyfin/jellyfin-androidx-media
- License: GPL-3.0. The full text is in [`licenses/GPL-3.0.txt`](licenses/GPL-3.0.txt).

## Apache License 2.0

The components that follow are under the Apache License, Version 2.0. The full text is in
[`licenses/Apache-2.0.txt`](licenses/Apache-2.0.txt).

The license requires that a copy of the license and the attribution notices go with each
distribution. Each component keeps its own copyright notice in its own distribution
files.

### The Android Open Source Project — AndroidX and Jetpack

Copyright (C) The Android Open Source Project

- `androidx.activity:activity-compose`
- `androidx.browser:browser`
- `androidx.compose:compose-bom` and the Compose libraries that it manages
  (`androidx.compose.ui:ui`, `ui-graphics`, `ui-tooling`, `ui-test-manifest`,
  `ui-test-junit4`)
- `androidx.compose.material:material`
- `androidx.compose.material:material-icons-extended`
- `androidx.compose.material3:material3`
- `androidx.glance:glance`, `glance-appwidget`, `glance-material3`,
  `glance-appwidget-testing`
- `androidx.hilt:hilt-navigation-compose`
- `androidx.lifecycle:lifecycle-service`, `lifecycle-process`
- `androidx.media3:media3-exoplayer`, `media3-exoplayer-dash`, `media3-exoplayer-hls`,
  `media3-session`, `media3-datasource`, `media3-datasource-okhttp`, `media3-database`
- `androidx.navigation:navigation-compose`
- `androidx.paging:paging-compose`
- `androidx.room:room-runtime`, `room-ktx`, `room-compiler`, `room-testing`
- `androidx.tv:tv-material`
- `androidx.test:runner`, `androidx.test:rules`, `androidx.test.ext:junit`,
  `androidx.test.espresso:espresso-core`

### Google

- `com.google.android.material:material` — Material Components for Android.
  Copyright (C) The Android Open Source Project.
- `com.google.dagger:hilt-android`, `hilt-android-compiler`, `hilt-android-testing` —
  Dagger and Hilt. Copyright (C) The Dagger Authors.

### JetBrains

- The Kotlin standard library and the Kotlin Gradle plugin.
  Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
- `org.jetbrains.kotlinx:kotlinx-coroutines-test`.
  Copyright 2016-2026 JetBrains s.r.o. and contributors.

### Square

Copyright Square, Inc.

- `com.squareup.retrofit2:retrofit`, `converter-moshi`
- `com.squareup.okhttp3:okhttp`, `logging-interceptor`
- `com.squareup.moshi:moshi`, `moshi-kotlin-codegen`

### Other Apache-2.0 components

- `com.jakewharton.timber:timber` — Timber. Copyright 2013 Jake Wharton.
- `io.coil-kt.coil3:coil-compose`, `coil-svg` — Coil. Copyright the Coil Contributors.
- `com.valentinilk.shimmer:compose-shimmer-android` — Compose Shimmer.
  Copyright Valentin Ilk.
- `io.github.hokofly:hoko-blur` — HokoBlur. Copyright the HokoBlur authors.
- `net.lingala.zip4j:zip4j` — Zip4j. Copyright Srikanth Reddy Lingala.
- `ch.acra:acra-core`, `acra-http`, `acra-toast` — ACRA. Copyright the ACRA authors.
- `io.mockk:mockk`, `mockk-android` — MockK. Copyright the MockK authors. Test only.

## Eclipse Public License 2.0

These components are test dependencies. The app does not ship them in the APK. The full
text is in [`licenses/EPL-2.0.txt`](licenses/EPL-2.0.txt).

- `org.junit.jupiter:junit-jupiter`
- `org.junit.platform:junit-platform-launcher`

Copyright the JUnit Team and contributors.

## Other services

- Audiobookshelf (https://github.com/advplyr/audiobookshelf) is the server that this app
  connects to. The app does not include its code.
- Weblate (https://hosted.weblate.org/engage/lissen/) hosts the translations.

## How to update this file

When you add, remove, or replace a dependency, update this file in the same change. To
read the license that a component declares, examine the POM file of the component in the
Gradle cache:

```bash
find ~/.gradle/caches/modules-2/files-2.1/<group> -name "*.pom" | head -1 | xargs grep -A4 "<licenses>"
```
