# Build and install TV Music

You’ll build a debug APK (the Android installation file) on your computer and copy it to your TV with Android Debug Bridge (`adb`). After installation, the TV streams music on its own.

You need an Android TV or Google TV device running Android 8.0 or later, a computer with Git, and internet access for the first build. For a wireless install, connect both devices to the same trusted home network.

## 1. Get the code

```sh
git clone https://github.com/SyedBaqarAbbas/tv-music.git
cd tv-music
```

Keep this terminal open and run the remaining commands from the `tv-music` folder.

## 2. Build the APK

Choose one of the two paths below. Both produce `app/build/outputs/apk/debug/app-debug.apk`. Wait for `BUILD SUCCESSFUL` before connecting to the TV.

### Linux on Intel or AMD (x86-64)

The setup script needs Bash, Python 3, `curl`, `tar`, `sha256sum` and `sha1sum`. It downloads the JDK and Android SDK into the project’s `.tools/` folder. Run it in an interactive terminal so you can review the Android SDK licences.

```sh
./scripts/bootstrap-android.sh
export JAVA_HOME="$PWD/.tools/jdk-17"
export ANDROID_HOME="$PWD/.tools/android-sdk"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
./scripts/build.sh
```

### macOS, Windows or an existing Android SDK

1. Install [JDK 17](https://adoptium.net/temurin/releases/?version=17).
2. In Android Studio, open [Tools → SDK Manager](https://developer.android.com/studio/intro/update#sdk-manager) and note the **Android SDK Location**.
3. Under **SDK Platforms**, select **Android SDK Platform 35**.
4. Under **SDK Tools**, select **Android SDK Build-Tools 34.0.0** and **Android SDK Platform-Tools**. Enable **Show Package Details** to select a specific version.
5. Click **Apply** and review the licences.

Replace the example paths below with your JDK and SDK folders.

**macOS or Linux**

```sh
export JAVA_HOME="/path/to/jdk-17"
export ANDROID_HOME="/path/to/android-sdk"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
./scripts/build.sh
```

**Windows PowerShell**

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-17"
$env:ANDROID_HOME = "C:\path\to\android-sdk"
$env:Path = "$env:ANDROID_HOME\platform-tools;$env:Path"
.\gradlew.bat assembleDebug
```

## 3. Connect to your TV

On the TV, open **Settings → System → About**. On some models, **About** is under **Device Preferences**. Select **Android TV OS build** or **Build number** seven times to [enable Developer options](https://developer.android.com/studio/debug/dev-options). Go back and open **Developer options**.

Use the connection method your TV offers. Replace the capitalised placeholders in the commands with the numbers shown on the TV.

### Wireless debugging with a pairing code

If the TV offers **Wireless debugging**, turn it on, select **Pair device with pairing code** and keep the pairing window open. On the computer, run the following command with the IP address and port from that window.

```sh
adb pair TV_IP:PAIRING_PORT
```

Enter the code when prompted. If `adb devices` already shows your TV as `device`, skip to step 4. Otherwise, return to **Wireless debugging** and use the **IP address & port** on that screen. The connection port can differ from the pairing port.

```sh
adb connect TV_IP:CONNECTION_PORT
```

### Network debugging without a pairing code

Enable **Network debugging** or **ADB over network** and use the address and port the TV displays. If it shows only an IP address, omit `:PORT` to try the default port, 5555.

```sh
adb connect TV_IP:PORT
```

Approve the connection when the TV prompts you.

### USB debugging

If the TV supports a USB connection to a computer for debugging, turn on **USB debugging**, connect a data cable to the designated port and approve the computer on the TV. See [Android’s device setup guide](https://developer.android.com/studio/run/device) for drivers and USB permissions.

## 4. Install and open the app

Run `adb devices`. When your TV appears with the status `device`, install the APK.

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

After `Success`, open **Music for TV** from the TV’s apps list. You can also launch it from the computer.

```sh
adb shell am start -n dev.ytmusictv/.nativeapp.ui.NativeTvActivity
```

Turn off debugging on the TV when you’re done. Select **Find music** on Home to [play your first song](../README.md#play-your-first-song).

## Update an existing installation

In the original `tv-music` folder on the `main` branch, run `git pull --ff-only`. Repeat the build, connection and installation steps. You can skip the setup script if the tools are already installed.

`adb install -r` keeps the app’s data when the [signing key](https://developer.android.com/studio/publish/app-signing#debug-mode) matches. Keep your original debug keystore, usually `~/.android/debug.keystore`. **Uninstalling or clearing app data erases local favourites, followed artists and playlists.**

## If something goes wrong

| Symptom | What to check |
| --- | --- |
| Wrong Java version or SDK component missing | Set `JAVA_HOME` to the JDK 17 folder and `ANDROID_HOME` to the SDK folder that contains `platforms` and `build-tools`. |
| `adb` command not found | Repeat the `PATH` step for your terminal and run `adb version`. |
| TV missing or offline | Check the current connection port on the TV, reconnect and run `adb devices` again. Guest Wi-Fi may block connections between devices. |
| `unauthorized` | Look for the approval prompt on the TV. |
| More than one device | Use `adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk` with your TV’s serial from the first column of `adb devices`. |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Rebuild with the same signing key as the installed app. |

See the [Android Debug Bridge guide](https://developer.android.com/tools/adb) for other connection and installation errors.
