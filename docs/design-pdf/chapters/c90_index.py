# -*- coding: utf-8 -*-
"""Appendix A: every class, generated from docs/RTMR_新增類別說明.md (the class notes) and the source tree."""
import os, re

ID = "index"
TITLE = "類別索引"
APPENDIX = "A"
LEAD = ("RTMR 新增的每一個類別（tw.com.c_trec.rtmr.*，以及 common/src/dev 中的 jp.ngt.rtm.client.bench 兩個基準工具），依套件排列。"
        "「角色」取自 docs/RTMR_新增類別說明.md 的第一句；完整說明見該文件。行數是目前檔案的總行數。最右欄連到說明該類別所屬子系統的章節。")

CH = {"overview": "1", "legacygl": "2", "perf": "3", "packs": "4", "script": "5", "convert": "6", "trains": "7", "net": "8",
      "gui": "9", "mcte": "10", "items": "11", "api": "12", "dev": "13"}

FILE_RULES = [  # (regex on "pkg/File", chapter)
    (r"^client/VehiclePick", "trains"), (r"^/RTMR\.java", "script"), (r"^render/(RailScriptThrottle|RenderConfig)", "perf"), (r"^ngtlib/renderer/compat/LegacyDrawRecorder", "perf"), (r"^render/RailGeometryCache", "perf"), (r"^render/PartsCapture", "api"),
    (r"^gui/TrainControlPanelTab", "api"), (r"^entity/train", "api"), (r"^entity/(EntityBulletClient|LegacyBlockMaterial)", "items"),
    (r"^ngtlib/renderer/compat/(RenderPerf|ModelListCache|LegacyVertexSink|ScriptRawGl|RenderProfiler)", "perf"),
    (r"^mixin/client/(GlStateManagerBatchMixin|LevelRendererBlockEntityPassMixin|BufferBuilderLegacyVertexMixin|BlendModeAccessor|ShaderInstanceAccessor|UniformAccessor|LightTextureBenchMixin|GlStateManagerVaoMixin)", "perf"),
    (r"^mixin/client/(RenderTargetDepthMixin|VehicleChunkRenderMixin|SpriteSourceListMixin|TextureAtlasAccessor)", "legacygl"),
    (r"^mixin/client/(GameRendererVehiclePickMixin|ProjectileUtilVehiclePickMixin|PlayerCantRenderMixin|LocalPlayerStandingMixin|ScreenEffectRendererStandingMixin|SleeperSeatRenderMixin)", "trains"),
    (r"^mixin/client/(ClientPackSourceMixin|ClientLanguageMixin|GameRendererTexturePumpMixin|ConnectScreenMixin)", "packs"),
    (r"^mixin/client/(WorldOpenFlowsMixin)", "convert"),
    (r"^mixin/client/(AbstractContainerScreenAccessor|PauseScreenAccessor|MouseHandlerAccessor|KeyboardInputMixin|GuiHotbarMixin)", "gui"),
    (r"^mixin/(NashornContextMixin)", "script"),
    (r"^mixin/(ChunkStorageMixin|IOWorkerMixin|LevelStorageSourceMixin|PrimaryLevelDataMixin|PlayerDataStorageMixin|DimensionDataStorageMixin|ItemStackFlatteningMixin|EntityForgeDataMixin|BlockStateDataAccessor)", "convert"),
    (r"^mixin/(.*Standing.*|ServerEntityMixin|ChunkMapAccessor|TrackedEntityAccessor|EntityPerfIndexMixin|LevelChunkPerfMixin|LevelChunkSectionPerfMixin|LevelPerfIndexMixin|ConveyorEntityMixin|CollisionPartsMixin|EntityCollisionMixin|LithiumEntityCollisionsMixin|EntityJoinMixin|NGTPlayerEventsMixin)", "trains"),
    (r"^mixin/(LevelRailBaseTickMixin)", "perf"),
    (r"^mixin/(RecipeManagerMixin|BlockDescriptionIdMixin|ItemDescriptionIdMixin)", "items"),
    (r"^mixin/(AbstractContainerMenuAccessor|ServerPlayerAccessor|SlotAccessor|CommandSourceStackAccessor)", "gui"),
    (r"^fabric/mixin/ServerGamePacketListenerInteractMixin|^forge/mixin/ServerGamePacketListenerInteractMixin", "trains"),
    (r"^(fabric|forge)/mixin/(ServerPlayerGameModeMixin|MultiPlayerGameModeMixin)", "items"),
    (r"^forge/(ForgeFluids)|^forge/mixin/(EntityLavaMixin|LegacyLiquidFluidMixin)", "items"),
    (r"^forge/compat/", "gui"), (r"^client/RTMModMenu", "gui"),
]
PKG_RULES = [
    (r"^api", "api"), (r"^appleextended", "trains"), (r"^block", "items"), (r"^compat/(config|gui|jei|rei|recipeview|patchouli)", "gui"),
    (r"^compat/legacy", "convert"), (r"^compat/net", "net"), (r"^compat/pack", "packs"), (r"^compat/script", "script"),
    (r"^compat/world", "convert"), (r"^devtest", "dev"), (r"^entity", "trains"), (r"^gui", "gui"), (r"^item", "items"),
    (r"^mcte", "mcte"), (r"^mixin/client", "legacygl"), (r"^mixin", "overview"), (r"^modelpack", "packs"), (r"^network", "net"),
    (r"^ngtlib/(block|item)", "items"), (r"^ngtlib/command", "gui"), (r"^ngtlib/entity", "trains"), (r"^ngtlib/io", "packs"),
    (r"^ngtlib/renderer/(compat|media)", "legacygl"), (r"^ngtlib/renderer", "packs"), (r"^platform", "overview"),
    (r"^rail", "perf"), (r"^train", "trains"), (r"^util", "trains"), (r"^fixrtm/(io|rtm)", "packs"), (r"^fixrtm/scripting", "script"),
    (r"^(fabric|forge)/devtest", "dev"), (r"", "overview"),
]


def chapter_of(part, pkg, f):
    if part == 2:
        return "dev"
    key = pkg + "/" + f
    for rx, ch in FILE_RULES:
        if re.search(rx, key):
            return ch
    for rx, ch in PKG_RULES:
        if re.search(rx, pkg):
            return ch
    return "overview"


def first_sentence(d):
    d = re.sub(r"`([^`]*)`", r"\1", d)
    m = re.search(r"^(.+?[。])", d)
    s = m.group(1) if m else d
    if len(s) > 96:
        s = s[:94] + "…"
    return s


def parse(h):
    path = os.path.join(h.ROOT, "docs", "RTMR_新增類別說明.md")
    part, sec, mod, rows = 0, None, None, []
    for l in open(path, encoding="utf-8"):
        l = l.rstrip("\n")
        if l.startswith("# 第一部分"):
            part = 1
        elif l.startswith("# 第二部分"):
            part = 2
        m = re.match(r"^## (.+?)（(.+)）\s*$", l)
        if m:
            sec = m.group(1)
            if sec.startswith("（根套件"):
                sec = ""
            mod = m.group(2).split("，")[0]
            continue
        m = re.match(r"^\| `([^`]+\.(?:java|kt))` \| (\d+) \| (.*) \|$", l)
        if m and sec is not None:
            rows.append((part, mod, sec, m.group(1), int(m.group(2)), m.group(3)))
    return rows


def build(h):
    rows = parse(h)
    out = []
    cur = None
    body = []

    def flush():
        if cur is not None and body:
            out.append(h.table(["檔案", "行數", "角色", "章"], body, cls="small idx2", widths=["30%", "7%", "55%", "8%"]))

    for part, mod, pkg, f, n, d in rows:
        key = (part, mod, pkg)
        if key != cur:
            flush()
            body = []
            if cur is None or cur[0] != part:
                out.append('<h2 id="ix-%s">%s</h2>' % ("game" if part == 1 else "dev", "遊戲程式（正式 jar）" if part == 1 else "開發用類別（common/src/dev）"))
            cur = key
            where = ("common/src/dev" if part == 2 else mod)
            label = pkg if pkg.startswith("jp.") else ("tw.com.c_trec.rtmr" + ("." + pkg.replace("/", ".") if pkg else ""))
            out.append('<div class="pkg-h">%s <span class="muted">（%s）</span></div>' % (h.e(label), where))
        ch = chapter_of(part, pkg, f)
        body.append(["<code>%s</code>" % h.e(f), '<span class="num">%d</span>' % n, h.e(first_sentence(d)),
                     '<a href="#%s">%s</a>' % (ch, CH[ch])])
    flush()
    n1 = sum(1 for r in rows if r[0] == 1)
    n2 = sum(1 for r in rows if r[0] == 2)
    return '<p>共 %d 個檔案：遊戲程式 %d 個、開發用 %d 個。</p>' % (len(rows), n1, n2) + "".join(out)
