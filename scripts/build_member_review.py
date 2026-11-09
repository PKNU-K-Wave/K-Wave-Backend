"""collect_member_candidates.py 결과로 멤버·사진 검수 페이지(HTML 파일 하나)를 만든다.

사용법:
    python scripts/build_member_review.py <member_candidates.json> <출력 HTML> [--split 이름1,이름2,...]
예시:
    python scripts/build_member_review.py ./member-review/member_candidates.json ./member-review/member_review.html
    python scripts/build_member_review.py ./member-review/member_candidates.json ./member-review/member_review.html --split 정주찬,김상은

--split 을 주면 그룹을 사람 수만큼 나눠 member_review(이름).html 을 따로 만든다. 멤버 수가 비슷하고 확인 필요 그룹이
고르게 가도록 나누며, 내려받는 CSV 이름에도 (이름)이 붙는다. 각자 받은 멤버 CSV 는 머리글만 빼고 이어 붙이면 된다.

검수 페이지(브라우저로 열기):
    - 그룹마다 멤버와 사진 후보를 보여 준다. 자동으로 고른 사진에 체크가 돼 있고, 클릭하면 바뀐다.
    - 멤버 이름(한글·영문), 현재·탈퇴 여부를 고치고, 멤버를 추가·삭제할 수 있다.
    - 그룹·솔로 표시가 비어 있던 아티스트는 그룹인지 솔로인지 정한다.
    - 고친 내용은 브라우저에 자동 저장된다. 진행 상황 파일로 내보내고 불러올 수도 있다.
    - "멤버 CSV 내려받기" → K-Wave-Data/K-Pop/k_music_member.csv,
      "그룹·솔로 CSV 내려받기" → 빈칸이던 아티스트의 group_or_solo 값 (k_music_artist.csv 에 반영)
"""

import json
import os
import sys


def main():
    args = sys.argv[1:]
    names = []
    if "--split" in args:
        i = args.index("--split")
        names = [n.strip() for n in args[i + 1].split(",") if n.strip()]
        args = args[:i] + args[i + 2:]
    if len(args) != 2:
        print(__doc__, file=sys.stderr)
        sys.exit(1)
    with open(args[0], encoding="utf-8") as f:
        data = json.load(f)
    if not names:
        write_page(args[1], data["groups"], "")
        return
    stem, ext = os.path.splitext(args[1])
    for name, groups in zip(names, split_groups(data["groups"], len(names))):
        write_page(f"{stem}({name}){ext}", groups, name)


# 멤버가 많은 그룹부터 지금 가장 적게 맡은 사람에게 준다. 확인 필요 그룹은 먼저 같은 방식으로 나눠 고르게 퍼뜨린다.
# 한 사람 안에서는 원래 순서를 지킨다
def split_groups(groups, count):
    loads = [0] * count
    assigned = [[] for _ in range(count)]
    flagged = [g for g in groups if g["flags"]]
    plain = [g for g in groups if not g["flags"]]
    for part in (flagged, plain):
        for group in sorted(part, key=lambda g: -len(g["members"])):
            target = min(range(count), key=lambda i: (loads[i], len(assigned[i])))
            assigned[target].append(group)
            loads[target] += max(len(group["members"]), 1)
    order = {g["artist_id"]: i for i, g in enumerate(groups)}
    return [sorted(part, key=lambda g: order[g["artist_id"]]) for part in assigned]


def write_page(path, groups, owner):
    payload = json.dumps({"groups": groups}, ensure_ascii=False).replace("</", "<\\/")
    suffix = f"({owner})" if owner else ""
    title = f"멤버 검수 - {owner}" if owner else "멤버 검수"
    page = (TEMPLATE.replace("__DATA__", payload)
            .replace("__SUFFIX__", json.dumps(suffix, ensure_ascii=False))
            .replace("__TITLE__", title))
    with open(path, "w", encoding="utf-8") as f:
        f.write(page)
    members = sum(len(g["members"]) for g in groups)
    flagged = sum(1 for g in groups if g["flags"])
    print(f"검수 페이지를 만들었습니다: {path} (그룹 {len(groups)}팀, 멤버 {members}명, 확인 필요 {flagged}팀)",
          file=sys.stderr)


TEMPLATE = r"""<!doctype html>
<html lang="ko">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>__TITLE__</title>
<style>
  :root { --bg:#f6f7f9; --card:#fff; --text:#1d2433; --muted:#6b7280; --line:#e5e7eb; --accent:#2563eb;
          --warn:#b45309; --warn-bg:#fef3c7; --ok:#15803d; --ok-bg:#dcfce7; --danger:#b91c1c; }
  * { box-sizing:border-box; }
  body { margin:0; font:14px/1.5 -apple-system, "Segoe UI", "Malgun Gothic", sans-serif; background:var(--bg); color:var(--text); }
  header { position:sticky; top:0; z-index:5; background:var(--card); border-bottom:1px solid var(--line); padding:10px 16px;
           display:flex; flex-wrap:wrap; gap:8px; align-items:center; }
  header h1 { font-size:16px; margin:0 12px 0 0; }
  .progress { color:var(--muted); margin-right:auto; }
  button, select, input { font:inherit; }
  button { border:1px solid var(--line); background:var(--card); border-radius:6px; padding:5px 10px; cursor:pointer; }
  button.primary { background:var(--accent); border-color:var(--accent); color:#fff; }
  button.danger { color:var(--danger); }
  main { max-width:1200px; margin:0 auto; padding:16px; }
  .notice { background:var(--card); border:1px solid var(--line); border-radius:8px; padding:12px 16px; margin-bottom:16px; }
  .notice ul { margin:6px 0 0; padding-left:20px; }
  .group { background:var(--card); border:1px solid var(--line); border-radius:10px; margin-bottom:16px; }
  .group.done { border-color:#86efac; }
  .group-head { display:flex; flex-wrap:wrap; gap:8px; align-items:center; padding:12px 16px; border-bottom:1px solid var(--line); }
  .group-head h2 { font-size:16px; margin:0; }
  .meta { color:var(--muted); font-size:12px; }
  .flag { background:var(--warn-bg); color:var(--warn); border-radius:999px; padding:1px 8px; font-size:12px; }
  .done-toggle { margin-left:auto; display:flex; gap:6px; align-items:center; }
  .member { display:grid; grid-template-columns:260px 1fr; gap:12px; padding:12px 16px; border-bottom:1px solid var(--line); }
  .member:last-child { border-bottom:0; }
  .member.removed { opacity:.35; }
  .fields { display:flex; flex-direction:column; gap:6px; }
  .fields label { display:flex; gap:6px; align-items:center; font-size:12px; color:var(--muted); }
  .fields input[type=text] { flex:1; border:1px solid var(--line); border-radius:6px; padding:4px 6px; color:var(--text); min-width:0; }
  .photos { display:flex; flex-wrap:wrap; gap:8px; align-items:flex-start; }
  .photo { width:128px; border:2px solid transparent; border-radius:8px; cursor:pointer; background:var(--bg); overflow:hidden; }
  .photo.picked { border-color:var(--accent); box-shadow:0 0 0 2px #bfdbfe; }
  .photo img { width:128px; height:150px; object-fit:cover; object-position:top; display:block; background:#e5e7eb; }
  .photo .cap { padding:3px 5px; font-size:11px; color:var(--muted); line-height:1.3; word-break:break-all; }
  .photo .src { font-weight:600; color:var(--text); }
  .photo .warn { color:var(--warn); }
  .none { width:128px; height:150px; display:flex; align-items:center; justify-content:center; text-align:center; color:var(--muted);
          border:2px dashed var(--line); border-radius:8px; cursor:pointer; }
  .none.picked { border-color:var(--accent); color:var(--accent); }
  .solo-note { padding:12px 16px; color:var(--muted); }
  .filters { display:flex; gap:6px; align-items:center; }
  @media (max-width:720px) { .member { grid-template-columns:1fr; } }
</style>
</head>
<body>
<header>
  <h1>__TITLE__</h1>
  <span class="progress" id="progress"></span>
  <span class="filters">
    <select id="filter">
      <option value="all">전체 그룹</option>
      <option value="flagged">확인 필요만</option>
      <option value="todo">검수 안 한 그룹만</option>
    </select>
  </span>
  <button id="exportProgress">진행 상황 저장</button>
  <button id="importProgress">진행 상황 불러오기</button>
  <button class="primary" id="exportMembers">멤버 CSV 내려받기</button>
  <button class="primary" id="exportGroupType">그룹·솔로 CSV 내려받기</button>
  <input type="file" id="progressFile" accept=".json" hidden>
</header>
<main>
  <div class="notice">
    <b>검수 방법</b>
    <ul>
      <li>자동으로 고른 사진에 파란 테두리가 있어요. 다른 사진을 클릭하면 바뀌고, 맞는 사진이 없으면 "사진 없음"을 눌러요.</li>
      <li>이름·현재/탈퇴를 고치고, 빠진 멤버는 "멤버 추가", 잘못 들어간 사람은 "제외"를 눌러요.</li>
      <li>그룹을 다 봤으면 오른쪽 위 "검수 완료"를 체크해요. 고친 내용은 이 브라우저에 자동 저장돼요.</li>
      <li>사진 아래 <span class="warn">⚠ 이름 검색</span> 표시는 이름으로만 찾은 사진이라 다른 사람일 수 있어요. Deezer 사진도 이름으로 찾아서 동명이인일 수 있어요. Spotify 사진은 그 사람의 Spotify ID로 찾아서 정확해요.</li>
      <li>위키미디어 사진은 화면에 작성자·라이선스를 표시해야 해요(CSV에 함께 저장돼요). Spotify 사진은 "Spotify 제공" 표시와 링크가 필요해요.</li>
    </ul>
  </div>
  <div id="groups"></div>
</main>
<script>
const DATA = __DATA__;
// 나눠 받은 파일끼리 브라우저 저장 공간이 겹치지 않게 담당자 이름을 붙인다
const SUFFIX = __SUFFIX__;
const STORE_KEY = "kwave-member-review-v1" + SUFFIX;

// 수집 결과에서 검수 상태를 만든다. 저장된 상태가 있으면 그걸 쓴다
function initialState() {
  const groups = {};
  for (const g of DATA.groups) {
    groups[g.artist_id] = {
      done: false,
      type: g.group_or_solo || (g.mb_type === "Person" ? "솔로" : "그룹"),
      members: g.members.map(m => ({
        key: m.mb_id || m.qid || ("m" + m.order),
        name: m.name_ko || m.name || "",
        name_en: m.name_en || "",
        former: !!m.former,
        removed: false,
        pick: m.pick === null || m.pick === undefined ? -1 : m.pick,
        photos: m.photos,
        sources: m.sources,
      })),
    };
  }
  return { groups };
}

let state;
try {
  const saved = JSON.parse(localStorage.getItem(STORE_KEY) || "null");
  state = saved && saved.groups ? saved : initialState();
} catch (e) {
  state = initialState();
}

function save() {
  try { localStorage.setItem(STORE_KEY, JSON.stringify(state)); } catch (e) { /* 저장 실패해도 화면은 동작 */ }
  renderProgress();
}

function el(tag, attrs = {}, ...children) {
  const node = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs)) {
    if (k === "class") node.className = v;
    else if (k.startsWith("on")) node.addEventListener(k.slice(2), v);
    else if (v !== undefined && v !== null && v !== false) node.setAttribute(k, v === true ? "" : v);
  }
  for (const c of children.flat()) node.append(c instanceof Node ? c : document.createTextNode(c ?? ""));
  return node;
}

function renderProgress() {
  const all = Object.values(state.groups);
  const done = all.filter(g => g.done).length;
  document.getElementById("progress").textContent = `검수 완료 ${done} / ${all.length}팀`;
}

function render() {
  const filter = document.getElementById("filter").value;
  const root = document.getElementById("groups");
  root.replaceChildren();
  for (const g of DATA.groups) {
    const gs = state.groups[g.artist_id];
    if (filter === "flagged" && !g.flags.length) continue;
    if (filter === "todo" && gs.done) continue;
    root.append(renderGroup(g, gs));
  }
  renderProgress();
}

function renderGroup(g, gs) {
  const box = el("section", { class: "group" + (gs.done ? " done" : ""), id: "g-" + g.artist_id });
  const typeSelect = el("select", { onchange: e => { gs.type = e.target.value; save(); render(); } },
    ...["그룹", "솔로"].map(t => el("option", { value: t, selected: gs.type === t }, t)));
  const doneBox = el("input", { type: "checkbox", checked: gs.done, onchange: e => { gs.done = e.target.checked; save(); box.classList.toggle("done", gs.done); } });
  box.append(el("div", { class: "group-head" },
    el("h2", {}, `${g.name}`),
    el("span", { class: "meta" }, `${g.name_en || ""} · ${g.artist_id} · MusicBrainz: ${g.mb_name || "없음"}${g.mb_type ? " (" + g.mb_type + ")" : ""}`),
    !g.group_or_solo ? el("span", { class: "flag" }, "원본 그룹·솔로 빈칸") : "",
    ...g.flags.map(f => el("span", { class: "flag" }, f)),
    el("label", {}, "구분 ", typeSelect),
    el("label", { class: "done-toggle" }, doneBox, "검수 완료")));
  if (gs.type === "솔로") {
    box.append(el("div", { class: "solo-note" }, "솔로로 표시하면 멤버를 내보내지 않아요."));
    return box;
  }
  gs.members.forEach((m, i) => box.append(renderMember(gs, m, i)));
  box.append(el("div", { class: "solo-note" }, el("button", { onclick: () => {
    gs.members.push({ key: "new" + Date.now(), name: "", name_en: "", former: false, removed: false, pick: -1, photos: [], sources: ["직접 추가"] });
    save(); render();
  } }, "+ 멤버 추가")));
  return box;
}

function renderMember(gs, m, index) {
  const row = el("div", { class: "member" + (m.removed ? " removed" : "") });
  const input = (label, key) => el("label", {}, label,
    el("input", { type: "text", value: m[key], oninput: e => { m[key] = e.target.value; save(); } }));
  const former = el("select", { onchange: e => { m.former = e.target.value === "former"; save(); } },
    el("option", { value: "current", selected: !m.former }, "현재 멤버"),
    el("option", { value: "former", selected: m.former }, "탈퇴 멤버"));
  const fields = el("div", { class: "fields" },
    el("b", {}, `${index + 1}. ${m.name || m.name_en || "(이름 없음)"}`),
    input("한글", "name"), input("영문", "name_en"),
    el("label", {}, "상태 ", former),
    el("span", { class: "meta" }, "출처: " + (m.sources || []).join(", ")),
    el("div", {},
      el("button", { onclick: () => move(gs, index, -1) }, "↑"), " ",
      el("button", { onclick: () => move(gs, index, 1) }, "↓"), " ",
      el("button", { class: "danger", onclick: () => { m.removed = !m.removed; save(); render(); } }, m.removed ? "다시 넣기" : "제외")));
  const photos = el("div", { class: "photos" });
  m.photos.forEach((p, i) => {
    const cap = el("div", { class: "cap" },
      el("span", { class: "src" }, p.source), p.searched ? el("span", { class: "warn" }, " ⚠ 이름 검색") : "",
      el("br"), (p.title || "").slice(0, 60), el("br"), `${p.author || ""} · ${p.license || ""}`.slice(0, 60), " ",
      p.page ? el("a", { href: p.page, target: "_blank", rel: "noopener", onclick: e => e.stopPropagation() }, "원본") : "");
    photos.append(el("div", { class: "photo" + (m.pick === i ? " picked" : ""), onclick: () => { m.pick = i; save(); render(); } },
      el("img", { src: p.url, loading: "lazy", alt: m.name }), cap));
  });
  photos.append(el("div", { class: "none" + (m.pick === -1 ? " picked" : ""), onclick: () => { m.pick = -1; save(); render(); } }, "사진 없음"));
  row.append(fields, photos);
  return row;
}

function move(gs, index, delta) {
  const target = index + delta;
  if (target < 0 || target >= gs.members.length) return;
  [gs.members[index], gs.members[target]] = [gs.members[target], gs.members[index]];
  save(); render();
}

function csvCell(value) {
  const s = value === null || value === undefined ? "" : String(value);
  return /[",\n]/.test(s) ? '"' + s.replace(/"/g, '""') + '"' : s;
}

function download(name, text, type) {
  const blob = new Blob([text], { type });
  const a = el("a", { href: URL.createObjectURL(blob), download: name });
  document.body.append(a); a.click(); a.remove();
}

document.getElementById("exportMembers").addEventListener("click", () => {
  const header = ["artist_id", "member_order", "name", "name_en", "is_former", "photo_url", "photo_source", "photo_author", "photo_license", "photo_page"];
  const lines = [header.join(",")];
  for (const g of DATA.groups) {
    const gs = state.groups[g.artist_id];
    if (gs.type === "솔로") continue;
    let order = 0;
    for (const m of gs.members) {
      if (m.removed || !(m.name || m.name_en)) continue;
      const p = m.pick >= 0 ? m.photos[m.pick] : null;
      lines.push([g.artist_id, ++order, m.name, m.name_en, m.former ? "Y" : "N",
        p ? p.url : "", p ? p.source : "", p ? p.author : "", p ? p.license : "", p ? p.page : ""].map(csvCell).join(","));
    }
  }
  download(`k_music_member${SUFFIX}.csv`,"﻿" + lines.join("\n") + "\n", "text/csv");
});

document.getElementById("exportGroupType").addEventListener("click", () => {
  const lines = ["artist_id,artist_name,group_or_solo"];
  for (const g of DATA.groups) {
    if (!g.group_or_solo) lines.push([g.artist_id, g.name, state.groups[g.artist_id].type].map(csvCell).join(","));
  }
  download(`group_or_solo_fill${SUFFIX}.csv`,"﻿" + lines.join("\n") + "\n", "text/csv");
});

document.getElementById("exportProgress").addEventListener("click", () =>
  download(`member_review_progress${SUFFIX}.json`,JSON.stringify(state), "application/json"));
document.getElementById("importProgress").addEventListener("click", () => document.getElementById("progressFile").click());
document.getElementById("progressFile").addEventListener("change", async e => {
  const file = e.target.files[0];
  if (!file) return;
  try {
    const loaded = JSON.parse(await file.text());
    if (!loaded.groups) throw new Error("형식이 다릅니다");
    state = loaded; save(); render();
  } catch (err) {
    alert("진행 상황 파일을 읽지 못했어요: " + err.message);
  }
});
document.getElementById("filter").addEventListener("change", render);
render();
</script>
</body>
</html>
"""


if __name__ == "__main__":
    main()
