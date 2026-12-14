# Vynify design system

Dark, minimal, content-first, in the spirit of modern music streaming apps, with a warm **retro
vinyl** accent (amber + rust on cream) instead of a neon brand color.

Everything lives in `app/src/main/java/com/vynify/app/ui/`:

| Layer | Package | Rule |
|---|---|---|
| Tokens | `ui/theme` | The only place raw values (hex colors, dp, sp) may appear |
| Components | `ui/components` | Built only from tokens; reusable, stateless |
| Screens | `ui/screens` | Built from components + tokens; no raw values |
| State | `ui/state` | ViewModels; no Compose UI code |

## Using it

```kotlin
VynifyTheme {                       // wraps the app once, in MainActivity
    Text("Hi", style = VynifyTheme.type.title, color = VynifyTheme.colors.textPrimary)
    Spacer(Modifier.height(VynifyTheme.spacing.lg))
    Box(Modifier.clip(VynifyTheme.shapes.card).background(VynifyTheme.colors.surface))
}
```

## Tokens

### Color roles (`VynifyTheme.colors`)

| Role | Value | Use |
|---|---|---|
| `background` | `#121212` | App background |
| `surface` | `#181818` | Raised surfaces |
| `surfaceHigh` | `#282828` | Mini player, unselected chips, artwork placeholder |
| `outline` | `#3E3E3E` | Borders, inactive progress track |
| `textPrimary` | `#FFFFFF` | Titles, icons |
| `textSecondary` | `#B3B3B3` | Artist, subtitles, times |
| `textTertiary` | `#7A7A7A` | Durations, disabled |
| `accent` | `#F2A541` amber | Selected chip, current track title, dragging seek bar |
| `accentPressed` | `#C97B1E` | Pressed accent, cursor |
| `onAccent` | `#000000` | Text on accent |
| `retro` | `#D9553B` rust | Secondary brand color (icon label ring) |
| `highlight` | `#F6E7C8` cream | Retro highlight |
| `error` | `#F15E6C` | Error text |
| `playButton` / `onPlayButton` | white / black | Big round play button |
| `inputBackground` / `onInput` / `onInputHint` | white / black / `#535353` | Search field |
| `nowPlayingTint` | `#5A3A17` | Top of the Now Playing gradient |

Raw palette values sit in `Palette` (internal); never use them from UI code.

### Typography (`VynifyTheme.type`)

| Style | Size / weight | Use |
|---|---|---|
| `display` | 28 / Bold | Screen title |
| `headline` | 22 / Bold | Now Playing title |
| `title` | 18 / Bold | Empty-state titles |
| `body` | 16 / Medium | List item title, input |
| `bodySmall` | 14 / Regular | Secondary lines |
| `label` | 14 / SemiBold | Chips, mini-player title |
| `caption` | 12 / Regular | Times, durations |
| `mono` | 12 / Regular monospace | Log lines, stack frames |

### Spacing (`VynifyTheme.spacing`): 4 dp grid
`xxs 2 · xs 4 · sm 8 · md 12 · lg 16 · xl 24 · xxl 32 · xxxl 48` and `screen 16` (page margin).

### Shapes (`VynifyTheme.shapes`)
`artworkSmall 4dp · artworkLarge 8dp · card 8dp · input 6dp · pill · circle`

### Sizes (`VynifyTheme.sizes`)
`rowArtwork 52 · miniPlayerArtwork 40 · miniPlayerHeight 60 · iconSmall 20 · icon 24 · iconLarge 32 · touchTarget 48 · playButtonLarge 68 · searchFieldHeight 48 · chipHeight 32 · progressThin 2 · progressStroke 2 · albumArtwork 160 · bottomNavHeight 64 · divider 1 · yearFieldWidth 96 · dialogList 320 · dismissDrag 120` (how far Now Playing is dragged down before it closes)

## Components (`ui/components`)

| Component | What |
|---|---|
| `Artwork` | Square, center-cropped cover with note placeholder |
| `TrackRow` | Search result row: artwork, title, "Kind • Artist", duration, optional trailing action (add to / remove from playlist) |
| `SearchField` | Light rounded search input (`TextFieldState`) |
| `BottomNavBar` | Top-level navigation pinned to the bottom: icon over label, accent on the selected item, hairline above. Unlike `Chip` on purpose |
| `Chip` | Pill filter chip with optional leading icon, accent when selected (filters only, never navigation) |
| `TextInput` | Dark rounded one-line input with optional caption label, accent outline when focused, clear action (filter fields, playlist names) |
| `AppDialog` | Centered `surfaceHigh` card: title, content, right-aligned `PillButton`s |
| `Notice` | Short white pill confirmation above the mini player ("Added to Road trip") |
| `PlayButtonLarge` | White disc play/pause with loading spinner |
| `IconAction` | 48dp flat icon button; `selected` tints it accent (loop toggle) |
| `PillButton` | Rounded text button: primary white fill, or outlined |
| `SecretField` | Light rounded input for a token, hidden with a show/hide toggle |
| `YearRangeField` | Left-aligned From / To year pills shaped like `Chip` (4 digits, accent when filled, accent outline when focused), or one Year pill in single mode; clear action when a shown pill holds a year |
| `RadioGroup` | Row of radio options (ring icon + label), pick exactly one; accent ring on the selected one (year mode) |
| `SwitchRow` | On/off setting: title (label), optional description (bodySmall, secondary), switch on the right with an accent track when on; the whole row toggles (normalize volume) |
| `SelectField` | Looks like `TextInput` but picks from a list: value or placeholder, down arrow, clear action once picked (country filter) |
| `ChoiceDialog` | `AppDialog` with a search input over a list of options, "any" row first, accent on the selected one |
| `TopBar` | Back arrow + title + optional actions (add to playlist, rename, delete, reset) for screens opened over the list |
| `ListFooter` / `LoadMoreEffect` | Infinite scroll: spinner or retry row, and the near-end trigger |
| `SeekBar` | Thin seek bar + elapsed/total time |
| `LogEntryRow` | Diagnostic log entry: time + level · tag caption (error color for errors and crashes), message, monospace exception lines |
| `EmptyState` | Vinyl mark + title + message + optional action (idle / empty / error) |
| `formatDuration` | `m:ss` / `h:mm:ss` |

## Principles

1. **Black canvas, content in color.** Only artwork and the accent bring color.
2. **One accent.** Amber marks "selected" or "now"; don't use it decoratively.
3. **Hierarchy through weight and gray**, not size jumps: primary white, secondary `#B3B3B3`.
4. **Touch targets ≥ 48dp**, even when the glyph is smaller.
5. **Edge to edge.** Screens handle system-bar insets themselves.

## App icon
Adaptive icon in `res/drawable/ic_launcher_*.xml`: a black vinyl with an amber/rust label over a
cream→amber 70s sunset with stripes, plus a monochrome layer for themed icons.
`media3_notification_small_icon.xml` is the notification glyph; `ic_vinyl_mark.xml` is the in-app mark.
