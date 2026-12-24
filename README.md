<div align="center">

# archtv launcher

**An Arch-looking home screen for Fire TV.**

![Fire TV](https://img.shields.io/badge/Fire_TV-Android_9%2B-1793d1?style=flat-square)
![Java](https://img.shields.io/badge/plain_Java-no_libraries-8c9eff?style=flat-square)
![Offline](https://img.shields.io/badge/internet_permission-none-34325a?style=flat-square)
![License](https://img.shields.io/badge/license-MIT-9ccfa8?style=flat-square)

![The home page: clock, fetch and btop cards next to a grid of apps](docs/home.png)

</div>

- **A theme editor on the TV:** gaps, borders, rounding, blur, glow, animations and every color, with the
  remote and a live preview. No code, no computer
- **A setup** that asks a few questions the first time, and can be run again
- **A config file in Hyprland's syntax**, if you would rather write it yourself
- **Your apps as tiles**, and live cards in the style of fastfetch and btop
- **Takes over the Home button**, and still lets you open Amazon's own home screen
- **No ads, no suggestions, no internet permission:** it can't go online

| Apps | Sys |
|---|---|
| ![All apps, with pinned ones marked](docs/apps.png) | ![System details and settings shortcuts](docs/sys.png) |

*The screenshots show made-up apps and sample details.*

## Make it yours

![The theme editor: the home screen on the left, the settings on the right](docs/editor.png)

Open it with the **theme** button under your apps, or from page `3 sys`. The real home screen stays on the
left and changes as you go. Nothing is kept until you choose **save**.

| Button | In the editor |
|---|---|
| Up, Down | from line to line |
| Left, Right | changes the value; moves an entry in a list |
| OK | opens a line, switches it on or off |
| Menu | puts a setting back to its standard value |
| Rewind, Fast forward | undo, redo |
| Back | one step back; asks before it drops changes |

| Section | What you can change |
|---|---|
| **theme** | 12 ready-made sets of colors and 6 styles to start from |
| **general** | the name, logo, cards left, right or gone, gaps, borders (also as a gradient), scale |
| **decoration** | rounding, opacity, blur, glow |
| **animations** | speed, curve, how much the selected app grows, the page change |
| **colors** | all 14, by sliders, by code, or taken from another one |
| **background** | seven kinds drawn in your colors, or your own [picture](#wallpapers-and-fonts) |
| **bar, clock, cards, dock** | what is in them, in which order, or not at all |
| **apps, drawer** | how many across and down, banners or icons, names, dots |
| **font, misc** | another font, text size, first page, pointer |

Your apps are in there too: which ones are on the home page and in which order, other names for them, and
which to hide. **Saved looks** keeps a whole look under a name, to switch between.

![Six of the looks](docs/looks.jpg)

### Setup

![The setup, at the question about colors](docs/setup.png)

It starts by itself the first time: colors, style, background, cards, clock, name, apps and the Home button.
Each choice shows while you go over it. You can skip it, and run it again from page `3 sys` or the editor.

### The config file

The editor saves `archtv.conf`. If you know Hyprland, you know this one:

```ini
theme {
    colors = tokyo-night
    style = hypr
}

general {
    gaps_out = 24
    col.active_border = rgba(33ccffee) rgba(00ff99ee) 45deg
}

decoration {
    rounding = 16
}
```

```sh
adb push archtv.conf /sdcard/Android/media/dev.archtv.launcher/
```

The TV shows the change within a few seconds, and names the line if something is wrong.
**[docs/config.md](docs/config.md)** has every setting.

### Wallpapers and fonts

```sh
adb push picture.jpg /sdcard/Android/media/dev.archtv.launcher/wallpapers/
adb push font.ttf /sdcard/Android/media/dev.archtv.launcher/fonts/
```

Then choose them in the editor, under **background** and **font**. The blurred copy behind the cards is made
on the TV.

## Install

You need a computer with [adb](https://developer.android.com/tools/releases/platform-tools) on the same
network as the TV.

**1. Allow it on the TV.** In Settings › My Fire TV › About, press OK on the device's name seven times. Go
back, open Developer Options and switch on ADB Debugging. The device's address is in About › Network.

**2. Install the app**, with your TV's address. The first time, the TV asks whether to allow the connection.

```sh
curl -LO https://github.com/PinkLlamaClub/archtv-launcher/releases/latest/download/archtv-launcher.apk
adb connect 192.168.1.20:5555
adb install -r archtv-launcher.apk
```

**3. Give it the Home button.** Fire OS keeps Home for itself, so a small accessibility service brings this
launcher up instead. It only sees which window opens, never what is in it.

```sh
adb shell settings put secure enabled_accessibility_services dev.archtv.launcher/dev.archtv.launcher.HomeInterceptService
adb shell settings put secure accessibility_enabled 1
adb shell am start -n dev.archtv.launcher/.MainActivity
```

> [!IMPORTANT]
> The first line replaces every accessibility service that was on. To see them first, run
> `adb shell settings get secure enabled_accessibility_services`. To keep one, put it on the same line, with
> a `:` between the two. Leave out another launcher's, or they will fight over Home.

**4. Check it.** Page `3 sys` should say `home intercept : active`. Home should now bring you here from any
app. The setup shows this too, on its next to last step.

Made on a Fire TV Stick 4K Max (2nd gen, Fire OS 8.1), for a 1080p layout. Other Fire TV and Android TV
devices haven't been tried.

## Use

| Button | Does |
|---|---|
| OK | opens the app |
| Menu | on an app: pins or unpins it. Anywhere else: next page |
| Back | returns to the home page |

Until you pin something, the home page shows the apps you have installed, TV apps first.

A page can also be opened over adb: `home`, `apps`, `sys`, `theme` or `setup`.

```sh
adb shell am start -n dev.archtv.launcher/.MainActivity --es page apps
```

Amazon's own home screen is at `3 sys` › "stock amazon home".

## If something is off

| What you see | What to do |
|---|---|
| Home goes to Amazon's screen again | Fire OS switched the service off. Repeat step 3 |
| Home does nothing while Amazon's screen is showing | open archtv once from the apps list |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | the installed copy was signed with another key: `adb uninstall dev.archtv.launcher`, then install again. Pins are lost |
| You can't read anything any more | the editor always stays readable: `adb shell am start -n dev.archtv.launcher/.MainActivity --es page theme`, then "start over". Or delete the file: `adb shell rm /sdcard/Android/media/dev.archtv.launcher/archtv.conf` |
| A red box at the top | a line in `archtv.conf` is wrong; the box says which |
| `device offline` or no route to host | `adb disconnect`, then `adb connect` again; if that fails, restart the TV device |

**To remove it:** `adb uninstall dev.archtv.launcher`. Home is Amazon's again.

## Build

You need a JDK (11 or newer), Python 3 and the
[Android SDK](https://developer.android.com/tools) with one platform and one build-tools. There is no
Gradle, and nothing is downloaded.

```sh
export ANDROID_HOME=~/Android/Sdk
./build.sh                    # makes build/archtv-launcher.apk
```

The first build makes a signing key in `~/.config/archtv/`. Keep it: updates only install over a version
signed with the same key. For the same reason, remove the downloaded version before installing your own.

`build.sh` lists the other settings, such as using a key you already have. `tests/run.sh` checks the settings
and the config file; it needs only the JDK.

To give your own build other starting settings, put them in `assets/archtv.conf`, and a picture in
`assets/wall.jpg`. Ready-made colors and styles are in `Presets.java`, the settings themselves in
`Config.java`: a setting added there shows up in the editor by itself.

## Privacy

The app has no internet permission, so it cannot send anything anywhere. It reads the list of installed
apps for the tiles, and the network address, Bluetooth speaker's name and system details for the cards.

## License

[MIT](LICENSE). The bundled typeface, [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono), is under
the [SIL Open Font License](assets/fonts/JetBrainsMono-OFL.txt).

Not affiliated with Arch Linux or Amazon. The Arch Linux name and logo are trademarks of the Arch Linux
project; Fire TV is a trademark of Amazon.
