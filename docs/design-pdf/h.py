# -*- coding: utf-8 -*-
"""Helpers for the chapter modules: real code excerpts (read from the source tree at build time),
callouts, tables and inline SVG diagrams."""
import html, os, re
from pygments.lexers import get_lexer_by_name
from pygments.token import STANDARD_TYPES

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
SHORT = [
    ("common/src/main/java/tw/com/c_trec/rtmr/", "rtmr/"),
    ("common/src/main/kotlin/tw/com/c_trec/rtmr/", "rtmr/(kt) "),
    ("common/src/main/java/", "common/"),
    ("common/src/main/kotlin/", "common/(kt) "),
    ("common/src/dev/java/tw/com/c_trec/rtmr/", "dev/rtmr/"),
    ("fabric/src/main/java/tw/com/c_trec/rtmr/", "fabric/rtmr/"),
    ("forge/src/main/java/tw/com/c_trec/rtmr/", "forge/rtmr/"),
]
USED_SOURCES = []  # (path, a, b) for the build report
_code_no = [0]
_fig_no = [0]


def e(s):
    return html.escape(s, quote=False)


def short(path):
    for a, b in SHORT:
        if path.startswith(a):
            return b + path[len(a):]
    return path


def _lexer(path, lang=None):
    if lang:
        return get_lexer_by_name(lang)
    ext = os.path.splitext(path)[1]
    return get_lexer_by_name({".java": "java", ".kt": "kotlin", ".gradle": "groovy", ".json": "json",
                              ".fsh": "glsl", ".vsh": "glsl", ".glsl": "glsl", ".sh": "bash",
                              ".properties": "properties", ".toml": "toml", ".py": "python"}.get(ext, "text"))


def _tok_class(tt):
    while tt not in STANDARD_TYPES and tt.parent is not None:
        tt = tt.parent
    return STANDARD_TYPES.get(tt, "")


def read_lines(path):
    with open(os.path.join(ROOT, path), encoding="utf-8") as f:
        return f.read().split("\n")


def find_line(path, pattern, start=1):
    """1-based line number of the first line matching the regex (from start)"""
    lines = read_lines(path)
    rx = re.compile(pattern)
    for i in range(start - 1, len(lines)):
        if rx.search(lines[i]):
            return i + 1
    raise ValueError("pattern %r not found in %s" % (pattern, path))


def code(path, a, b=None, notes=None, title=None, lang=None, mark=None, until=None):
    """A real excerpt of path, lines a..b (1-based, inclusive). a / b may be ints or regexes (first match;
    b searched from a). notes: {line: explanation} with real line numbers (or (regex, text) pairs)."""
    if isinstance(a, str):
        a = find_line(path, a)
    if b is None and until is not None:
        b = find_line(path, until, a)
    if isinstance(b, str):
        b = find_line(path, b, a)
    if b is None:
        b = a
    lines = read_lines(path)
    assert 1 <= a <= b <= len(lines), (path, a, b, len(lines))
    # notes keyed by regex -> line
    nmap = {}
    for k, v in (notes or {}).items() if isinstance(notes, dict) else (notes or []):
        if isinstance(k, str):
            k = find_line(path, k, a)
        assert a <= k <= b, (path, k, a, b, v)
        nmap[k] = v
    marks = set(nmap) | set(mark or [])
    # drop common indentation
    seg = lines[a - 1:b]
    ind = min((len(l) - len(l.lstrip(" \t")) for l in seg if l.strip()), default=0)
    seg = [l[ind:] if l.strip() else "" for l in seg]
    src = "\n".join(seg) + "\n"
    out_lines = [[]]
    for tt, val in _lexer(path, lang).get_tokens(src):
        cls = _tok_class(tt)
        parts = val.split("\n")
        for i, p in enumerate(parts):
            if i > 0:
                out_lines.append([])
            if p:
                out_lines[-1].append('<span class="%s">%s</span>' % (cls, e(p)) if cls else e(p))
    out_lines = out_lines[:len(seg)]
    _code_no[0] += 1
    USED_SOURCES.append((path, a, b))
    rows = []
    for i, parts in enumerate(out_lines):
        n = a + i
        cls = ' class="mk"' if n in marks else ""
        badge = '<i class="nb">%d</i>' % n if n in nmap else ""
        rows.append('<tr%s><td class="ln">%d</td><td class="cd">%s%s</td></tr>' % (cls, n, "".join(parts) or "&#8203;", badge))
    cap = title or ""
    h = ['<figure class="code">',
         '<figcaption><span class="cno">程式 %d</span><span class="cpath">%s:%d–%d</span>%s</figcaption>' % (
             _code_no[0], e(short(path)), a, b, ('<span class="ctitle">' + e(cap) + '</span>') if cap else ""),
         '<table class="src">' + "".join(rows) + '</table>']
    if nmap:
        h.append('<dl class="notes">')
        for n in sorted(nmap):
            h.append('<dt>L%d</dt><dd>%s</dd>' % (n, nmap[n]))
        h.append('</dl>')
    h.append('</figure>')
    return "\n".join(h)


def callout(kind, body, title=None):
    label = {"why": "為什麼", "how": "原理", "run": "如何運作", "note": "注意", "risk": "風險與限制",
             "test": "測試", "result": "量測結果", "cfg": "設定與開關", "tip": "補充"}[kind]
    return '<div class="co co-%s"><div class="co-h">%s%s</div><div class="co-b">%s</div></div>' % (
        kind, label, (' · ' + title) if title else "", body)


def why(b, t=None): return callout("why", b, t)
def how(b, t=None): return callout("how", b, t)
def run(b, t=None): return callout("run", b, t)
def note(b, t=None): return callout("note", b, t)
def risk(b, t=None): return callout("risk", b, t)
def test(b, t=None): return callout("test", b, t)
def result(b, t=None): return callout("result", b, t)
def cfg(b, t=None): return callout("cfg", b, t)
def tip(b, t=None): return callout("tip", b, t)


def table(head, rows, cls="", widths=None):
    h = ['<table class="tb %s">' % cls]
    if widths:
        h.append("<colgroup>" + "".join('<col style="width:%s">' % w for w in widths) + "</colgroup>")
    h.append("<thead><tr>" + "".join("<th>%s</th>" % c for c in head) + "</tr></thead><tbody>")
    for r in rows:
        h.append("<tr>" + "".join("<td>%s</td>" % c for c in r) + "</tr>")
    h.append("</tbody></table>")
    return "\n".join(h)


def ul(items):
    return "<ul>" + "".join("<li>%s</li>" % i for i in items) + "</ul>"


def ol(items):
    return "<ol>" + "".join("<li>%s</li>" % i for i in items) + "</ol>"


def c(s):
    """inline code"""
    return "<code>%s</code>" % e(s)


# ---------------------------------------------------------------- SVG diagrams
PAL = {
    "blue": ("#e3eefb", "#2f6fb5"), "green": ("#e2f4e8", "#2e8b57"), "orange": ("#fdeedd", "#d9822b"),
    "purple": ("#efe7fa", "#7b4fc0"), "gray": ("#eef0f2", "#6b7785"), "red": ("#fbe5e5", "#c0392b"),
    "teal": ("#dff3f3", "#1f8a8a"), "yellow": ("#fdf6d8", "#b8961a"),
}


def _tw(s, size):
    w = 0.0
    for ch in s:
        o = ord(ch)
        if o > 0x2E80:
            w += size
        elif ch in "il.,:;|!'`":
            w += size * 0.3
        elif ch.isupper() or ch in "mwMW@#%":
            w += size * 0.68
        else:
            w += size * 0.55
    return w


def _wrap(s, width, size):
    out = []
    for para in s.split("\n"):
        cur = ""
        toks = []
        for tok in re.findall(r"[A-Za-z0-9_#.$/()\[\]<>=+\-*:'\"@]+|\s+|.", para):
            # an identifier wider than the box: break after # . / or between camel-case words
            while _tw(tok, size) > width and len(tok) > 1:
                cut = 0
                for i in range(1, len(tok)):
                    if _tw(tok[:i], size) > width:
                        break
                    if tok[i - 1] in "#./_" or (tok[i].isupper() and tok[i - 1].islower()):
                        cut = i
                if cut == 0:
                    cut = max(1, i - 1)
                toks.append(tok[:cut])
                tok = tok[cut:]
            toks.append(tok)
        for tok in toks:
            if _tw(cur + tok, size) > width and cur.strip():
                out.append(cur.rstrip())
                cur = tok.lstrip()
            else:
                cur += tok
        out.append(cur.rstrip())
    return out


def _text(x, y, s, size, color="#1d2733", weight="normal", anchor="middle", width=None, family=None, lh=1.25):
    lines = _wrap(s, width, size) if width else s.split("\n")
    fam = ' font-family="%s"' % family if family else ""
    y0 = y - (len(lines) - 1) * size * lh / 2
    t = ['<text x="%.1f" y="%.1f" font-size="%.1f" fill="%s" font-weight="%s" text-anchor="%s" dominant-baseline="middle"%s>' % (
        x, y0, size, color, weight, anchor, fam)]
    for i, l in enumerate(lines):
        t.append('<tspan x="%.1f" dy="%s">%s</tspan>' % (x, "0" if i == 0 else "%.1f" % (size * lh), e(l)))
    t.append("</text>")
    return "".join(t), len(lines)


def _box(x, y, w, h, title, sub=None, color="blue", r=6, tsize=11, ssize=8.5):
    fill, stroke = PAL[color]
    s = ['<rect x="%.1f" y="%.1f" width="%.1f" height="%.1f" rx="%d" fill="%s" stroke="%s" stroke-width="1.2"/>' % (x, y, w, h, r, fill, stroke)]
    if sub:
        tl = len(_wrap(title, w - 12, tsize))
        sl = len(_wrap(sub, w - 12, ssize))
        tot = tl * tsize * 1.25 + sl * ssize * 1.25 + 3
        ty = y + h / 2 - tot / 2 + tl * tsize * 1.25 / 2
        sy = ty + tl * tsize * 1.25 / 2 + 3 + sl * ssize * 1.25 / 2
        s.append(_text(x + w / 2, ty, title, tsize, stroke, "bold", width=w - 12)[0])
        s.append(_text(x + w / 2, sy, sub, ssize, "#36414d", width=w - 12, family="Consolas, Microsoft JhengHei")[0])
    else:
        s.append(_text(x + w / 2, y + h / 2, title, tsize, stroke, "bold", width=w - 12)[0])
    return "".join(s)


ARROW_DEFS = ('<defs><marker id="ah" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">'
              '<path d="M0,0 L10,5 L0,10 z" fill="#55606d"/></marker></defs>')


def _arrow(x1, y1, x2, y2, label=None, dashed=False, color="#55606d"):
    d = ' stroke-dasharray="4 3"' if dashed else ""
    s = '<line x1="%.1f" y1="%.1f" x2="%.1f" y2="%.1f" stroke="%s" stroke-width="1.3" marker-end="url(#ah)"%s/>' % (x1, y1, x2, y2, color, d)
    if label:
        mx, my = (x1 + x2) / 2, (y1 + y2) / 2
        s += _text(mx + (6 if x1 == x2 else 0), my - (0 if x1 == x2 else 7), label, 8, "#55606d", anchor="start" if x1 == x2 else "middle")[0]
    return s


def figure(svg, caption):
    _fig_no[0] += 1
    return '<figure class="fig">%s<figcaption><span class="fno">圖 %d</span>%s</figcaption></figure>' % (svg, _fig_no[0], caption)


def flow(steps, caption, cols=3, bw=200, bh=62, gx=34, gy=30, colors=None):
    """steps: list of (title, sub[, color]); laid out left-to-right in rows (snake not used: each row starts left)"""
    W = cols * bw + (cols - 1) * gx + 20
    rows = (len(steps) + cols - 1) // cols
    H = rows * bh + (rows - 1) * gy + 20
    s = ['<svg viewBox="0 0 %d %d" width="100%%" xmlns="http://www.w3.org/2000/svg">' % (W, H), ARROW_DEFS]
    pos = []
    for i, st in enumerate(steps):
        r, cidx = divmod(i, cols)
        x = 10 + cidx * (bw + gx)
        y = 10 + r * (bh + gy)
        pos.append((x, y))
        col = st[2] if len(st) > 2 else (colors[i] if colors else "blue")
        s.append(_box(x, y, bw, bh, st[0], st[1], col))
    for i in range(len(steps) - 1):
        (x1, y1), (x2, y2) = pos[i], pos[i + 1]
        if y1 == y2:
            s.append(_arrow(x1 + bw, y1 + bh / 2, x2 - 2, y2 + bh / 2))
        else:
            # down to the next row's first box: elbow
            s.append('<path d="M%.1f %.1f V%.1f H%.1f V%.1f" fill="none" stroke="#55606d" stroke-width="1.3" marker-end="url(#ah)"/>' % (
                x1 + bw / 2, y1 + bh, y1 + bh + gy / 2, x2 + bw / 2, y2 - 2))
    s.append("</svg>")
    return figure("".join(s), caption)


def layers(rows, caption, W=720, rh=46, gap=10, label_w=110):
    """rows: list of (label, [(title, sub, color, weight)...]) stacked top to bottom"""
    H = len(rows) * (rh + gap) + 10
    s = ['<svg viewBox="0 0 %d %d" width="100%%" xmlns="http://www.w3.org/2000/svg">' % (W, H)]
    y = 8
    for label, boxes in rows:
        s.append(_text(8, y + rh / 2, label, 9.5, "#55606d", "bold", anchor="start", width=label_w - 12)[0])
        tot = sum(b[3] if len(b) > 3 else 1 for b in boxes)
        x = label_w
        avail = W - label_w - 8 - (len(boxes) - 1) * 6
        for b in boxes:
            w = avail * (b[3] if len(b) > 3 else 1) / tot
            s.append(_box(x, y, w, rh, b[0], b[1], b[2] if len(b) > 2 else "blue", tsize=10, ssize=7.8))
            x += w + 6
        y += rh + gap
    s.append("</svg>")
    return figure("".join(s), caption)


def seq(actors, msgs, caption, W=720, colw=None, top=46, step=30):
    """sequence diagram. actors: list of (name, color). msgs: list of (from, to, label) with indices; from==to = self note;
    ('note', idx, text) adds a note box at that lifeline."""
    n = len(actors)
    cw = colw or (W - 20) / n
    xs = [10 + cw * i + cw / 2 for i in range(n)]
    H = top + step * len(msgs) + 24
    s = ['<svg viewBox="0 0 %d %d" width="100%%" xmlns="http://www.w3.org/2000/svg">' % (W, H), ARROW_DEFS]
    for i, (name, col) in enumerate(actors):
        s.append(_box(xs[i] - cw / 2 + 6, 6, cw - 12, 32, name, None, col, tsize=9.5))
        s.append('<line x1="%.1f" y1="38" x2="%.1f" y2="%d" stroke="#b6bec8" stroke-dasharray="3 3"/>' % (xs[i], xs[i], H - 6))
    y = top + 8
    for m in msgs:
        if m[0] == "note":
            i, t = m[1], m[2]
            w = cw * 1.7
            x0 = min(max(xs[i] - w / 2, 4), W - w - 4)
            s.append('<rect x="%.1f" y="%.1f" width="%.1f" height="%d" rx="3" fill="#fff8db" stroke="#d8c46a"/>' % (x0, y - 11, w, 22))
            s.append(_text(x0 + w / 2, y, t, 8, "#5c4d0d", width=w - 8)[0])
        else:
            a, b, label = m
            if a == b:
                s.append('<path d="M%.1f %.1f h22 v10 h-20" fill="none" stroke="#55606d" stroke-width="1.2" marker-end="url(#ah)"/>' % (xs[a], y - 6))
                s.append(_text(xs[a] + 28, y - 1, label, 8, "#1d2733", anchor="start")[0])
            else:
                s.append(_arrow(xs[a], y, xs[b] + (-3 if b > a else 3), y))
                s.append(_text((xs[a] + xs[b]) / 2, y - 7, label, 8, "#1d2733", width=max(abs(xs[b] - xs[a]) - 8, 230))[0])
        y += step
    s.append("</svg>")
    return figure("".join(s), caption)


def raw_svg(body, W, H, caption):
    return figure('<svg viewBox="0 0 %d %d" width="100%%" xmlns="http://www.w3.org/2000/svg">%s%s</svg>' % (W, H, ARROW_DEFS, body), caption)


box = _box
arrow = _arrow
text = _text


# ---------------------------------------------------------------- data charts (static SVG, printed)
# One palette for every chart (validated with the dataviz skill's validate_palette.js on the figure surface):
# before -> after uses one blue ramp (light, hatched = before; dark, solid = after; a middle step for a third state),
# categorical series and stacked segments use the first four categorical slots, every second one hatched, so print /
# greyscale tells them apart without colour. Text never takes the series colour.
INK, INK2, MUTED, GRID, AXIS = "#1d2733", "#52514e", "#6f6d68", "#e1e0d9", "#b9b8ae"
SERIES = {
    "before": ("#86b6ef", "#4f8fdc", True), "mid": ("#3987e5", None, False), "after": ("#1c5cab", None, False),
    "c1": ("#2a78d6", None, False), "c2": ("#eb6834", "#b8461a", True), "c3": ("#1baf7a", None, False), "c4": ("#eda100", "#a86f00", True),
}
ON_FILL = {"before": INK, "mid": "#ffffff", "after": "#ffffff", "c1": "#ffffff", "c2": "#ffffff", "c3": INK, "c4": INK}


def _pdefs(styles):
    d = []
    for k in styles:
        fill, ink, hatch = SERIES[k]
        if hatch:
            d.append('<pattern id="pt-%s" width="5" height="5" patternUnits="userSpaceOnUse" patternTransform="rotate(%d)">'
                     '<rect width="5" height="5" fill="%s"/><line x1="0" y1="0" x2="0" y2="5" stroke="%s" stroke-width="1.6"/></pattern>'
                     % (k, 135 if k == "c4" else 45, fill, ink))
    return "<defs>%s</defs>" % "".join(d) if d else ""


def _paint(k):
    return "url(#pt-%s)" % k if SERIES[k][2] else SERIES[k][0]


def _num(v):
    """'188' -> [188.0]; '1323–1338' / '4.03／3.91' -> both values; numbers as they are; None / '—' -> []"""
    if v is None:
        return []
    if isinstance(v, (int, float)):
        return [float(v)]
    return [float(x) for x in re.findall(r"-?\d+(?:\.\d+)?", re.sub(r"[（(].*?[）)]", "", str(v)))]


def _nice(mx, n=5):
    import math
    if mx <= 0:
        return 1.0, [0.0]
    raw = mx / n
    p = 10 ** math.floor(math.log10(raw))
    step = min((s * p for s in (1, 2, 2.5, 5, 10) if s * p >= raw))
    top = math.ceil(mx / step - 1e-9) * step
    ticks = [i * step for i in range(int(round(top / step)) + 1)]
    return top, ticks


def _fmt(x):
    return ("%d" % x) if abs(x - round(x)) < 1e-9 else ("%g" % x)


def _legend(x, y, items, size=9):
    s = []
    for name, k in items:
        s.append('<rect x="%.1f" y="%.1f" width="14" height="9" rx="2" fill="%s"/>' % (x, y - 4.5, _paint(k)))
        s.append(_text(x + 18, y, name, size, INK2, anchor="start")[0])
        x += 18 + _tw(name, size) + 14
    return "".join(s), x


def _header(W, title, metric, better, legend):
    """title line (bold) + metric / better direction on the right; legend below. Returns (svg, y after)"""
    s = [_text(0, 9, title, 11, INK, "bold", anchor="start")[0]]
    tag = "%s · %s" % (metric, better)
    tag = (tag + "  →") if "高" in better else ("←  " + tag)
    y = 26
    lg, lx = _legend(0, y, legend) if legend else ("", 0)
    if _tw(title, 11) + _tw(tag, 9) + 16 <= W:
        s.append(_text(W, 9, tag, 9, INK2, anchor="end")[0])
    elif lx + _tw(tag, 9) + 4 <= W:
        s.append(_text(W, y, tag, 9, INK2, anchor="end")[0])  # beside the legend
    else:
        s.append(_text(W, y + (14 if legend else 0), tag, 9, INK2, anchor="end")[0])
        y += 14
    if legend:
        s.append(lg)
        y += 14
    elif y == 26:
        y = 18
    return "".join(s), y


def bars(title, metric, better, series, groups, W=720, label_w=None, delta=True, xmax=None, bh=12, note=None, dfrom=0, dto=-1):
    """Horizontal grouped bars, one group per row label, one bar per series, the value printed at each bar end.
    series: [(name, style)] (style: before / mid / after / c1..c4); groups: [(label, [value per series], delta text or None)];
    a value is a number or the table's text ("188", "1323–1338", "4.03／3.91": solid to the lowest, a light extension to the
    highest = the spread of the runs; None / "—" = not measured). The bar-row label is the series name, so identity is never
    colour alone. delta: printed right of the group (first -> last series, the given text or computed)."""
    lw = label_w or max(90, min(200, max(_tw(g[0], 9.5) for g in groups) + 12))
    sw = max(_tw(n, 8.5) for n, _ in series) + 8
    dw = 54 if delta and len(series) > 1 else 0
    x0 = lw + sw
    vals = [max(_num(v) or [0]) for g in groups for v in g[1]]
    top, ticks = _nice(xmax or max(vals) * 1.0)
    # room for the value labels right of the longest bars
    longest = max(_tw(str(v), 9) for g in groups for v in g[1] if v is not None)
    pw = W - x0 - dw - 4
    vmax = xmax or max(vals)
    scale = (pw - longest - 8) / vmax
    hdr, y = _header(W, title, metric, better, [(n, k) for n, k in series] if len(series) > 1 else None)
    s = [hdr]
    gy0 = y + 4
    rows = []
    gap = 3
    for label, vs, *rest in groups:
        n = len(vs)
        gh = n * bh + (n - 1) * gap
        rows.append((label, vs, rest[0] if rest else None, y + 4, gh))
        y += gh + 11
    plot_bottom = y - 4
    # grid + ticks (only up to the ticks the plot can hold)
    every = 1
    while len(ticks) > 1 and (ticks[1] - ticks[0]) * scale * every < 30:
        every += 1
    for t in ticks[::every]:
        x = x0 + t * scale
        if x > x0 + pw + 0.5:
            break
        s.append('<line x1="%.1f" y1="%.1f" x2="%.1f" y2="%.1f" stroke="%s" stroke-width="0.8"/>' % (x, gy0 - 2, x, plot_bottom, GRID if t else AXIS))
        s.append(_text(x, plot_bottom + 9, _fmt(t), 8, MUTED)[0])
    for i, (label, vs, dtext, gy, gh) in enumerate(rows):
        if i:
            s.append('<line x1="0" y1="%.1f" x2="%.1f" y2="%.1f" stroke="%s" stroke-width="0.6"/>' % (gy - 5.5, W, gy - 5.5, GRID))
        s.append(_text(0, gy + gh / 2, label, 9.5, INK, "bold", anchor="start", width=lw - 10)[0])
        for j, ((sname, k), v) in enumerate(zip(series, vs)):
            by = gy + j * (bh + gap)
            s.append(_text(x0 - 5, by + bh / 2, sname, 8.5, INK2, anchor="end")[0])
            nums = _num(v)
            if not nums:
                s.append(_text(x0 + 4, by + bh / 2, "—（未量）", 8.5, MUTED, anchor="start")[0])
                continue
            lo, hi = min(nums), max(nums)
            w = max(lo * scale, 1.5)
            if hi > lo:
                s.append('<rect x="%.1f" y="%.1f" width="%.1f" height="%.1f" fill="%s" opacity="0.35"/>' % (x0 + w, by, (hi - lo) * scale, bh, SERIES[k][0]))
            s.append('<path d="M%.1f %.1f h%.1f a3 3 0 0 1 3 3 v%.1f a3 3 0 0 1 -3 3 h-%.1f z" fill="%s"/>' % (
                x0, by, max(w - 3, 0), bh - 6, max(w - 3, 0), _paint(k)))
            s.append(_text(x0 + hi * scale + 4, by + bh / 2, str(v), 9, INK, "bold" if k == "after" else "normal", anchor="start")[0])
        if dw:
            dt = dtext
            if dt is None:
                a, b = _num(vs[dfrom]), _num(vs[dto])
                if len(a) == 1 and len(b) == 1 and a[0]:
                    d = (b[0] - a[0]) / a[0] * 100
                    dt = ("%+.1f%%" % d) if abs(d) < 1 else ("%+d%%" % round(d))
                elif a and b:  # runs: the change of the means
                    ma, mb = sum(a) / len(a), sum(b) / len(b)
                    dt = "≈%+d%%" % round((mb - ma) / ma * 100)
            if dt:
                dt = dt.replace("-", "−")
                s.append('<rect x="%.1f" y="%.1f" width="%d" height="15" rx="7.5" fill="#eef2f6"/>' % (W - dw + 3, gy + gh / 2 - 7.5, dw - 3))
                s.append(_text(W - dw / 2 + 1.5, gy + gh / 2, dt, 9, INK, "bold")[0])
    s.append(_text(x0, plot_bottom + 21, metric, 8.5, MUTED, anchor="start")[0])
    H = plot_bottom + 26
    if note:
        nl = len(_wrap(note, W, 8))
        s.append(_text(0, H + 8 + (nl - 1) * 5, note, 8, MUTED, anchor="start", width=W)[0])
        H += 10 + 10 * nl
    return '<svg viewBox="0 0 %d %d" width="100%%" xmlns="http://www.w3.org/2000/svg">%s%s</svg>' % (
        W, H, _pdefs({k for _, k in series}), "".join(s))


def stacked(title, metric, better, segments, groups, W=720, label_w=None, bh=15, delta=True, note=None):
    """Horizontal stacked bars: per-frame time split into parts. segments: [(name, style)];
    groups: [(group label, [(row label, [value per segment], total text)], delta text or None)]. The segment value is printed
    inside when it fits (else only in the legend order / table), the total right of the bar."""
    lw = label_w or max(90, min(170, max(_tw(g[0], 9.5) for g in groups) + 12))
    sw = max(_tw(r[0], 8.5) for g in groups for r in g[1]) + 8
    dw = 54 if delta else 0
    x0 = lw + sw
    tots = [sum(r[1]) for g in groups for r in g[1]]
    top, ticks = _nice(max(tots))
    longest = max(_tw(r[2], 9) for g in groups for r in g[1])
    pw = W - x0 - dw - 4
    scale = (pw - longest - 8) / max(tots)
    hdr, y = _header(W, title, metric, better, segments)
    s = [hdr]
    gy0 = y + 4
    rows = []
    for g in groups:
        n = len(g[1])
        gh = n * bh + (n - 1) * 4
        rows.append((g, y + 4, gh))
        y += gh + 12
    plot_bottom = y - 4
    every = 1
    while len(ticks) > 1 and (ticks[1] - ticks[0]) * scale * every < 30:
        every += 1
    for t in ticks[::every]:
        x = x0 + t * scale
        if x > x0 + pw + 0.5:
            break
        s.append('<line x1="%.1f" y1="%.1f" x2="%.1f" y2="%.1f" stroke="%s" stroke-width="0.8"/>' % (x, gy0 - 2, x, plot_bottom, GRID if t else AXIS))
        s.append(_text(x, plot_bottom + 9, _fmt(t), 8, MUTED)[0])
    for i, (g, gy, gh) in enumerate(rows):
        if i:
            s.append('<line x1="0" y1="%.1f" x2="%.1f" y2="%.1f" stroke="%s" stroke-width="0.6"/>' % (gy - 6, W, gy - 6, GRID))
        s.append(_text(0, gy + gh / 2, g[0], 9.5, INK, "bold", anchor="start", width=lw - 10)[0])
        for j, (rl, vals, ttext) in enumerate(g[1]):
            by = gy + j * (bh + 4)
            s.append(_text(x0 - 5, by + bh / 2, rl, 8.5, INK2, anchor="end")[0])
            x = x0
            for (sn, k), v in zip(segments, vals):
                w = v * scale
                if w <= 0:
                    continue
                s.append('<rect x="%.1f" y="%.1f" width="%.1f" height="%.1f" fill="%s"/>' % (x, by, max(w - 1.5, 0.8), bh, _paint(k)))
                lab = _fmt(round(v, 2))
                if _tw(lab, 8.5) + 6 < w - 1.5:
                    col = ON_FILL[k]
                    if SERIES[k][2]:
                        s.append('<rect x="%.1f" y="%.1f" width="%.1f" height="11" rx="2" fill="#ffffff" opacity="0.85"/>' % (
                            x + w / 2 - _tw(lab, 8.5) / 2 - 2, by + bh / 2 - 5.5, _tw(lab, 8.5) + 4))
                        col = INK
                    s.append(_text(x + (w - 1.5) / 2, by + bh / 2, lab, 8.5, col)[0])
                x += w
            s.append(_text(x + 3, by + bh / 2, ttext, 9, INK, "normal", anchor="start")[0])
        if dw:
            dt = g[2] if len(g) > 2 else None
            if dt is None:
                a, b = sum(g[1][0][1]), sum(g[1][-1][1])
                dt = "%+d%%" % round((b - a) / a * 100) if a else None
            if dt:
                dt = dt.replace("-", "−")
                s.append('<rect x="%.1f" y="%.1f" width="%d" height="15" rx="7.5" fill="#eef2f6"/>' % (W - dw + 3, gy + gh / 2 - 7.5, dw - 3))
                s.append(_text(W - dw / 2 + 1.5, gy + gh / 2, dt, 9, INK, "bold")[0])
    s.append(_text(x0, plot_bottom + 21, metric, 8.5, MUTED, anchor="start")[0])
    H = plot_bottom + 26
    if note:
        nl = len(_wrap(note, W, 8))
        s.append(_text(0, H + 8 + (nl - 1) * 5, note, 8, MUTED, anchor="start", width=W)[0])
        H += 10 + 10 * nl
    return '<svg viewBox="0 0 %d %d" width="100%%" xmlns="http://www.w3.org/2000/svg">%s%s</svg>' % (
        W, H, _pdefs({k for _, k in segments}), "".join(s))


def chart(svgs, caption, cols=1):
    """a numbered figure holding one chart, or several side by side (small multiples, each with its own scale)"""
    if isinstance(svgs, str):
        svgs = [svgs]
    if len(svgs) == 1:
        return figure(svgs[0], caption)
    _fig_no[0] += 1
    return ('<figure class="fig chart"><div class="cgrid" style="grid-template-columns:repeat(%d,1fr)">%s</div>'
            '<figcaption><span class="fno">圖 %d</span>%s</figcaption></figure>') % (
        cols or len(svgs), "".join('<div>%s</div>' % v for v in svgs), _fig_no[0], caption)
