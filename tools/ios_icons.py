#!/usr/bin/env python3
"""Swap the app's line icons for iOS-style ones (Ionicons, MIT licensed).

    ./tools/ios_icons.py generate          # write app/src/main/res/drawable/ic_ios_*.xml
    ./tools/ios_icons.py apply             # rewrite R.drawable.<x> -> R.drawable.ic_ios_<x>
    ./tools/ios_icons.py preview           # build tools/ios-icons/preview.html
    ./tools/ios_icons.py revert            # undo the rewrite

`apply` only touches the scopes in APPLY_SCOPES; the mapping decides which icons
are swapped, so anything without a clean iOS equivalent keeps its current art.
"""
import glob
import html
import json
import os
import re
import sys
import urllib.request

from svg2vector import to_vector_drawable

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DRAWABLE_DIR = os.path.join(ROOT, "app/src/main/res/drawable")
CACHE = os.path.join(ROOT, "tools/ios-icons/cache")
PREFIX = "ic_ios_"

APPLY_SCOPES = [
    "app/src/main/kotlin/dev/citali/lunartune/ui/screens/settings/",
    "app/src/main/kotlin/dev/citali/lunartune/ui/menu/",
    "app/src/main/kotlin/dev/citali/lunartune/viewmodels/AboutViewModel.kt",
    "app/src/main/kotlin/dev/citali/lunartune/about/",
]

# current drawable name -> Ionicons outline name (MIT, github.com/ionic-team/ionicons)
MAPPING = {
    "account": "person-circle-outline",
    "add": "add-outline",
    "add_circle": "add-circle-outline",
    "ai": "sparkles-outline",
    "album": "albums-outline",
    "android_cell": "phone-portrait-outline",
    "animation": "sparkles-outline",
    "arrow_back": "chevron-back-outline",
    "arrow_downward": "arrow-down-outline",
    "arrow_forward": "arrow-forward-outline",
    "artist": "mic-outline",
    "auto_awesome": "sparkles-outline",
    "backup": "cloud-upload-outline",
    "bedtime": "moon-outline",
    "block": "ban-outline",
    "bluetooth": "bluetooth-outline",
    "blur_on": "aperture-outline",
    "bolt": "flash-outline",
    "bookmark": "bookmark-outline",
    "bookmark_filled": "bookmark",
    "buttons": "toggle-outline",
    "cached": "sync-outline",
    "calendar_today": "calendar-outline",
    "check": "checkmark-outline",
    "clear_all": "reorder-four-outline",
    "close": "close-outline",
    "contrast": "contrast-outline",
    "copy": "copy-outline",
    "dark_mode": "moon-outline",
    "delete": "trash-outline",
    "desktop_windows": "desktop-outline",
    "discord": "logo-discord",
    "discover_tune": "radio-outline",
    "done": "checkmark-done-outline",
    "download": "download-outline",
    "drag_handle": "reorder-two-outline",
    "edit": "create-outline",
    "equalizer": "options-outline",
    "error": "alert-circle-outline",
    "expand_less": "chevron-up-outline",
    "expand_more": "chevron-down-outline",
    "experiment": "flask-outline",
    "fast_forward": "play-skip-forward-outline",
    "favorite": "heart-outline",
    "favorite_border": "heart-outline",
    "filter_alt": "funnel-outline",
    "fire": "flame-outline",
    "format_paint": "color-fill-outline",
    "github": "logo-github",
    "gradient": "color-palette-outline",
    "graphic_eq": "stats-chart-outline",
    "grid_view": "grid-outline",
    "hide_image": "eye-off-outline",
    "history": "time-outline",
    "home_outlined": "home-outline",
    "image": "image-outline",
    "info": "information-circle-outline",
    "input": "log-in-outline",
    "integration": "extension-puzzle-outline",
    "join": "enter-outline",
    "language": "globe-outline",
    "leave": "exit-outline",
    "library_add": "add-circle-outline",
    "library_add_check": "checkmark-circle-outline",
    "library_music": "musical-notes-outline",
    "link": "link-outline",
    "location_on": "location-outline",
    "lock": "lock-closed-outline",
    "login": "log-in-outline",
    "logout": "log-out-outline",
    "lyrics": "musical-notes-outline",
    "manage_search": "search-outline",
    "more_vert": "ellipsis-vertical-outline",
    "multi_user": "people-outline",
    "music_note": "musical-note-outline",
    "nav_bar": "menu-outline",
    "navigate_next": "chevron-forward-outline",
    "new_release": "sparkles-outline",
    "offline": "cloud-offline-outline",
    "palette": "color-palette-outline",
    "password": "key-outline",
    "pause": "pause-outline",
    "person": "person-outline",
    "play": "play-outline",
    "playlist_import": "cloud-download-outline",
    "playlist_play": "play-circle-outline",
    "queue_music": "list-outline",
    "radio": "radio-outline",
    "radio_button_checked": "radio-button-on-outline",
    "radio_button_unchecked": "radio-button-off-outline",
    "remove": "remove-outline",
    "repeat_on": "repeat-outline",
    "replay": "refresh-outline",
    "restore": "arrow-undo-outline",
    "screenshot": "scan-outline",
    "search": "search-outline",
    "security": "shield-checkmark-outline",
    "select_all": "checkbox-outline",
    "settings": "settings-outline",
    "share": "share-outline",
    "shuffle": "shuffle-outline",
    "skip_next": "play-skip-forward-outline",
    "skip_previous": "play-skip-back-outline",
    "sliders": "options-outline",
    "slow_motion_video": "videocam-outline",
    "snippet_folder": "folder-open-outline",
    "speed": "speedometer-outline",
    "stats": "stats-chart-outline",
    "status": "pulse-outline",
    "storage": "server-outline",
    "style": "color-palette-outline",
    "subscribe": "person-add-outline",
    "subscribed": "checkmark-circle-outline",
    "swipe": "swap-horizontal-outline",
    "sync": "sync-outline",
    "text_fields": "text-outline",
    "timer": "timer-outline",
    "token": "key-outline",
    "translate": "language-outline",
    "trending_up": "trending-up-outline",
    "tune": "options-outline",
    "update": "cloud-download-outline",
    "vibration": "pulse-outline",
    "visibility_off": "eye-off-outline",
    "volume_down": "volume-low-outline",
    "volume_medium": "volume-medium-outline",
    "volume_mute": "volume-mute-outline",
    "volume_off": "volume-mute-outline",
    "volume_up": "volume-high-outline",
    "waves": "water-outline",
    "website": "globe-outline",
    "wifi_proxy": "wifi-outline",
}

ICON_URL = "https://raw.githubusercontent.com/ionic-team/ionicons/main/src/svg/{}.svg"


def fetch_svg(ionicon):
    os.makedirs(CACHE, exist_ok=True)
    cached = os.path.join(CACHE, ionicon + ".svg")
    if os.path.isfile(cached):
        return open(cached, encoding="utf-8").read()
    with urllib.request.urlopen(ICON_URL.format(ionicon), timeout=30) as r:
        data = r.read().decode("utf-8")
    open(cached, "w", encoding="utf-8").write(data)
    return data


def cmd_generate():
    ok, failed = 0, []
    for plain in sorted(MAPPING):
        ionicon = MAPPING[plain]
        target = os.path.join(DRAWABLE_DIR, PREFIX + plain + ".xml")
        try:
            xml = to_vector_drawable(fetch_svg(ionicon))
        except Exception as exc:  # noqa: BLE001 - report and continue
            failed.append((plain, ionicon, str(exc)))
            continue
        open(target, "w", encoding="utf-8").write(xml)
        ok += 1
    print(f"generated {ok} drawables under app/src/main/res/drawable/{PREFIX}*.xml")
    if failed:
        print("FAILED:")
        for plain, ionicon, err in failed:
            print(f"  {plain:<24} {ionicon:<34} {err}")


def _scoped_files():
    files = []
    for scope in APPLY_SCOPES:
        path = os.path.join(ROOT, scope)
        if os.path.isfile(path):
            files.append(path)
        else:
            for base, _dirs, names in os.walk(path):
                files.extend(
                    os.path.join(base, n) for n in names if n.endswith(".kt")
                )
    return files


def cmd_apply_global(names, revert=False):
    """Swap (or revert) only the listed icon names, everywhere in app/src."""
    existing = set(os.listdir(DRAWABLE_DIR))
    selected = [n for n in names if (PREFIX + n + ".xml") in existing or revert]
    unknown = [n for n in names if n not in selected]
    if unknown:
        print("not generated yet (run generate first):", ", ".join(sorted(unknown)))
    if not selected:
        return
    pattern = re.compile(r"R\.drawable\.(" + "|".join(sorted(selected, key=len, reverse=True)) + r")\b")
    files = glob.glob(os.path.join(ROOT, "app/src/**/*.kt"), recursive=True)
    changed = 0
    for f in files:
        src = open(f, encoding="utf-8").read()
        if revert:
            out = re.sub(r"R\.drawable\." + PREFIX + r"(" + "|".join(selected) + r")\b", r"R.drawable.\1", src)
        else:
            out = pattern.sub(lambda m: "R.drawable." + PREFIX + m.group(1), src)
        if out != src:
            open(f, "w", encoding="utf-8").write(out)
            changed += 1
    print(f"{'reverted' if revert else 'swapped'} {len(selected)} icon types in {changed} files (app-wide)")


def cmd_apply(revert=False):
    existing = set(os.listdir(DRAWABLE_DIR))
    names = [
        n for n in MAPPING
        if (PREFIX + n + ".xml") in existing or revert
    ]
    pattern = re.compile(r"R\.drawable\.(" + "|".join(sorted(names, key=len, reverse=True)) + r")\b")
    changed = 0
    for f in _scoped_files():
        src = open(f, encoding="utf-8").read()
        if revert:
            out = re.sub(r"R\.drawable\." + PREFIX + r"([a-z0-9_]+)\b", r"R.drawable.\1", src)
        else:
            out = pattern.sub(lambda m: "R.drawable." + PREFIX + m.group(1), src)
        if out != src:
            open(f, "w", encoding="utf-8").write(out)
            changed += 1
    verb = "reverted" if revert else "swapped"
    print(f"{verb} icons in {changed} files ({len(names)} icon types)")


def cmd_preview():
    """Side-by-side sheet: the current drawable vs the iOS replacement."""
    out = os.path.join(ROOT, "tools/ios-icons/preview.html")

    def current_svg(name):
        p = os.path.join(DRAWABLE_DIR, name + ".xml")
        if not os.path.isfile(p):
            return None
        xml = open(p, encoding="utf-8").read()
        vw = re.search(r'viewportWidth="([\d.]+)"', xml)
        vh = re.search(r'viewportHeight="([\d.]+)"', xml)
        paths = re.findall(r"<path\b(.*?)/>", xml, re.S)
        body = []
        for attrs in paths:
            d = re.search(r'pathData="(.*?)"', attrs, re.S)
            if not d:
                continue
            sw = re.search(r'strokeWidth="([\d.]+)"', attrs)
            color = "#e6e6f0"
            fill = "none" if "transparent" in attrs else color
            stroke = f'stroke="{color}" stroke-width="{sw.group(1)}" stroke-linecap="round" stroke-linejoin="round"' if sw else ""
            body.append(f'<path d="{html.escape(d.group(1))}" fill="{fill}" {stroke}/>')
        if not body:
            return None
        w = vw.group(1) if vw else "24"
        h = vh.group(1) if vh else "24"
        return f'<svg viewBox="0 0 {w} {h}" width="30" height="30">{"".join(body)}</svg>'

    def ios_svg(name):
        p = os.path.join(DRAWABLE_DIR, PREFIX + name + ".xml")
        if not os.path.isfile(p):
            return None
        xml = open(p, encoding="utf-8").read()
        paths = re.findall(r"<path\b(.*?)/>", xml, re.S)
        body = []
        for attrs in paths:
            d = re.search(r'pathData="(.*?)"', attrs, re.S)
            if not d:
                continue
            sw = re.search(r'strokeWidth="([\d.]+)"', attrs)
            color = "#e6e6f0"
            fill = "none" if "transparent" in attrs else color
            stroke = f'stroke="{color}" stroke-width="{sw.group(1)}" stroke-linecap="round" stroke-linejoin="round"' if sw else ""
            body.append(f'<path d="{html.escape(d.group(1))}" fill="{fill}" {stroke}/>')
        return f'<svg viewBox="0 0 512 512" width="30" height="30">{"".join(body)}</svg>'

    rows = []
    for name in sorted(MAPPING):
        cur, new = current_svg(name), ios_svg(name)
        if not new:
            continue
        rows.append(f"""
      <div class="cell">
        <div class="pair">
          <div class="icon old">{cur or '<span class="na">—</span>'}</div>
          <div class="arrow">→</div>
          <div class="icon new">{new}</div>
        </div>
        <div class="name">{name}</div>
        <div class="src">{MAPPING[name]}</div>
      </div>""")

    doc = f"""<!doctype html>
<html><head><meta charset="utf-8"><title>iOS icon swap · Apple Music</title>
<style>
 body {{ background:#14141b; color:#e6e6f0; font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif; margin:0; padding:28px; }}
 h1 {{ font-size:20px; font-weight:600; margin:0 0 4px; }}
 p.sub {{ color:#9a9aab; font-size:13px; margin:0 0 22px; }}
 .grid {{ display:grid; grid-template-columns:repeat(auto-fill,minmax(150px,1fr)); gap:10px; }}
 .cell {{ background:#1c1c26; border:1px solid #2a2a38; border-radius:14px; padding:12px 10px; text-align:center; }}
 .pair {{ display:flex; align-items:center; justify-content:center; gap:8px; margin-bottom:8px; }}
 .icon {{ width:38px; height:38px; display:flex; align-items:center; justify-content:center; border-radius:10px; }}
 .icon.old {{ background:#232331; opacity:.55; }}
 .icon.new {{ background:#2b2440; box-shadow:inset 0 0 0 1px #4b3f76; }}
 .arrow {{ color:#5d5d70; font-size:12px; }}
 .name {{ font-size:11px; color:#c9c9d6; word-break:break-all; }}
 .src {{ font-size:10px; color:#6f6f85; margin-top:2px; word-break:break-all; }}
 .na {{ color:#5d5d70; font-size:11px; }}
</style></head><body>
  <h1>iOS-style icon swap · {len(rows)} icons</h1>
  <p class="sub">Left = current icon, right = iOS style (Ionicons, MIT). These go into Settings, About and the overflow menu.</p>
  <div class="grid">{"".join(rows)}</div>
</body></html>"""
    open(out, "w", encoding="utf-8").write(doc)
    print(f"wrote {out} ({len(rows)} icons)")


if __name__ == "__main__":
    cmd = sys.argv[1] if len(sys.argv) > 1 else "generate"
    if cmd == "generate":
        cmd_generate()
    elif cmd == "apply":
        rest = [a for a in sys.argv[2:] if not a.startswith("--")]
        if "--global" in sys.argv or rest:
            if not rest:
                print("name the icons to swap, e.g. apply --global volume_up volume_off")
                sys.exit(1)
            cmd_apply_global(rest)
        else:
            cmd_apply()
    elif cmd == "revert":
        rest = [a for a in sys.argv[2:] if not a.startswith("--")]
        if "--global" in sys.argv and rest:
            cmd_apply_global(rest, revert=True)
        else:
            cmd_apply(revert=True)
    elif cmd == "preview":
        cmd_preview()
    else:
        print(__doc__)
        sys.exit(1)
