# -*- coding: utf-8 -*-
"""Builds docs/design-pdf/RTMR_design.html and prints it to PDF with headless Chrome / Edge.

    py -3 -I docs/design-pdf/build.py [--out <pdf path>] [--no-pdf]

Two passes: the first PDF tells on which page each heading landed (hidden markers, read back with pypdf), the
second one puts those page numbers into the table of contents. Code excerpts are read from the source tree at build
time (h.code), so they are always the real lines with their real line numbers."""
import importlib.util, json, os, re, subprocess, sys, datetime, shutil, glob
sys.stdout.reconfigure(encoding="utf-8")
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import h  # noqa: E402

ROOT = h.ROOT
OUT_HTML = os.path.join(HERE, "RTMR_design.html")
DEFAULT_PDF = os.path.join(ROOT, "docs", "RTMR_新增類別與設計說明.pdf")
BROWSERS = [r"C:\Program Files\Google\Chrome\Application\chrome.exe",
            r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"]
TITLE = "RTMR 新增類別與設計說明"


def git_rev():
    try:
        return subprocess.check_output(["git", "-C", ROOT, "log", "-1", "--format=%h %cs"], text=True).strip()
    except Exception:
        return "?"


# ------------------------------------------------------------------ chapters
def load_chapters():
    mods = []
    for p in sorted(glob.glob(os.path.join(HERE, "chapters", "c*.py"))):
        spec = importlib.util.spec_from_file_location(os.path.basename(p)[:-3], p)
        m = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(m)
        mods.append(m)
    return mods


H2 = re.compile(r'<h2 id="([^"]+)">(.*?)</h2>')
H3 = re.compile(r'<h3 id="([^"]+)">(.*?)</h3>')


def marker(key):
    return '<span class="pm">QQP%sQQ</span>' % key


def render_chapters(mods, toc):
    out = []
    num = 0
    for m in mods:
        appendix = getattr(m, "APPENDIX", None)
        if appendix:
            label = "附錄 %s" % appendix
        else:
            num += 1
            label = "第 %d 章" % num
        body = m.build(h)
        sub = [0]

        def h2(mt):
            sub[0] += 1
            n = ("%s.%d" % (appendix, sub[0])) if appendix else ("%d.%d" % (num, sub[0]))
            toc.append((2, mt.group(1), n, re.sub("<[^>]+>", "", mt.group(2))))
            return '<h2 id="%s">%s<span class="hn">%s</span>%s</h2>' % (mt.group(1), marker(mt.group(1)), n, mt.group(2))
        toc.append((1, m.ID, label, m.TITLE))
        body = H2.sub(h2, body)
        lead = getattr(m, "LEAD", "")
        out.append('<section class="chapter" id="%s"><div class="ch-head">%s<div class="ch-no">%s</div><h1>%s</h1>%s</div>%s</section>' % (
            m.ID, marker(m.ID), label, m.TITLE, ('<p class="lead">%s</p>' % lead) if lead else "", body))
    return "\n".join(out)


def render_toc(toc, pages):
    rows = []
    for lvl, key, n, title in toc:
        pg = pages.get(key, "")
        if lvl == 1:
            rows.append('<a class="t1" href="#%s"><span class="tn">%s</span><span class="tt">%s</span><span class="tp">%s</span></a>' % (key, n, title, pg))
        else:
            rows.append('<a class="t2" href="#%s"><span class="tn">%s</span><span class="tt">%s</span><span class="tp">%s</span></a>' % (key, n, title, pg))
    return '<section class="toc" id="toc"><h1 class="toc-h">目錄</h1>%s</section>' % "".join(rows)


def cover():
    rev = git_rev()
    today = datetime.date.today().isoformat()
    return """<section class="cover">
<div class="cv-band"></div>
<div class="cv-inner">
  <div class="cv-kicker">RealTrainMod:Reborn · Minecraft 1.20.1 · Fabric / Forge (Architectury)</div>
  <div class="cv-title">RTMR 新增類別<br>與設計說明</div>
  <div class="cv-sub">移植層、相容層與效能工作的設計、原理、運作流程與實測紀錄</div>
  <div class="cv-rail"><svg viewBox="0 0 600 60" width="100%%"><g stroke="#ffffff" stroke-opacity=".55">
   <line x1="0" y1="22" x2="600" y2="22" stroke-width="3"/><line x1="0" y1="40" x2="600" y2="40" stroke-width="3"/>
   %s</g></svg></div>
  <table class="cv-meta">
   <tr><td>對象</td><td>tw.com.c_trec.rtmr.* 全部新增類別（common／fabric／forge，含 common/src/dev 開發用類別）</td></tr>
   <tr><td>原始碼版本</td><td>%s</td></tr>
   <tr><td>產生日期</td><td>%s（由 docs/design-pdf/build.py 自原始碼產生，程式摘錄皆為實際行號）</td></tr>
   <tr><td>依據</td><td>原始碼、PORTING.md（移植筆記與量測）、docs/RTMR_新增類別說明.md</td></tr>
  </table>
</div></section>""" % ("".join('<line x1="%d" y1="14" x2="%d" y2="48" stroke-width="5"/>' % (x, x) for x in range(6, 600, 22)), rev, today)


CSS = open(os.path.join(HERE, "style.css"), encoding="utf-8").read()


def page(body):
    return """<!doctype html><html lang="zh-Hant"><head><meta charset="utf-8"><title>%s</title>
<style>%s</style></head><body>%s</body></html>""" % (TITLE, CSS, body)


def print_pdf(html_path, pdf_path):
    br = next((b for b in BROWSERS if os.path.exists(b)), None)
    if not br:
        raise SystemExit("no Chrome / Edge found")
    prof = os.path.join(HERE, ".chrome-profile")
    tmp = pdf_path + ".tmp.pdf"
    cmd = [br, "--headless=new", "--disable-gpu", "--no-pdf-header-footer", "--no-first-run",
           "--user-data-dir=" + prof, "--virtual-time-budget=20000", "--print-to-pdf=" + tmp,
           "file:///" + html_path.replace("\\", "/")]
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=600)
    shutil.move(tmp, pdf_path)
    shutil.rmtree(prof, ignore_errors=True)


def page_map(pdf_path):
    from pypdf import PdfReader
    r = PdfReader(pdf_path)
    pages = {}
    for i, p in enumerate(r.pages):
        t = p.extract_text() or ""
        for k in re.findall(r"QQP([A-Za-z0-9_\-]+)QQ", t.replace("\n", "")):
            pages.setdefault(k, i + 1)
    return pages, len(r.pages)


def build_html(pages):
    h._code_no[0] = 0
    h._fig_no[0] = 0
    h.USED_SOURCES.clear()
    mods = load_chapters()
    toc = []
    chapters = render_chapters(mods, toc)
    body = cover() + render_toc(toc, pages) + chapters
    with open(OUT_HTML, "w", encoding="utf-8", newline="\n") as f:
        f.write(page(body))
    return toc


def main():
    args = sys.argv[1:]
    out = DEFAULT_PDF
    if "--out" in args:
        out = os.path.abspath(args[args.index("--out") + 1])
    pages = {}
    toc = build_html(pages)
    print("html:", OUT_HTML, "code excerpts:", h._code_no[0], "figures:", h._fig_no[0])
    if "--no-pdf" in args:
        return
    tmp_pdf = os.path.join(HERE, "_pass.pdf")
    for it in range(4):
        print_pdf(OUT_HTML, tmp_pdf)
        newpages, n = page_map(tmp_pdf)
        missing = [k for _, k, _, _ in toc if k not in newpages]
        print("pass", it + 1, "pages", n, "headings found", len(newpages), "missing", missing[:5])
        if newpages == pages:
            break
        pages = newpages
        build_html(pages)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    shutil.move(tmp_pdf, out)
    with open(os.path.join(HERE, "pagemap.json"), "w", encoding="utf-8") as f:
        json.dump({"pages": n, "headings": pages}, f, ensure_ascii=False, indent=0)
    print("pdf:", out, "pages:", n, "size:", os.path.getsize(out))


if __name__ == "__main__":
    main()
