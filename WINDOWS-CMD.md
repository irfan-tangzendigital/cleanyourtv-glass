# Glass on Fan's PrismPlus 4KA, from Windows cmd

Fan's PC has no JDK, SDK or Python. Run these from:

    C:\Users\User\Downloads\platform-tools-latest-windows\platform-tools

The CI artifact is Windows Extract All'd to:

    C:\Users\User\Downloads\glass-tv.apk\glass-tv.apk

The three bundled wallpapers (and an optional config.json) are in the `glass-theme` artifact, Extract All'd to:

    C:\Users\User\Downloads\glass-theme\glass\theme\

TV is already debloated. Do not apply glass\reference-debloat.txt (setupwraith breaks casting). Skip add-ons, Private DNS and the Radio helper.

ADB is 192.168.4.161:5555. Accept "Allow USB debugging?" on the TV the first time.

**Never disable `com.google.android.apps.tv.launcherx` on this TV.** With it disabled, setupwraith starts `RecoveryActivity` in a loop and the TV hangs (remote and adb DPAD ignored). launcherx stays enabled and stays the system home. A short Home press is caught by InputKeyService and opens Glass. Long-press Home goes to launcherx untouched.

InputKeyService (short-Home override, hold-Home Control Center, YouTube button) lives inside com.gathin.tvhome. There is no second APK.

## a) Backup

REM Connect once; later blocks assume this stayed up.
adb connect 192.168.4.161:5555

REM Package list, plus the three settings namespaces the restore scripts read.
adb shell pm list packages > %USERPROFILE%\Desktop\tv-backup-packages.txt
adb shell settings list secure > %USERPROFILE%\Desktop\tv-backup-settings-secure.txt
adb shell settings list global > %USERPROFILE%\Desktop\tv-backup-settings-global.txt
adb shell settings list system > %USERPROFILE%\Desktop\tv-backup-settings-system.txt

## b) Install Glass, grants, Now Playing

REM Push and install the CI-signed APK using pm install -r, as the Glass install script does.
adb push C:\Users\User\Downloads\glass-tv.apk\glass-tv.apk /data/local/tmp/tvhome.apk
adb shell pm install -r /data/local/tmp/tvhome.apk
adb shell rm -f /data/local/tmp/tvhome.apk

REM Start Glass so it is on screen. launcherx stays the system home. Do not force-stop (that drops InputKeyService).
adb shell am start -W -n com.gathin.tvhome/.MainActivity

REM Grants from launcher\build-and-install.ps1 (location, restore helpers) and glass\install.ps1 (Bluetooth).
adb shell pm grant com.gathin.tvhome android.permission.ACCESS_FINE_LOCATION
adb shell pm grant com.gathin.tvhome android.permission.WRITE_SECURE_SETTINGS
adb shell pm grant com.gathin.tvhome android.permission.BLUETOOTH_CONNECT

adb shell cmd package compile -m speed -f com.gathin.tvhome

REM Now Playing: notification listener for MediaListener (glass\install.ps1). It does not read notification text.
adb shell cmd notification allow_listener com.gathin.tvhome/com.gathin.tvhome.MediaListener

REM Clock screensaver, as GLASS.md step 6.
adb shell settings put secure screensaver_components com.gathin.tvhome/.ClockDream
adb shell settings put secure screensaver_enabled 1

## c) Override setup: enable the Glass key helper

This is what makes a short Home press open Glass. launcherx stays enabled. Keep any accessibility services already on this TV; the line below appends the helper if it is missing.

adb shell "s=$(settings get secure enabled_accessibility_services); case \"$s\" in *InputKeyService*) ;; null|\"\") settings put secure enabled_accessibility_services com.gathin.tvhome/.InputKeyService ;; *) settings put secure enabled_accessibility_services \"$s:com.gathin.tvhome/.InputKeyService\" ;; esac; settings put secure accessibility_enabled 1"

REM App-ops so the helper can start after a reboot.
adb shell "cmd appops set com.gathin.tvhome AUTO_START allow; cmd appops set com.gathin.tvhome APP_AUTO_START allow; appops write-settings"

REM Confirm the helper is listed, then press Home on the real remote (injected adb keys never reach it).
adb shell settings get secure enabled_accessibility_services
adb shell "dumpsys activity activities | grep mFocusedApp"

If enabled_accessibility_services is ever null or missing InputKeyService, run the override line in this section again (no bounce, no force-stop).

## d) Wallpaper push

The launcher reads still JPEGs/PNG/WebP and animated .webp/.gif from its app files dir, not from the APK:

    /sdcard/Android/data/com.gathin.tvhome/files/wallpapers/

That is Context.getExternalFilesDir(null) plus wallpapers/. ThemeProvider tells Home after each write, so the pictures appear without force-stopping the app (a force-stop drops InputKeyService; short Home then goes to launcherx until you re-enable the helper in section c). Rotation (30 min, shuffle, 30 percent dim, dock 70 percent opacity) is baked into config.xml. A config.json overlay is not required.

Accepted files: .jpg .jpeg .png .webp .gif, letters/digits/._- only, at most 10 MB each, at most 100 files. Keep stills 1920x1080 JPEG; larger pictures are scaled to the screen, and a picture still over about 8.4 million pixels after that is skipped. Animated .webp and .gif play while Home is on screen (first frame only on low memory). MP4 is not supported: it would compete with streaming apps for the hardware decoder.

On Android 11 the shell often cannot create files the app can read under Android/data, so files are staged in /data/local/tmp and written through content://com.gathin.tvhome.theme (ThemeProvider), the same path tools\theme.ps1 uses.

REM Bundled night drive, ice canyon, neon city. Swap the left path for your own JPEGs (same dest names or new names).
adb push C:\Users\User\Downloads\glass-theme\glass\theme\wallpapers\01-night-drive.jpg /data/local/tmp/cyt-theme-wallpapers-01-night-drive.jpg
adb push C:\Users\User\Downloads\glass-theme\glass\theme\wallpapers\02-ice-canyon.jpg /data/local/tmp/cyt-theme-wallpapers-02-ice-canyon.jpg
adb push C:\Users\User\Downloads\glass-theme\glass\theme\wallpapers\03-neon-city.jpg /data/local/tmp/cyt-theme-wallpapers-03-neon-city.jpg

REM Write them as the launcher (ThemeProvider). Direct adb push into Android/data can leave shell-owned files Home cannot open.
adb shell "rm -f /sdcard/Android/data/com.gathin.tvhome/files/wallpapers/01-night-drive.jpg; content write --uri content://com.gathin.tvhome.theme/wallpapers/01-night-drive.jpg < /data/local/tmp/cyt-theme-wallpapers-01-night-drive.jpg; rm -f /data/local/tmp/cyt-theme-wallpapers-01-night-drive.jpg"
adb shell "rm -f /sdcard/Android/data/com.gathin.tvhome/files/wallpapers/02-ice-canyon.jpg; content write --uri content://com.gathin.tvhome.theme/wallpapers/02-ice-canyon.jpg < /data/local/tmp/cyt-theme-wallpapers-02-ice-canyon.jpg; rm -f /data/local/tmp/cyt-theme-wallpapers-02-ice-canyon.jpg"
adb shell "rm -f /sdcard/Android/data/com.gathin.tvhome/files/wallpapers/03-neon-city.jpg; content write --uri content://com.gathin.tvhome.theme/wallpapers/03-neon-city.jpg < /data/local/tmp/cyt-theme-wallpapers-03-neon-city.jpg; rm -f /data/local/tmp/cyt-theme-wallpapers-03-neon-city.jpg"

REM Your own photos: same two steps, filename like living-room.jpg (letters, digits, - _ . only).
REM adb push C:\Users\User\Pictures\living-room.jpg /data/local/tmp/cyt-theme-wallpapers-living-room.jpg
REM adb shell "rm -f /sdcard/Android/data/com.gathin.tvhome/files/wallpapers/living-room.jpg; content write --uri content://com.gathin.tvhome.theme/wallpapers/living-room.jpg < /data/local/tmp/cyt-theme-wallpapers-living-room.jpg; rm -f /data/local/tmp/cyt-theme-wallpapers-living-room.jpg"

REM Animated wallpaper (.webp or .gif). Stage, then the same content write with the new filename.
REM adb push C:\Users\User\Pictures\sky-loop.webp /data/local/tmp/cyt-theme-wallpapers-sky-loop.webp
REM adb shell "rm -f /sdcard/Android/data/com.gathin.tvhome/files/wallpapers/sky-loop.webp; content write --uri content://com.gathin.tvhome.theme/wallpapers/sky-loop.webp < /data/local/tmp/cyt-theme-wallpapers-sky-loop.webp; rm -f /data/local/tmp/cyt-theme-wallpapers-sky-loop.webp"
REM adb push C:\Users\User\Pictures\sky-loop.gif /data/local/tmp/cyt-theme-wallpapers-sky-loop.gif
REM adb shell "rm -f /sdcard/Android/data/com.gathin.tvhome/files/wallpapers/sky-loop.gif; content write --uri content://com.gathin.tvhome.theme/wallpapers/sky-loop.gif < /data/local/tmp/cyt-theme-wallpapers-sky-loop.gif; rm -f /data/local/tmp/cyt-theme-wallpapers-sky-loop.gif"

REM Do not force-stop. Home reloads wallpapers/ when ThemeProvider closes the write. Press Home on the real remote if the picture has not appeared after a second.

## e) Undo

REM Turns off just the Glass key helper. Other accessibility services stay. launcherx was never disabled.
adb shell "n=$(settings get secure enabled_accessibility_services | tr ':' '\n' | grep -v 'com.gathin.tvhome/.InputKeyService' | paste -sd: -); settings put secure enabled_accessibility_services \"$n\""
adb shell cmd notification disallow_listener com.gathin.tvhome/com.gathin.tvhome.MediaListener
adb shell input keyevent HOME

REM Optional: remove Glass. Your other apps stay. Do not uninstall launcherx.
REM adb shell pm uninstall com.gathin.tvhome

## Recovery

If launcherx was disabled by an earlier install and the TV is looping or ignoring the remote:

adb shell pm enable --user 0 com.google.android.apps.tv.launcherx

Then press Home. The stock home should come back. Re-enable the Glass helper with section c if you want short Home to open Glass again.

## f) Known limits (GLASS.md)

- Voice search for shows and songs does not work, because Google shows those results inside the stock home. "Open YouTube" works, and YouTube's own mic search works.
- Switching Google profiles: long-press Home (passes through to launcherx) or turn the helper off (section e), switch, then turn the helper on again (section c). Never disable launcherx.
- Do not disable com.google.android.tungsten.setupwraith on this TV: it owns the saved Wi-Fi network, and disabling it breaks casting after every reboot.
- This set is Android 11, so Liquid Glass is off: the dock and pills are flat frosted glass.
- Animated .webp and .gif play on Home; MP4 is not supported (it would compete with streaming apps for the hardware decoder).
- Injected ADB keys never reach InputKeyService. Short Home, hold-Home and the YouTube button must be tried on the real remote.
- Do not `am force-stop com.gathin.tvhome` to pick up wallpapers. That drops InputKeyService. Use the override line in section c) if the setting is ever null.
