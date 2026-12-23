The SVG sources of the icons this fork ships live here.

Each file needs an entry in IconPack/metadata.json: that entry is what gives it a name,
an Id and a background colour, and GenerateIconPackTask refuses to build without the
directory. A fill on the <path> itself is read; a CSS <style> class is not.
A metadata entry whose Source file is missing is skipped with a log line, so a dead entry
does not break the build - it just never shows up in the picker. Keep the list to the files
that exist.

Credits, per the licences of the projects the artwork comes from:
  Mochy.svg   the Mochy-Music launcher mark
              (c) the Mochy-Music authors - https://github.com/realidkroo/Mochy-Music
              GPL-3.0, the same licence as this app

The built-in launcher icon is this app's own artwork: the original pink-note mark, restored in
v2.5 and covered by the repository's GPL-3.0 licence. No third-party mark ships as the default.
The Apple glyph pair an earlier pass generated was reverted and the N-Keyboard mark it came from
is not used anywhere in the build - do not reintroduce it.
