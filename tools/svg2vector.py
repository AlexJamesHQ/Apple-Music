#!/usr/bin/env python3
"""Minimal SVG (Ionicons-style) -> Android VectorDrawable converter.

Handles the element set Ionicons uses: path, line, polyline, polygon, circle, rect.
Fills default to transparent when a stroke is present, which matches how the
app's existing line icons are drawn.
"""
import re
import xml.etree.ElementTree as ET

SVG_NS = "{http://www.w3.org/2000/svg}"


def _style(el):
    """Merge style="a:b;c:d" with the element's own attributes."""
    attrs = {k: v for k, v in el.attrib.items()}
    for part in (attrs.pop("style", "") or "").split(";"):
        if ":" in part:
            k, v = part.split(":", 2)[:2]
            attrs[k.strip()] = v.strip()
    return attrs


def _num(v, default=0.0):
    if v is None:
        return default
    m = re.match(r"-?\d*\.?\d+", str(v).strip())
    return float(m.group(0)) if m else default


def _circle_path(cx, cy, r):
    return (
        f"M{cx - r},{cy}a{r},{r} 0 1,0 {2 * r},0a{r},{r} 0 1,0 {-2 * r},0Z"
    )


def _rect_path(x, y, w, h, rx):
    if rx <= 0:
        return f"M{x},{y}h{w}v{h}h{-w}Z"
    return (
        f"M{x + rx},{y}h{w - 2 * rx}a{rx},{rx} 0 0 1 {rx},{rx}v{h - 2 * rx}"
        f"a{rx},{rx} 0 0 1 {-rx},{rx}h{-(w - 2 * rx)}a{rx},{rx} 0 0 1 {-rx},{-rx}"
        f"v{-(h - 2 * rx)}a{rx},{rx} 0 0 1 {rx},{-rx}Z"
    )


def svg_to_paths(svg_text):
    """Returns (viewport_size, [(pathData, filled, stroke_width, has_stroke)])."""
    root = ET.fromstring(svg_text)
    vb = root.get("viewBox") or "0 0 512 512"
    viewport = _num(vb.split()[2], 512.0)

    out = []
    for el in root.iter():
        tag = el.tag.replace(SVG_NS, "")
        if tag not in {"path", "line", "polyline", "polygon", "circle", "rect"}:
            continue
        a = _style(el)
        fill = (a.get("fill") or "").lower()
        stroke = (a.get("stroke") or "").lower()
        sw = _num(a.get("stroke-width"), 0.0)
        filled = fill not in {"none", "transparent"}
        has_stroke = stroke not in {"", "none", "transparent"} and sw > 0

        d = None
        if tag == "path":
            d = a.get("d")
        elif tag == "line":
            d = f"M{_num(a.get('x1'))},{_num(a.get('y1'))}L{_num(a.get('x2'))},{_num(a.get('y2'))}"
        elif tag in {"polyline", "polygon"}:
            pts = [p for p in re.split(r"[\s,]+", (a.get("points") or "").strip()) if p]
            if len(pts) >= 4:
                coords = [f"{pts[i]},{pts[i + 1]}" for i in range(0, len(pts) - 1, 2)]
                d = "M" + "L".join(coords) + ("Z" if tag == "polygon" else "")
        elif tag == "circle":
            d = _circle_path(_num(a.get("cx")), _num(a.get("cy")), _num(a.get("r")))
        elif tag == "rect":
            d = _rect_path(
                _num(a.get("x")), _num(a.get("y")),
                _num(a.get("width")), _num(a.get("height")), _num(a.get("rx")),
            )
        if not d:
            continue
        out.append((d, filled, sw, has_stroke))
    return viewport, out


def to_vector_drawable(svg_text, size_dp=24, tint_attr=None):
    viewport, paths = svg_to_paths(svg_text)
    if not paths:
        raise ValueError("no drawable paths found")
    head = [
        '<?xml version="1.0" encoding="utf-8"?>',
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        f'    android:width="{size_dp}dp"',
        f'    android:height="{size_dp}dp"',
        f'    android:viewportWidth="{viewport:g}"',
        f'    android:viewportHeight="{viewport:g}"',
    ]
    if tint_attr:
        head.append(f'    android:tint="{tint_attr}"')
    head.append(">")
    body = []
    for d, filled, sw, has_stroke in paths:
        attrs = []
        if filled:
            attrs.append('        android:fillColor="@android:color/white"')
        else:
            attrs.append('        android:fillColor="@android:color/transparent"')
        if has_stroke:
            attrs.append('        android:strokeColor="@android:color/white"')
            attrs.append(f'        android:strokeWidth="{sw:g}"')
            attrs.append('        android:strokeLineCap="round"')
            attrs.append('        android:strokeLineJoin="round"')
        attrs.append(f'        android:pathData="{d}"')
        body.append("    <path\n" + "\n".join(attrs) + " />")
    return "\n".join(head) + "\n" + "\n".join(body) + "\n</vector>\n"


if __name__ == "__main__":
    import sys
    print(to_vector_drawable(open(sys.argv[1], encoding="utf-8").read()))
