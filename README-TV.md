# Lissen — Android TV fork

This is a fork of [Lissen](https://github.com/GrakovNe/lissen-android), an Android
audiobook and podcast player for [Audiobookshelf](https://github.com/advplyr/audiobookshelf)
servers. The fork adds Android TV support.

This file documents only what the fork changes. For everything else about the app, read
the upstream [README](README.md).

- Changes of the fork: [CHANGELOG.md](CHANGELOG.md)
- License: [LICENSE](LICENSE) (MIT, from upstream)
- Notices of the components: [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md)

## About this fork

Read these points before you use the fork:

- **This fork exists mostly for my own use.** I add a feature when I want it on my own TV.
  The priorities follow my listening habits, not a roadmap.
- **AI tools write most of the code here.** Review the code with this in mind.
- **I am a software QA professional, not a programmer.** I am comfortable with tests,
  with the reproduction of a problem, and with an exact description of it. I am less
  comfortable with a debate about architecture, or with new code from nothing.
- **Upstream can take any of this.** If the main Lissen project wants a part of this fork,
  take it. No attribution and no coordination are necessary. I am happy to answer a
  question. But please do not expect deep technical expertise or continued support from
  me.

## How it works

**One APK, detection at run time.** There are no build flavors, no separate TV module,
and no separate TV activity. The app finds the form factor at run time and changes to the
TV layouts. The primary signal is the TV mode of `UiModeManager`. The secondary signal is
the leanback system feature. The same APK runs on a phone, a tablet, and a TV.

**A leanback-ready manifest.** The app appears in the Android TV launcher with a TV
banner. It declares leanback and touchscreen as optional. Upstream already declares
location, portrait, and Wi-Fi as optional. As a result, the app installs on a device that
has no touchscreen.

**A TV UI, and one shared base.** The TV screens are under `ui/adaptive/tv/`. They do
presentation only. They use the same ViewModels, the same playback service, and the same
data layer as the phone UI. Playback, offline downloads, and server sync do not change.

## TV features

**D-pad-first screens.** The library, the player, the login, and the settings each have a
10-foot layout with overscan-safe padding. Each control is focusable and shows a visible
focus state. There are no touch-only gestures and no bottom sheets: the TV screens use
side panels instead. Every side panel has the same look: a rounded surface on the right,
with a gap from the content. The Media3 session handles the media keys for play, pause, fast
forward, and rewind.

**Responsive layouts.** Padding, cards, side panels, and form widths follow the window
size. The TV UI thus fits other densities, split screen, and picture-in-picture. On the
standard 960×540dp TV canvas, the sizes are the original ones. Text sizes do not change.

**Library.** The library has a continue-listening row and a cover grid. A series, author,
genre, narrator, or playlist card opens a row of its items below the card. A playlist
episode opens the player at that episode. When an item is loaded, the "Now playing" button in
the header opens it, because TV has no mini player. The options button opens a side panel with
downloaded-only mode, hide finished items, grouping, and sort order. The refresh button
does the newest-wins sync (see below). Back closes the options panel, then the search, and
then moves the app to the background. An empty library shows the same message as the
phone. A search with no match shows "Nothing found".

**Long-press actions.** A long press on a book card opens a side panel for that book. This
works in the grid, in every grouping shelf, and in the continue-listening row. A long press
on a group card (series, author, genre, narrator, playlist) does nothing; a click opens its
shelf. The panel ignores the OK button until you release it after the long press, so
the press does not also click a row. The panel has:

- Play from the start.
- Start from a chapter (an episode for a podcast).
- Start from a time. Type `1.30`, `1:30`, `1:02:05`, or a number of minutes.
- Info and downloads, the same as in the player.
- More in the series, by the author, or by the narrator: a list of books to open.
- Mark as finished, remove from continue listening, and reset the progress. Reset needs a
  second, explicit step. These three are for books only, and need the server.

If the book is loaded in the player, mark as finished unloads it, and reset moves it to
0:00. A removal from continue listening cannot be undone in the app; the book comes back
when you play it again. Back goes from a sub-page to the main page, then closes the panel,
and the focus goes back to the card. A change that has started (a progress action or a
download removal) still finishes after the panel closes.

**Player.** The player has the cover, a transport row, and a seekable progress bar. Press
left or right on the focused progress bar to seek. The buttons open side panels:

- Chapters (or episodes): jump to one.
- Bookmarks: create one, jump to one, or delete one. A new bookmark gets a default title
  (chapter and time). Select Create to accept it, or move up into the field to replace it.
- Downloads: the current chapter, the next chapters (the count cycles), the remaining
  chapters, the whole item, or the entire series. Stop a download, or clear the downloads.
- Info: series, author, narrator, duration, time remaining, publisher, year, and the
  description. Series and author open a library search.
- Options: auto-skip of the intro and outro, the episode order of a podcast, and a link
  to the settings.

When a book ends, a panel suggests what to listen to next, from the same series, the same
author, or the library. If the window is too narrow, the cover hides while a panel is
open, and the buttons wrap onto a second line. Back closes the open panel.

**Login.** The server, username, and password fields move with the d-pad. The OAuth
button shows only when the TV has a browser. The Settings button opens the settings, so
you can set the connection options before you log in. The form scrolls in a small window.

**Settings.** The TV settings screen has the library choice, connection, playback, seek
time, sleep timer, appearance, download settings, downloaded items, advanced settings,
screen dimming, and logout. The library choice and logout show only after you log in.
Logout needs a second, explicit step. The deeper settings screens are the phone screens.

**Screen dimming.** The player has an optional screensaver for inactivity. After a
timeout of playback with no remote input, the screen fades to a scrim. The scrim shows the
book title, the current chapter, the position in the book with a percentage, the progress
of the chapter, and the current time in the top-right corner. The bottom-right corner
shows when the book and the chapter end, at the current playback speed, in the system
12/24-hour format ("Book ends at", "Chapter ends at"). While a sleep timer runs, a third
line ("Sleep at") shows when it stops playback: a timer for a length of time counts real
time, and an end-of-chapter timer stops with the chapter. A finished book or chapter shows
no line. The left-hand lines keep to 65% of the width, so a long title ends in "…" instead
of running under them.

A key press wakes the screen. The same key press also acts on the app, as if the scrim were
not there. A second setting dims the screen immediately when playback starts, together with
the normal timer. You configure both settings on the TV settings screen.

**Progress push on pause.** When you press pause, the app pushes the current position to
the server at once, without a message. This applies to the on-screen buttons, the remote media keys, and the
notification. Play does not sync. To get the newest position from another device, use the
library refresh.

**Newest-wins sync on refresh.** The refresh button of the library does a true two-way
progress sync before it reloads. The side that changed most recently wins. The app pulls
the server progress for each book when that progress is newer than the local copy. Thus a
downloaded book resumes at the correct position, even offline afterwards. If the book in
the player got newer server progress, the app seeks there. If it did not, the app pushes
the local position to the server as before. A podcast reconciles the position of each
episode when you open the episode.

**Replace with the server.** The button with the sync-and-! icon, next to refresh, makes
the TV match the server. It sends nothing to the server, even when the local copy is newer.
It asks first: Cancel has the first focus, and Back cancels. After you confirm:

1. A book in the player pauses, without a push.
2. An upload that has already started (offline listening or a position save) can finish,
   for up to 30 seconds. The server is read after it.
3. The TV reads the server progress and bookmarks.
4. Listening done offline that is not yet sent (the queued offline sessions) is discarded,
   so it cannot push an old position later.
5. The server copies replace the local ones. Local progress that the server does not have
   is cleared. Bookmarks that are not yet on the server are deleted. A podcast keeps its
   local progress, because the server keeps podcast progress per episode.
6. The book in the player moves to the server position.

If the server cannot be read, or an upload is still running after 30 seconds, nothing
changes and the panel shows an error. While it runs, refresh, the options panel, and the
long-press panel do nothing. It does not start while a refresh runs: the panel says so, and
you confirm again when the refresh ends. It keeps running if you leave the library.

**One progress change at a time.** The refresh sync, "Replace with the server", and the
long-press progress actions (mark as finished, reset, remove from continue listening) take
turns: one that starts while another runs waits for it. A long-press change also finishes
when you close its panel.

## Building and installing

Build the app exactly as upstream does. The build needs an Android SDK and a JDK 25 that
includes `javac`. Some Linux packages of Java 25 have no compiler. In that case, point
`JAVA_HOME` at a full JDK 25.

1. Build the debug APK:
```bash
./gradlew assembleDebug
```
2. Connect to the TV:
```bash
adb connect <tv-ip>:5555
```
3. Install the APK:
```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Relationship to upstream

The fork tracks upstream with as little friction as possible. The TV code lives in new
files. The few shared files that the fork touches are the manifest, the navigation
dispatch, the dependency lists, the English `strings.xml`, and one added method (`forceSync`)
in `PlaybackSynchronizationService`. Each one gets a small additive insertion only.
The three progress actions of the library long-press panel (mark as finished, reset, remove
from continue listening) are not in Lissen's API client. The TV code sends them itself with
the app's signed-in HTTP client, so the shared API files stay unchanged.

The changes stay in small, self-contained commits. Thus you can offer one piece upstream
on its own. This `README-TV.md` belongs to the fork. It is separate from the upstream
`README.md` on purpose.
