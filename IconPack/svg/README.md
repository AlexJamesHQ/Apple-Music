The SVG sources of the icons this fork ships live here.

Each file needs an entry in IconPack/metadata.json: that entry is what gives it a name,
an Id and a background colour, and GenerateIconPackTask refuses to build without the
directory. A fill on the <path> itself is read; a CSS <style> class is not.
