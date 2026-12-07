# Glass on Fan's PrismPlus 4KA, from Windows cmd

Fan's PC has no JDK, SDK or Python. Run these from:

    C:\Users\User\Downloads\platform-tools-latest-windows\platform-tools

The CI artifact is Windows Extract All'd to:

    C:\Users\User\Downloads\glass-tv.apk\glass-tv.apk

The three bundled wallpapers (and an optional config.json) are in the `glass-theme` artifact, Extract All'd to:

    C:\Users\User\Downloads\glass-theme\glass\theme\

TV is already debloated. Do not apply glass\reference-debloat.txt (setupwraith breaks casting). Skip add-ons, Private DNS and the Radio helper.

ADB is 192.168.4.161:5555. Accept "Allow USB debugging?" on the TV the first time.

InputKeyService (hold-Home Control Center, YouTube button) lives inside com.gathin.tvhome. There is no second APK.

## a) Backup

REM Connect once; later blocks assume this stayed up.
adb connect 192.168.4.161:5555

REM Package list, plus the three settings namespaces the restore scripts read.
adb shell pm list packages > %USERPROFILE%\Desktop\tv-backup-packages.txt
adb shell settings list secure > %USERPROFILE%\Desktop\tv-backup-settings-secure.txt
adb shell settings list global > %USERPROFILE%\Desktop\tv-backup-settings-global.txt
adb shell settings list system > %USERPROFILE%\Desktop\tv-backup-settings-system.txt

## b) Install Glass, grants, key helper, Now Playing, default home

REM Push and install the CI-signed APK using pm install -r, as the Glass install script does.
adb push C:\Users\User\Downloads\glass-tv.apk\glass-tv.apk /data/local/tmp/tvhome.apk
adb shell pm install -r /data/local/tmp/tvhome.apk
adb shell rm -f /data/local/tmp/tvhome.apk

REM Stop a half-updated Home, then start Glass so it is on screen before anything is disabled.
adb shell "s=$(settings get secure enabled_accessibility_services); a=$(settings get secure accessibility_enabled); am force-stop com.gathin.tvhome; case \"$s\" in *com.gathin.tvhome*) settings put secure enabled_accessibility_services \"\"; settings put secure enabled_accessibility_services \"$s\"; settings put secure accessibility_enabled \"$a\" ;; esac"
adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.HOME -n com.gathin.tvhome/.MainActivity

REM Grants from launcher\build-and-install.ps1 (location, restore helpers) and glass\install.ps1 (Bluetooth).
adb shell pm grant com.gathin.tvhome android.permission.ACCESS_FINE_LOCATION
adb shell pm grant com.gathin.tvhome android.permission.WRITE_SECURE_SETTINGS
adb shell pm grant com.gathin.tvhome android.permission.BLUETOOTH_CONNECT

REM Speed-compile, then make Glass the default home. Android 11 accepts pkg/activity; launcherx stays enabled.
adb shell cmd package compile -m speed -f com.gathin.tvhome
adb shell cmd package set-home-activity --user 0 com.gathin.tvhome/.MainActivity

REM InputKeyService: app-ops plus append to enabled_accessibility_services, as build-and-install.ps1 Enable-Service.
adb shell "cmd appops set com.gathin.tvhome AUTO_START allow; cmd appops set com.gathin.tvhome APP_AUTO_START allow; appops write-settings; s=$(settings get secure enabled_accessibility_services); case \"$s\" in *InputKeyService*) settings put secure enabled_accessibility_services \"\"; settings put secure accessibility_enabled 0; sleep 1; settings put secure enabled_accessibility_services \"$s\" ;; null|\"\") settings put secure enabled_accessibility_services com.gathin.tvhome/.InputKeyService ;; *) settings put secure enabled_accessibility_services \"$s:com.gathin.tvhome/.InputKeyService\" ;; esac; settings put secure accessibility_enabled 1"

REM Now Playing: notification listener for MediaListener (glass\install.ps1). It does not read notification text.
adb shell cmd notification allow_listener com.gathin.tvhome/com.gathin.tvhome.MediaListener

REM Clock screensaver, as GLASS.md step 6.
adb shell settings put secure screensaver_components com.gathin.tvhome/.ClockDream
adb shell settings put secure screensaver_enabled 1

REM Confirm Home is Glass before you disable launcherx. Press Home on the real remote, then:
adb shell "dumpsys activity activities | grep mFocusedApp"
adb shell "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME"

## c) After Glass is Home and works: disable the stock launcher

REM Only when the line above is com.gathin.tvhome/.MainActivity and Home on the TV is Glass.
adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx
adb shell cmd package set-home-activity --user 0 com.gathin.tvhome/.MainActivity

## d) Wallpaper push

The launcher reads still JPEGs/PNG/WebP from its app files dir, not from the APK:

    /sdcard/Android/data/com.gathin.tvhome/files/wallpapers/

That is Context.getExternalFilesDir(null) plus wallpapers/. ThemeProvider tells Home after each write, so the pictures appear without force-stopping the app (a force-stop drops InputKeyService and on this TV that freeze was not recoverable until launcherx was re-enabled). Rotation (30 min, shuffle, 30 percent dim, dock 70 percent opacity) is baked into config.xml. A config.json overlay is not required.

Accepted files: .jpg .jpeg .png .webp, letters/digits/._- only, at most 10 MB each, at most 100 files. Keep them 1920x1080 JPEG; larger pictures are scaled to the screen, and a picture still over about 8.4 million pixels after that is skipped. Live or animated wallpaper is not supported.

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

REM Do not force-stop. Home reloads wallpapers/ when ThemeProvider closes the write. Press Home on the real remote if the picture has not appeared after a second.

REM If enabled_accessibility_services is ever null or missing InputKeyService, this one line puts it back (no bounce, no force-stop):
adb shell "s=$(settings get secure enabled_accessibility_services); case \"$s\" in *InputKeyService*) ;; null|\"\") settings put secure enabled_accessibility_services com.gathin.tvhome/.InputKeyService ;; *) settings put secure enabled_accessibility_services \"$s:com.gathin.tvhome/.InputKeyService\" ;; esac; settings put secure accessibility_enabled 1"

## e) Undo

REM Key helper off first (glass\restore.ps1), then Now Playing listener, then stock home, then optional uninstall.
adb shell "n=$(settings get secure enabled_accessibility_services | tr ':' '\n' | grep -v com.gathin.tvhome | paste -sd: -); settings put secure enabled_accessibility_services \"$n\""
adb shell cmd notification disallow_listener com.gathin.tvhome/com.gathin.tvhome.MediaListener
adb shell pm enable --user 0 com.google.android.apps.tv.launcherx
adb shell "cmd package set-home-activity --user 0 $(cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME com.google.android.apps.tv.launcherx | tail -n 1)"
adb shell input keyevent HOME

REM Optional: remove Glass. Your other apps stay. Do not uninstall launcherx.
REM adb shell pm uninstall com.gathin.tvhome

## f) Known limits (GLASS.md)

- Voice search for shows and songs does not work, because Google shows those results inside the stock home. "Open YouTube" works, and YouTube's own mic search works.
- Switching Google profiles needs the stock home. Re-enable com.google.android.apps.tv.launcherx, switch, then set Glass as home and disable launcherx again.
- Do not disable com.google.android.tungsten.setupwraith on this TV: it owns the saved Wi-Fi network, and disabling it breaks casting after every reboot.
- This set is Android 11, so Liquid Glass is off: the dock and pills are flat frosted glass.
- Live or animated wallpaper is not supported. Stills only, in wallpapers/ as above.
- Injected ADB keys never reach InputKeyService. Hold-Home and the YouTube button must be tried on the real remote.
- Do not `am force-stop com.gathin.tvhome` to pick up wallpapers. That drops InputKeyService. Use the re-enable line in section d) if the setting is ever null.
