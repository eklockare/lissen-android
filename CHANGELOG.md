# Changelog

This file records the changes of the **Android TV fork** of Lissen. It does not repeat
the changes of the upstream project. For the upstream changes, read the
[releases of Lissen](https://github.com/GrakovNe/lissen-android/releases).

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## How this changelog works

The fork tracks the version of upstream. Each entry names the upstream version that the
fork merged.

- Each change goes into the `Unreleased` section, in the same commit as the code.
- Group each change under `Added`, `Changed`, `Fixed`, `Deprecated`, `Removed`, or
  `Security`.
- Write one line for each user-visible change. Do not record an internal refactor.
- The maintainer starts a version bump and cuts a release. At that time, rename
  `Unreleased` to the new version with its date, then open a new `Unreleased` section.

## [Unreleased]

Based on upstream Lissen 1.13.6.

### Added

- Android TV support in the same APK as the phone app. The app finds the form factor at
  run time and shows the TV screens. There are no build flavors and no separate TV
  module.
- Leanback entries in the manifest. The app appears in the Android TV launcher with a TV
  banner. Leanback and touchscreen are optional. Thus the app installs on a device that
  has no touchscreen.
- D-pad-first TV screens for the library, the player, the login, and the settings. Each
  screen has a 10-foot layout with overscan-safe padding. Each control is focusable and
  shows a visible focus state.
- An inactivity dim overlay for the TV player. After a timeout of playback with no remote
  input, the screen fades to a scrim. The scrim shows the book title, the current
  chapter, the position in the book with a percentage, the progress of the chapter, and
  the current time. The timeout and the opacity are settings.
- A setting to dim the TV screen immediately when playback starts. This setting works
  together with the inactivity timer.
- Progress push to the server on TV pause. Pause pushes the current position at once.
  This applies to the on-screen buttons, the remote media keys, and the notification.
  Play does not sync.
- A newest-wins two-way progress sync on the TV library refresh. The refresh gets all
  server progress first. Then it writes the newer server entries into the local cache.
  Then it seeks the loaded book if the server progress is newer. Then it pushes the local
  position to the server.
- A spinner on the TV library refresh button while the refresh runs.
- `README-TV.md`, which documents the fork.
- TV library groups: series, author, genre, narrator, and playlist cards open a row of
  their items below the card.
- A TV library options panel: downloaded only, hide finished, grouping, and sort order.
- TV player panels for bookmarks, downloads (including the entire series), item details,
  and auto-skip of the intro and outro and the podcast episode order.
- A bookmark title on TV that starts as the default title. Accept it or replace it.
- A "finished listening" suggestion panel in the TV player.
- A "Now playing" button in the TV library header, which opens the loaded item. TV has
  no mini player.
- The TV library asks for the notification permission, as the phone library does.
- A "Nothing found" message for a TV library search with no results.
- "Ends at" times on the TV dim screen, bottom right: when the book and the chapter end at
  the current playback speed, and when a running sleep timer stops playback.
- A "Replace with the server" button in the TV library header, next to refresh. After a
  confirm step, it copies the server progress and bookmarks to the TV and sends nothing to
  the server. Local progress that the server does not have is cleared, and bookmarks not
  yet on the server are deleted. Queued offline listening sessions are discarded. An upload
  already in flight finishes first. A book in the player pauses and moves to the server
  position. It does not start during a refresh, and the panel says so.
- The TV refresh sync, "Replace with the server", and the long-press progress actions take
  turns, so two progress changes never overlap. A started change finishes even when its
  panel closes.
- A long press on a book card in the TV library opens a side panel for that book. It works
  in the grid, in every grouping shelf, and in the continue-listening row. The panel can:
  - Play from the start, or start from a chapter (an episode), or from a typed time
    (h.mm or h:mm, or a number of minutes).
  - Show the item info and the downloads.
  - List more books in the same series, by the same author, or by the same narrator.
  - Mark a book as finished, reset its progress (with a confirm step), or remove it from
    continue listening. These need the server, and are for books only.
- TV settings entries for connection, sleep timer, appearance, and download settings.
- Responsive TV layouts. Padding, cards, side panels, and form widths follow the window
  size, so the TV UI fits other densities, split screen, and picture-in-picture. Text
  sizes do not change. In the player, the cover hides while a panel is open if the window
  is too narrow, and the buttons wrap onto a second line.

### Changed

- Merged upstream Lissen 1.13.6. The TV screens use the new view models of upstream.
- The build needs a JDK 25, as upstream does.

### Removed

- The manifest entries of the fork for location, portrait, and Wi-Fi. Upstream declares
  them now.

### Fixed

- The refresh spinner of the TV library was invisible. The spinner now inherits the
  content color of the button.
- Back on the TV library closed the app. Back now closes the options panel, then the
  search, and then moves the app to the background, as on the phone.
- The search field of the TV library trapped the d-pad Up key.
- The TV library did not ask for local network access on Android 17 and later, so a
  server on the local network was unreachable there.
- The TV library showed nothing when it was empty or loading. It now shows a spinner or
  the phone's message: no playlists, no saved items, no internet connection, or an empty
  library.
- The TV player could show the previous book while the new one prepared. It also showed
  nothing when the item failed to load. It now shows a playback error.
- The TV side panels had no background and touched the content next to them. They now
  have a rounded surface, a gap from the content, and text in line with their rows.
- The long-press panel clicked its first row while OK was still held from the long press.
  It now ignores OK until the button is released.
- Closing a TV library side panel lost the d-pad focus. The focus now goes back to the
  last focused card.
- Logout in the TV settings had no confirmation. It now needs a second, explicit step.
- The TV login had no way to open the settings before login, so the connection settings
  (for example, custom headers or certificates) were not available. The login now has a
  Settings button. The library and logout rows of the TV settings show only after login.
- The TV login fields could go off the screen in a small window. The login now scrolls.

### Notes

- A key press passes through the TV dim overlay to the focused control. The key wakes the
  screen and acts on the app at the same time.
- The media keys stay with the Media3 session. The UI layer does not handle them.
