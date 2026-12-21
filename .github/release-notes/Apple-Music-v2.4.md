### What changed in v2.4
December 20, 2026

- Crossfade now sounds like Vivi Music: one song fades out while the next fades in, and playback never stops between them.
- The player screen no longer goes black while a song hands over, and the hand-over no longer mutes the song it is transitioning to.
- One now-playing request per song instead of three, so scrobblers stop receiving the same track twice.
- The canvas token renews itself instead of going dead, and a canvas clip that arrived half-written no longer reaches the cache.
- A canvas clip this device cannot decode is no longer downloaded at all: the file is read while it arrives and abandoned at the first megabyte instead of the sixtieth.
- Lyrics, the next stream and the canvas lookup wait for a fade to finish, and the queue is written once instead of three times, so a song change no longer spends the frame budget on everything at once.
- A single-song Apple Music link goes straight to the add-to-playlist sheet, and an imported song is written to the YouTube Music playlist as well as the local table.
- A saved Join session link can be cleared again.
- The About screen shows the version and the build variant, without the commit hash.
