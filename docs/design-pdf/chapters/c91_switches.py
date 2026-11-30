# -*- coding: utf-8 -*-
"""Appendix B: every switch, scanned from the source tree at build time (system properties, config keys, Gradle -P)."""
import os, re

ID = "switches"
TITLE = "開關與設定鍵一覽"
APPENDIX = "B"
LEAD = ("本附錄由產生器掃描原始碼得到（不是手寫）：程式中讀取的每個 -Drtm.*／-Dfixrtm.*／-Dmcte.* 系統屬性（含讀取位置與程式中的預設值）、"
        "設定檔（rtm.cfg、fix-rtm.cfg、appleextended.cfg、ngtlib.cfg、mcte.cfg）的每個鍵，以及 gradle/rtm-devruns.gradle 的開發用 -P 參數。")

PROP_RX = re.compile(r'(Boolean\.getBoolean|System\.getProperty|Integer\.getInteger|Long\.getLong|Double\.parseDouble\(System\.getProperty)\(\s*"((?:rtm|fixrtm|mcte)\.[A-Za-z0-9_.]+)"\s*(?:,\s*([^)]+?))?\)')
KT_PROP_RX = re.compile(r'(System\.getProperty|Integer\.getInteger|java\.lang\.Boolean\.getBoolean|Boolean\.getBoolean)\(\s*"((?:rtm|fixrtm|mcte)\.[A-Za-z0-9_.$]+)"\s*(?:,\s*([^)]+?))?\)')


def walk(root, exts):
    for dp, dn, fn in os.walk(root):
        for f in fn:
            if f.endswith(exts):
                yield os.path.join(dp, f)


def rel(h, p):
    return os.path.relpath(p, h.ROOT).replace("\\", "/")


def scan_props(h, dirs):
    found = {}
    for d in dirs:
        for p in walk(os.path.join(h.ROOT, d), (".java", ".kt")):
            for i, line in enumerate(open(p, encoding="utf-8"), 1):
                for rx in (PROP_RX, KT_PROP_RX):
                    for m in rx.finditer(line):
                        kind, name, dflt = m.group(1), m.group(2), (m.group(3) or "").strip()
                        if kind.endswith("getBoolean"):
                            dflt = "false"
                        elif kind == "System.getProperty" and not dflt:
                            # !"false".equals(System.getProperty(...)) = on unless "false"
                            pre = line[:m.start()]
                            dflt = "true（除非 =false）" if re.search(r'!\s*"false"\.equals\(\s*$', pre) else "（未設定）"
                        found.setdefault(name, []).append((rel(h, p), i, dflt))
    # RenderConfig bool("rtm.perf.x", RTMConfig.y) / dbl(...): the rtm.cfg Render value unless given
    rc = os.path.join(h.ROOT, "common/src/main/java/tw/com/c_trec/rtmr/render/RenderConfig.java")
    for i, line in enumerate(open(rc, encoding="utf-8"), 1):
        for m in re.finditer(r'(?:bool|dbl)\("((?:rtm)\.[a-z.]+)",\s*RTMConfig\.(\w+)\)', line):
            found.setdefault(m.group(1), []).append((rel(h, rc), i, "rtm.cfg Render/" + m.group(2)))
    # RenderPerf prop("x") -> rtm.perf.x
    rp = os.path.join(h.ROOT, "common/src/main/java/tw/com/c_trec/rtmr/ngtlib/renderer/compat/RenderPerf.java")
    for i, line in enumerate(open(rp, encoding="utf-8"), 1):
        for m in re.finditer(r'\bprop\("([a-z]+)"\)', line):
            found.setdefault("rtm.perf." + m.group(1), []).append((rel(h, rp), i, "true（除非 =false）"))
    return found


def scan_cfg(h):
    rows = []
    J = "common/src/main/java/"
    files = [(J + "jp/ngt/rtm/RTMConfig.java", "rtm.cfg"), (J + "jp/ngt/ngtlib/NGTCore.java", "ngtlib.cfg"), (J + "jp/ngt/mcte/MCTE.java", "mcte.cfg")]
    for f, cfgname in files:
        for i, line in enumerate(open(os.path.join(h.ROOT, f), encoding="utf-8"), 1):
            m = re.search(r'cfg\.get\("([^"]+)",\s*"([^"]+)",\s*([^)]+)\)', line)
            if m:
                rows.append((cfgname, m.group(1), m.group(2), m.group(3).strip(), f, i))
    # AppleExtended: getInt/getFloat/getBoolean(cfg, "name", CATEGORY_X, default, ...)
    f = J + "jp/apple/appleextended/config/AppleConfig.java"
    src = open(os.path.join(h.ROOT, f), encoding="utf-8").read()
    cats = dict(re.findall(r'(CATEGORY_[A-Z_]+)\s*=\s*"([^"]+)"', src))
    for m in re.finditer(r'get(Int|Float|Boolean)\(cfg,\s*"([^"]+)",\s*(CATEGORY_[A-Z_]+),\s*([^,]+),', src):
        line = src[:m.start()].count("\n") + 1
        rows.append(("appleextended.cfg", cats.get(m.group(3), m.group(3)), m.group(2), m.group(4).strip(), f, line))
    # fixRTM MainConfig.kt: config.getX(\n "name", categoryX, (comments) default
    f = "common/src/main/kotlin/com/anatawa12/fixRtm/asm/config/MainConfig.kt"
    src = open(os.path.join(h.ROOT, f), encoding="utf-8").read()
    cats = dict(re.findall(r'(category\w+)\s*=\s*"([^"]+)"', src))
    for m in re.finditer(r'config\.get(Int|Boolean|String)\(\s*"([^"]+)",\s*(\w+),\s*((?:\s*//[^\n]*\n)*)\s*([^,\n]+),', src):
        line = src[:m.start()].count("\n") + 1
        rows.append(("fix-rtm.cfg", cats.get(m.group(3), m.group(3)), m.group(2), m.group(5).strip(), f, line))
    for m in re.finditer(r'config\.get\((\w+),\s*"([^"]+)",\s*([^)]+)\)', src):
        line = src[:m.start()].count("\n") + 1
        rows.append(("fix-rtm.cfg", cats.get(m.group(1), m.group(1)), m.group(2), m.group(3).strip(), f, line))
    return rows


def scan_gradle(h):
    p = os.path.join(h.ROOT, "gradle", "rtm-devruns.gradle")
    lines = open(p, encoding="utf-8").read().splitlines()
    seen = {}
    for i, l in enumerate(lines, 1):
        for m in re.finditer(r'(?:hasProperty|findProperty)\("((?:rtm|mcte)[A-Za-z0-9]+)"\)', l):
            n = m.group(1)
            if n in seen:
                continue
            # the comment that names this parameter (-P<name> followed by a non-identifier character)
            com = ""
            rx = re.compile(r"-P" + n + r"(?![A-Za-z0-9])")
            for t in lines:
                t = t.strip()
                if t.startswith("//") and rx.search(t):
                    com = t.lstrip("/ ").replace("dev-only: ", "")
                    break
            seen[n] = (i, com)
    return seen


def build(h):
    c = h.c
    P = []
    props = scan_props(h, ["common/src/main", "fabric/src/main", "forge/src/main"])
    devprops = scan_props(h, ["common/src/dev"])
    P.append('<h2 id="sw-props">系統屬性（遊戲程式中讀取）</h2>')
    P.append("<p>在啟動參數加 " + c("-D名稱=值") + "。除 " + c("rtm.perf.*") + "、" + c("rtm.mem.*") + "、" + c("rtm.texture.*") + "、" + c("rtm.cullmode") + " 等疑難排解開關外，多數是量測或開發用；"
             "正式遊玩不需要設定任何一個。「預設」是程式中的預設值（" + c("Boolean.getBoolean") + " 為 false；" + c("!\"false\".equals(...)") + " 為開）。共 %d 個。</p>" % len(props))
    rows = []
    for name in sorted(props):
        locs = props[name]
        dfl = next((d for _, _, d in locs if d), "") or "（未設定）"
        where = "<br>".join("%s:%d" % (h.short(f), i) for f, i, _ in locs[:3]) + ("…" if len(locs) > 3 else "")
        rows.append([c("-D" + name.replace("$name", "<名稱>")), h.e(dfl), '<span class="small">%s</span>' % h.e(where).replace("&lt;br&gt;", "<br>")])
    P.append(h.table(["屬性", "預設", "讀取位置"], rows, cls="small", widths=["38%", "20%", "42%"]))

    P.append('<h2 id="sw-cfg">設定檔的鍵</h2>')
    P.append("<p>都在 " + c("config/") + " 下，格式與 Forge 1.12 的 Configuration 相同（" + c("LegacyConfiguration") + "），1.7.10／1.12.2 的檔案可直接沿用；類別名寫入時轉小寫。"
             + c("rtm.cfg") + " 可由 RTM 設定畫面（Mod Menu／Forge 模組清單）修改，fix-rtm.cfg 的 scriptingMode 在同一畫面最後一列。另有 " + c("config/rtm_modelpacks.json") +
             "（RESOURCEPACKS 模式的啟用清單）與 " + c("config/rtm_legacy_mappings/*.json") + "（舊世界還原規則）。</p>")
    crow = []
    for cfgname, cat, key, dflt, f, i in scan_cfg(h):
        if dflt.startswith("ModelPackLoadSpeed.MultiThreaded"):
            dflt = "2（MultiThreaded）"
        crow.append([c(cfgname), c(cat), c(key), h.e(dflt), '<span class="small">%s:%d</span>' % (h.e(h.short(f)), i)])
    P.append(h.table(["檔案", "類別", "鍵", "預設", "定義位置"], crow, cls="small", widths=["15%", "15%", "28%", "16%", "26%"]))

    P.append('<h2 id="sw-gradle">開發用 Gradle 參數（-P）</h2>')
    P.append("<p>" + c("./gradlew :fabric:runClient -P…") + "（Forge 為 " + c(":forge:runClient") + "）。gradle/rtm-devruns.gradle 把它們轉成 " + c("-Drtm.*") + " 傳給遊戲；"
             + c("-PrtmAll") + " 或同時給多個測試參數會以 " + c("-Drtm.chain") + " 串在同一次啟動中執行（第 13 章）。說明取自 gradle 檔中的註解（英文原文）。</p>")
    g = scan_gradle(h)
    P.append(h.table(["參數", "gradle 行", "註解"], [[c("-P" + n), str(i), '<span class="small">%s</span>' % h.e(com)] for n, (i, com) in sorted(g.items())],
                     cls="small", widths=["26%", "8%", "66%"]))

    P.append('<h2 id="sw-dev">開發用類別讀取的系統屬性</h2>')
    P.append("<p>只在 common/src/dev 的測試與量測工具中讀取（正式 jar 中不存在）。共 %d 個。</p>" % len(devprops))
    drow = []
    for name in sorted(devprops):
        locs = devprops[name]
        drow.append([c("-D" + name), h.e(next((d for _, _, d in locs if d), "")), '<span class="small">%s</span>' % h.e("%s:%d" % (h.short(locs[0][0]), locs[0][1]))])
    P.append(h.table(["屬性", "預設", "讀取位置"], drow, cls="small", widths=["40%", "18%", "42%"]))
    return "\n".join(P)
