# Development and testing

Run these commands from the root of your [checkout](install.md#1-get-the-code). You can try the interface with Python 3 alone. To change the Android app, see [how the player works](architecture.md).

## Try the TV interface in a browser

```sh
python3 -m http.server 8000 --bind 127.0.0.1
```

Open [the TV preview](http://127.0.0.1:8000/tests/fixtures/tv-preview/index.html) on the same computer. Move with the arrow keys, press Enter to select and Escape to go back. Press Ctrl+C in the terminal to stop the server.

- Open [an artist](http://127.0.0.1:8000/tests/fixtures/tv-preview/index.html#artist), choose **Follow** and look under **Home → Followed artists**.
- Open [Playlists](http://127.0.0.1:8000/tests/fixtures/tv-preview/index.html#playlists) to create a list, or try **Queue → Save queue**.
- Use the [website player preview](http://127.0.0.1:8000/dev/preview.html) for the legacy lyrics display.
- Open the [design preview](http://127.0.0.1:8000/dev/color-study/) to compare Jade, Iris and Ember on Home, Now Playing and Lyrics. The first visit uses Jade with Space Grotesk for titles and lyrics. Choose **Aa** to compare fonts or press **T** to cycle through them. **S** changes text sizes without changing the theme. The browser remembers the theme, font and type size. **B** shows a recreation of the original screen.

In the design preview, **Customize** opens a live theme builder. Select a color and use the wheel and brightness slider or type a three- or six-digit hex code. Give it a name and choose **Save as new**. Open **Custom** to switch between saved palettes. Check **Update** to change the selected palette. Browser themes are stored separately from [themes on the TV](usage.md#change-the-theme-and-text).

The [TV preview files](../tests/fixtures/tv-preview/) simulate navigation with sample data. Reloading resets your changes. There’s no audio, real account or connection to the Android app. Changes to Java screens won’t appear here automatically.

## Build and test the Android app

Follow [the build instructions](install.md#2-build-the-apk) for JDK 17 and the Android SDK. From Bash, run the unit tests, build the debug APK and check Android lint together.

```sh
./scripts/build.sh testDebugUnitTest assembleDebug lintDebug
```

On Windows, run `.\gradlew.bat testDebugUnitTest assembleDebug lintDebug` in PowerShell. The [Android tests](../app/src/test/java/) run on the JVM with Robolectric. Open `app/build/reports/tests/testDebugUnitTest/index.html` for the test results and `app/build/reports/lint-results-debug.html` for lint.

The [Gradle settings](../gradle.properties) use one worker, a 1 GB heap and no persistent daemon. Run the suites one at a time on an 8 GB laptop.

## Run focused checks

The shell scripts below assume Linux, Bash, JDK 17, Python 3, `curl` and `sha256sum`. Build the APK once so the stream tests can find NewPipeExtractor in Gradle’s cache. Run `check-java.sh` first to download and verify the shared Android 11 test library.

```sh
./scripts/check-java.sh
./scripts/check-native-provider.sh
./scripts/check-native-queue.sh
./scripts/check-native-streams.sh
./scripts/check-artwork.sh
./scripts/check-matcher.sh
./scripts/check-provider.sh
./scripts/check-sign-in.sh
./scripts/check-phone-remote.sh
```

The TV browser checks use a local Firefox installation. The JavaScript checks need Node.js with its built-in test runner.

```sh
python3 scripts/check-browser.py
node --test tests/*.test.cjs
node --check app/src/main/assets/tv.js
```

For the [phone remote](phone-remote-requirements.md), install Playwright and its browsers once in a Python environment.

```sh
python3 -m venv .tools/phone-tests
.tools/phone-tests/bin/python -m pip install playwright
.tools/phone-tests/bin/python -m playwright install chromium webkit
.tools/phone-tests/bin/python scripts/check-phone-browser.py
```

The last command checks both engines at 320 and 390 pixels wide. Screenshots go in `.tools/phone-remote/`. See the [TV test record](native-preview-validation.md) for checks that still need hardware.

For the [Spotify transfer](spotify-export.md), run the following offline checks with the same browser environment. They use sample exports and simulated responses.

```sh
node --test tests/spotify-import.test.cjs
python3 tests/test_spotify_export.py
.tools/phone-tests/bin/python scripts/check-spotify-browser.py
python3 site/build.py
.tools/phone-tests/bin/python scripts/check-spotify-connect.py
```
