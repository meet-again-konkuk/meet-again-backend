from html import escape
from math import ceil
from pathlib import Path
import sys

sys.path.insert(0, str(Path.home() / ".agents/skills/diagram-response"))
import elk_layout

HERE = Path(__file__).resolve().parent
OUTPUT = HERE.parent / "2026-12-10-point-domain-제거-아키텍처.html"


def node(key, name, *details, group=None, state="old", layer=None):
    size = elk_layout.node_box(name, details)
    item = dict(id=key, group=group, state=state, **size)
    if layer:
        item["layer"] = layer
    return item


def linear(nodes):
    return [(left["id"], right["id"]) for left, right in zip(nodes, nodes[1:])]


def svg(graph_id, description, nodes, pairs, groups=()):
    edges = [dict(id=f"edge-{i}", src=left, dst=right) for i, (left, right) in enumerate(pairs)]
    placed = elk_layout.layout(nodes, edges, groups, {"elk.layered.spacing.nodeNodeBetweenLayers": "52"})
    issues = elk_layout.problems(placed, edges)
    if issues:
        raise ValueError("\n".join(issues))
    marker = f"{graph_id}-arrow"
    width, height = (ceil(placed[axis]) + 20 for axis in ("width", "height"))
    parts = [
        f'<svg role="img" aria-label="{escape(description)}" viewBox="0 0 {width} {height}" width="{width}" height="{height}">',
        f'<defs><marker id="{marker}" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto"><path class="head" d="M 0 0 L 10 5 L 0 10 z"/></marker></defs>',
        '<g transform="translate(10 10)">',
    ]
    for group in groups:
        x, y, w, h = placed["groups"][group["id"]]
        parts.append(f'<rect class="group" x="{x}" y="{y}" width="{w}" height="{h}" rx="11"/>')
        parts.append(f'<text class="group-name" x="{x + 12}" y="{y + 21}">{escape(group["title"])}</text>')
    for edge in edges:
        path = elk_layout.rounded_path(placed["edges"][edge["id"]], 0)
        parts.append(f'<path class="arrow" d="{path}" marker-end="url(#{marker})"/>')
    for item in nodes:
        x, y, w, h = placed["nodes"][item["id"]]
        parts.append(f'<rect class="node {item["state"]}" x="{x}" y="{y}" width="{w}" height="{h}" rx="9"/>')
        y += item["baseline"]
        for kind, lines in (("node-name", item["name_lines"]), ("node-detail", item["detail_lines"])):
            for line in lines:
                parts.append(f'<text class="{kind}" x="{x + 13}" y="{y}">{escape(line)}</text>')
                y += 15
    return "\n".join(parts + ["</g></svg>"])


modules = [
    dict(id="batch", title="ma-boot-batch"),
    dict(id="domain", title="ma-domain-core"),
    dict(id="storage", title="ma-file-storage"),
    dict(id="web", title="ma-boot-web"),
    dict(id="db", title="ma-db-core"),
]
module_nodes = [
    node("caller", "Spring Batch", "탈퇴 완료 Job", layer="FIRST"),
    node("job", "MemberWithdrawalCompleteJobConfig", "Reader·Processor·Writer", group="batch"),
    node("processor", "MemberBackupItemProcessor", group="batch"),
    node("writer", "MemberPurgeItemWriter", group="batch"),
    node("archiver", "MemberBackupArchiver", group="domain"),
    node("collector", "MemberWithdrawalBackupCollector", "point 조회 2회 제거", group="domain", state="mod"),
    node("cleaner", "MemberDataCleaner", "point 삭제 호출 제거", group="domain", state="mod"),
    node("backup", "MemberWithdrawalBackup", "JSON 필드 2개 제거", group="domain", state="mod"),
    node("port", "MemberBackupStorage", group="domain"),
    node("local", "LocalMemberBackupStorage", "로컬 검증의 저장 방식", group="storage"),
    node("points-routes", "GET · POST /api/points", "라우트 제거", group="web", state="mod"),
    node("ddl", "20261210_drop_point_tables.sql", "DROP TABLE IF EXISTS 6문", group="db", state="new"),
]
module_edges = [
    ("caller", "job"), ("job", "processor"), ("job", "writer"), ("processor", "archiver"),
    ("archiver", "collector"), ("collector", "backup"), ("archiver", "port"), ("port", "local"),
    ("writer", "cleaner"),
]
batch = [
    node("reader", "ExpiredWithdrawalMemberItemReader", "1. 만료 조건으로 회원을 조회"),
    node("processor", "MemberBackupItemProcessor", "2. MemberBackupArchiver 호출"),
    node("writer", "MemberPurgeItemWriter", "3. MemberDataCleaner 호출"),
]
deploy = [
    node("release", "새 코드 배포"),
    node("smoke", "배치·API smoke", "탈퇴 batch와 주요 API 확인"),
    node("count", "COUNT(*)", "실행 직전 table 6개 확인"),
    node("drop", "DROP", "migration 실행", state="new"),
]
template = (HERE / "page.html").read_text()
for key, rendered in {
    "@@MODULES@@": svg("modules", "탈퇴 완료 배치와 point 삭제 영역의 모듈 배치", module_nodes, module_edges, modules),
    "@@BATCH@@": svg("batch", "탈퇴 완료 배치의 Reader, Processor, Writer 순서", batch, linear(batch)),
    "@@DEPLOY@@": svg("deployment", "코드 배포, 배치와 API 확인, table row 수 확인, DROP 순서", deploy, linear(deploy)),
}.items():
    template = template.replace(key, rendered)
OUTPUT.write_text(template)
