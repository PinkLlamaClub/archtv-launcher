# archtv.conf

The theme editor on the TV saves this file, and you can also write it yourself. The syntax is Hyprland's. A
setting you leave out keeps its standard value.

<!-- Made by tests/run.sh docs from Config.java and Presets.java. Edit those instead. -->

## Where it is

On the TV, in `/sdcard/Android/media/dev.archtv.launcher/`:

| | |
|---|---|
| `archtv.conf` | the settings; made the first time you save in the editor |
| `archtv.conf.bak` | the ones before the last save |
| `wallpapers/` | your pictures: .jpg, .png or .webp |
| `fonts/` | your fonts: .ttf or .otf |
| `looks/` | the looks you saved under a name |

```sh
F=/sdcard/Android/media/dev.archtv.launcher
adb pull $F/archtv.conf          # get it
adb push archtv.conf $F/         # put it back: it shows within a few seconds
adb push picture.jpg $F/wallpapers/
adb push font.ttf $F/fonts/
adb shell rm $F/archtv.conf      # back to the standard look
```

If something in the file is wrong, the TV says which line at the top of the screen, and the rest still counts.
Saving in the editor writes the file anew, so your own comments and variables don't survive that.

## An example

```ini
# comments start with #
$hot = rgb(ff6b81)

theme {
    colors = tokyo-night
    style = hypr
}

general {
    user = living-room
    gaps_out = 24
    col.active_border = $hot rgba(33ccffee) 45deg
}

decoration {
    rounding = 16
    blur {
        size = 30
    }
}

bar:position = bottom              # a section can also stand before the name

app = org.videolan.vlc, player, media
```

**Colors** are `rgb(a5b4fc)`, `rgba(a5b4fc80)`, `rgb(165, 180, 252)`, `0xffa5b4fc` or `#a5b4fc`. `yes`, `on`, `true` and `1`
mean the same. A `#` inside a text is written `##`.

**`app = package, name, kind`** renames an app or gives its dot another color. The kind is one of
`media`, `game`, `tool`, `other`, `hidden`; leave the name or the kind empty to keep it.

## Colors and styles

`theme:colors` and `theme:style` are ready-made sets. Whatever you set yourself goes on top of them.

Colors: `indigo-glass`, `arch`, `hyprland`, `catppuccin`, `tokyo-night`, `nord`, `gruvbox`, `dracula`, `rose-pine`, `forest`, `ember`, `mono`

| Style | |
|---|---|
| `glass` | frosted cards, soft corners, a glow |
| `tiling` | square and close together, nothing moves |
| `hypr` | round corners, thick borders, springy motion |
| `bubble` | very round, wide gaps |
| `flat` | no borders, only the selected app stands out |
| `cinema` | apps only, large |

## Every setting

### theme

Ready-made looks to start from.

| Name | Values | Standard | |
|---|---|---|---|
| `colors` | see above | `indigo-glass` | a ready-made set of colors |
| `style` | see above | `glass` | a ready-made set of gaps, borders, corners and motion |
| `name` | text |  | what the fetch card calls it; empty shows the colors' name |

### general

The name, layout, gaps and borders.

| Name | Values | Standard | |
|---|---|---|---|
| `user` | text | `archtv` | the name at the top, before the @ |
| `host` | text |  | after the @; empty shows the device's code name |
| `logo` | arch, play, star, heart, hexagon, none | `arch` | at the top and on the fetch card |
| `layout` | left, right, none | `left` | which side the cards are on, or apps only |
| `gaps_in` | 0 to 40 | `10` | between the cards |
| `gaps_out` | 0 to 60 | `14` | around everything; raise it if the TV cuts off the edges |
| `border_size` | 0 to 6 | `1` | thickness of a normal border |
| `border_size_active` | 0 to 8 | `2` | thickness on the selected app or button |
| `col.active_border` | one or two colors and an angle | `rgb(818cf8)` | the border of what is selected |
| `col.active_border2` | a color (part of `col.active_border`) | `none` | makes the active border a gradient; none for a single color |
| `border_angle` | 0 to 345 (part of `col.active_border`) | `45` | which way the border's gradient runs |
| `col.inactive_border` | a color | `rgba(a5b4fc6b)` | the border of everything else |
| `scale` | 0.8 to 1.25 | `1` | makes everything larger or smaller |

### decoration

Corners, glass and glow.

| Name | Values | Standard | |
|---|---|---|---|
| `rounding` | 0 to 40 | `14` | how round the corners are; 0 is square |
| `inactive_opacity` | 0 to 1 | `0.55` | how much of the background a card hides |
| `active_opacity` | 0 to 1 | `0.9` | the same for what is selected |
| `blur:enabled` | yes, no | `yes` | frosted cards; shows with a picture or a drawn background |
| `blur:size` | 2 to 60 | `24` | how soft the frosting is |
| `glow:enabled` | yes, no | `yes` | a soft light around what is selected |
| `glow:range` | 1 to 20 | `4` | how far the glow reaches |
| `glow:color` | a color | `rgba(818cf84d)` | the color of the glow |
| `sheen` | yes, no | `yes` | a thin light line along the top of a card |
| `accent_bar` | yes, no | `yes` | the short bar at the top of the selected app |

### animations

How things move.

| Name | Values | Standard | |
|---|---|---|---|
| `enabled` | yes, no | `yes` | off makes every change instant |
| `speed` | 0 to 600 | `130` | milliseconds; lower is faster |
| `curve` | ease, linear, overshoot, bounce | `ease` | how a movement starts and stops |
| `focus_scale` | 1 to 1.2 | `1.045` | how much the selected app grows |
| `page` | none, fade, slide, popin | `none` | what happens when the page changes |

### colors

Each color by itself; they start from the ready-made set.

| Name | Values | Standard | |
|---|---|---|---|
| `accent` | a color | `rgb(a5b4fc)` | titles, bars and highlights |
| `background` | a color | `rgb(12131f)` | the middle of the background |
| `background_dark` | a color | `rgb(07081a)` | the dark corner, and the bar at the top |
| `surface` | a color | `rgb(1e1d2e)` | inside cards and buttons |
| `text` | a color | `rgb(cdc8e6)` | normal text |
| `text_dim` | a color | `rgb(8a86a8)` | details and hints |
| `text_bright` | a color | `rgb(e6e3f5)` | the clock and what is selected |
| `red` | a color | `rgb(e08a9e)` | warnings, and the dot of media apps |
| `orange` | a color | `rgb(efd6ad)` |  |
| `yellow` | a color | `rgb(e6c99a)` |  |
| `green` | a color | `rgb(9ccfa8)` | memory, and the network address |
| `cyan` | a color | `rgb(8cc8d8)` | storage, bluetooth, and the dot of tools |
| `blue` | a color | `rgb(8fa4ef)` |  |
| `magenta` | a color | `rgb(b9a3f0)` | the dot of games |

### background

A picture of your own, or one drawn in the theme's colors.

| Name | Values | Standard | |
|---|---|---|---|
| `type` | gradient, hills, stars, waves, grid, solid, image | `gradient` | image uses a picture from the wallpapers folder |
| `image` | a name |  | from the wallpapers folder; docs/config.md says how to copy one there |
| `dim` | 0 to 0.9 | `0.2` | darkens a picture so text stays readable |
| `blur` | 0 to 40 | `0` | softens the whole background |
| `aura` | yes, no | `yes` | soft light in the corners of the gradient |

### bar

The bar with the pages and the status.

| Name | Values | Standard | |
|---|---|---|---|
| `enabled` | yes, no | `yes` | without it, menu on "all apps" changes the page |
| `position` | top, bottom | `top` |  |
| `height` | 28 to 60 | `36` |  |
| `rounding` | 0 to 30 | `12` |  |
| `opacity` | 0 to 1 | `0.85` |  |
| `modules_left` | any of: logo name tabs | `logo name tabs` | what is on the left, in order |
| `modules_right` | any of: bluetooth ip memory cpu disk uptime os date clock | `bluetooth ip memory os clock` | what is on the right, in order |
| `separator` | text | `·` | between the modules on the right |
| `bluetooth_name` | text |  | shown instead of the Bluetooth speaker's own name |

### clock

The clock card, and the time in the bar.

| Name | Values | Standard | |
|---|---|---|---|
| `format` | 24h, 12h | `24h` |  |
| `seconds` | yes, no | `yes` | on the card |
| `size` | 24 to 90 | `50` | as large as the card has room for |
| `weight` | light, regular, bold | `light` |  |
| `date_format` | EEEE d MMMM, EEEE, MMMM d, EEE d MMM, d MMMM yyyy, yyyy-MM-dd, dd/MM/yyyy, MM/dd/yyyy | `EEEE d MMMM` |  |
| `chip` | yes, no | `yes` | the small mark that says nothing goes online |
| `greeting` | yes, no | `yes` | good morning, good evening |
| `uptime` | yes, no | `yes` | how long the TV device has been on |

### cards

What is beside the apps.

| Name | Values | Standard | |
|---|---|---|---|
| `show` | any of: clock fetch btop | `clock fetch btop` | which cards, from top to bottom |
| `width` | 22 to 50 | `34` | percent of the screen |
| `fetch_rows` | any of: os android host kernel res abi memory disk packages uptime ip | `os host kernel res abi memory disk packages` | the lines on the fetch card |
| `fetch_logo` | yes, no | `yes` | the logo on the fetch card |
| `swatches` | yes, no | `yes` | the theme's colors at the bottom of the fetch card |

### apps

The apps on the home page.

| Name | Values | Standard | |
|---|---|---|---|
| `columns` | 2 to 7 | `4` | apps in a row |
| `rows` | 1 to 5 | `3` | rows of apps |
| `gap` | 0 to 30 | `6` |  |
| `art` | banner, icon | `banner` | wide banners where an app has one, or icons only |
| `labels` | yes, no | `yes` | the app's name under its picture |
| `lowercase` | yes, no | `yes` | off shows names as the apps write them |
| `dots` | yes, no | `yes` | red for media, magenta for games, cyan for tools |
| `header` | yes, no | `yes` | the line above the apps |
| `title` | text | `launch` |  |
| `pins` | text |  | package names to pin on a new install; empty takes the installed apps |

### drawer

The page with all apps.

| Name | Values | Standard | |
|---|---|---|---|
| `columns` | 3 to 8 | `5` | apps in a row |
| `height` | 60 to 160 | `88` |  |
| `gap` | 0 to 30 | `8` |  |
| `footer` | yes, no | `yes` | the selected app's package name |

### dock

The buttons under the apps.

| Name | Values | Standard | |
|---|---|---|---|
| `enabled` | yes, no | `yes` |  |
| `buttons` | any of: settings bluetooth network apps display accessibility amazon theme | `settings bluetooth network apps theme` | which buttons, in order |
| `height` | 34 to 70 | `46` |  |

### font

The letters.

| Name | Values | Standard | |
|---|---|---|---|
| `family` | a name | `JetBrains Mono` | also takes .ttf and .otf files from the fonts folder |
| `scale` | 0.8 to 1.25 | `1` | of the text only |

### misc

Everything else.

| Name | Values | Standard | |
|---|---|---|---|
| `start_page` | home, apps, sys | `home` | the page after a start |
| `cursor_size` | 0.5 to 2.5 | `1` | with a mouse or an air remote |
| `setup` | yes, no | `yes` | shows the setup once on a new install |
| `tip` | text |  | a note of your own at the bottom of the sys page |
