### What changed in v2.5
December 20, 2026

- The mini player no longer steps over the last setting, and the empty band that used to sit under it is gone — the row and the page travel on one animation, so one cannot move without the other.
- The mini player can no longer disappear on Home: a drifting navigation bar is not allowed to carry the row off the screen, and the hide state now heals itself instead of waiting for a restart.
- Infinity keeps six songs ahead instead of three, and re-seeds from the song that is playing, so a long session drifts with the listener instead of circling the first track.
- One artist can no longer come back three songs later: the artist cap now drops what it rejects instead of moving it to the back, and it counts what the queue already holds.
- A song added by Infinity that is skipped within thirty seconds cools its artist down for half an hour, and that memory survives closing the app.
- A new recommendation layer ranks what the radio offers: artist affinity from your own history, era continuity with the current song, discovery value and freshness. Building a profile for a week, a month and half a year, weighted by how much of each song you actually finished.
- Variety: one album may take two slots in a window of ten, and about a third of each batch is kept for artists you have never played.
- Downloads and local files now keep playing when the queue runs out, or when there is no connection at all — the queue fills from your library and keeps every rule the online path keeps.
- Sharing a log no longer fails silently: it says what went wrong and falls back to sending the text.
- Three songs are kept preloaded instead of one, which cut the wait before a song starts from about 0.9s to about 0.6s on a measured device.
- Builds are faster and the endless queue now says in the log exactly what it kept, dropped and ranked.
