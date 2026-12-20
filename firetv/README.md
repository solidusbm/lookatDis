# lookatDis for Fire TV

A 25 KB sideloaded Android app that turns a Fire TV Stick into a lookatDis sign:
it shows one `/dis/[screenId]` page, holds the screen awake, starts after a power
cycle and covers the Fire TV home screen whenever it comes up. Built 2026-12-19
because the shop's sticks running the page in Silk kept falling asleep: a web page
cannot hold a Fire TV awake (`useKeepAwake.ts` tries, and says so), a browser does
not start at boot, and nothing keeps it in front.

Fire OS is Android, so this is the LCARS Home recipe from lcars-monitor with the
Google TV parts cut out. **Proven on the first shop stick 2026-12-20** (Fire TV Stick
AFTSS, Fire OS 7.7.1.8, Amazon WebView 138, screen `6`): it starts at boot, stays in
front, and comes back after HOME.

## Pieces

| File | Role |
| --- | --- |
| `app/src/.../MainActivity.java` | Full-screen WebView with `FLAG_KEEP_SCREEN_ON`, loads `<base>/dis/<screen>`; Menu (≡) opens the setup page; 6-hourly reload; offline page retried every 20 s |
| `app/src/.../HomeGuardService.java` | Accessibility service: when a `com.amazon.tv.launcher` window appears, start the sign over it. Pausable from the setup page ("Let Fire TV home through for 10 min") |
| `app/src/.../BootReceiver.java` | `BOOT_COMPLETED` → start the sign |
| `app/assets/setup.html` | D-pad page: screen id, server, reload, pause the guard, Fire TV settings |
| `app/assets/offline.html` | Black screen with one grey line while the server is unreachable |
| `build.sh` | aapt2 → javac → d8 → zipalign → apksigner in the `android-build` Docker image (home-03). Key in `keys/` (git-ignored, lives on home-03 at `~/tv/lookatdis/keys/lookatdis.jks`; **keep it**) |
| `deploy.sh` | From the code box: copy the source to home-03, build, bring `out/lookatdis.apk` back |
| `install.sh` | `install.sh <stick-ip> <screen-id> [base]` installs, grants, enables the guard and starts the sign; `--remove` undoes it all |

Screen ids are the slugs under **Screens** in `/admin` (e.g. `front-counter`). The
server defaults to `https://lookatdis.sastx.net`.

## Putting it on a stick

On the stick, once (the menu paths are from memory; check them on the stick):

1. Settings → My Fire TV → About → select **Fire TV Stick** (the device name) and press the centre button seven times until "You are now a developer".
2. Settings → My Fire TV → **Developer options** → **ADB debugging** ON → **Apps from Unknown Sources** ON (Fire OS 8 asks per app later; say yes to lookatDis).
3. Settings → My Fire TV → About → **Network**: note the IP address. The stick must stay on the shop Wi-Fi.
4. Settings → Display & Sounds → Screensaver → Start time **Never** (the app's wake lock should make this moot; set it anyway).

From a machine with adb on the same network (the shop PC with platform-tools, or a
laptop):

```sh
firetv/install.sh 192.168.1.50 front-counter
```

The first adb connection shows an "Allow USB debugging?" box on the TV; tick
"Always allow" and OK, then run the script again. It ends by printing whether
the guard is bound and which app has the focus. Pull the stick's power and put
it back: the Amazon logo, the launcher for a moment, then the sign.

What the script sets, for the record: `appops set … SYSTEM_ALERT_WINDOW allow`
(lets the boot receiver start an activity from the background on Fire OS 8),
`enabled_accessibility_services` + `accessibility_enabled 1` (the home guard;
this replaces the list, so VoiceView goes off), `screen_off_timeout` and
`sleep_timeout` (belt and braces; Fire OS may ignore them).

## Using the remote

- **Menu (≡)** opens the setup page; **Back** returns to the sign.
- **Home** brings up the Fire TV launcher, which the guard covers again within a
  few seconds. To actually use Fire TV (Wi-Fi, updates), press Menu and choose
  **Let Fire TV home through for 10 min**.
- Back on the sign itself does nothing: there is nothing behind it a shop TV
  should show.

## Changing the screen without the remote

```sh
adb -s 192.168.1.50:5555 shell am start -n net.sastx.lookatdis/.MainActivity --es screen kitchen-menu
adb -s 192.168.1.50:5555 shell am start -n net.sastx.lookatdis/.MainActivity --es url https://lookatdis.sastx.net/dis/kitchen-menu
```

## What the first stick showed (2026-12-20)

Fire TV Stick AFTSS, Fire OS 7.7.1.8 (Android 9, sdk 28), Amazon WebView 138.

- **HOME is not filterable, and asking is fatal.** v0.1 asked for key filtering. A
  real remote HOME then made Amazon's key policy manager (`com.amazon.policy.keypolicymanager`)
  force-stop the app before the launcher drew. A force stop also strikes the app's
  accessibility service from `enabled_accessibility_services`, and a stopped app gets
  no `BOOT_COMPLETED`, so the sign was gone for good until reinstalled. An `adb shell
  input keyevent KEYCODE_HOME` does not go that way and hides the problem; test with
  the remote. v0.2 dropped key filtering: HOME shows the launcher for a moment, then the
  window watch brings the sign back. Never add `flagRequestFilterKeyEvents` back.
- **Boot:** the guard binds about 5 s after the fallback home screen, and the sign is
  in front about 0.6 s later. A cold boot (power pulled) and an `adb reboot` both work.
- **WebView:** Amazon's WebView 138 renders the scrolling strip correctly. Right after
  start the tiles are half height for a moment while the images load.
- `screen_off_timeout` and `sleep_timeout` both took the values install.sh sets.
- **Installing from the shop PC:** platform-tools lives in
  `C:\Users\gibso\lookatdis\platform-tools`. The adb server dies with each ssh
  session, so every PowerShell run starts with `adb connect`. PowerShell variable
  names ignore case (`$d` and `$D` are one variable).

Still open: whether a stick on the TV's USB port is ever slow enough at boot for staff
to notice the launcher.
