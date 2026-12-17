"""작품별 비슷한 작품 목록 만들기 (#167).

작품마다 장르 + 개요 + 한국적 배경 설명을 Gemini 임베딩(gemini-embedding-001)으로 바꾸고,
코사인 유사도로 드라마·영화 각각 가까운 30편을 K-Video/k_video_similar.csv 에 쓴다.
서버는 모델을 돌리지 않고 이 CSV 를 적재한 목록(video_similar)만 읽는다.

제목은 글에 넣지 않는다 (제목 글자가 비슷한 작품끼리 묶이는 것을 막으려고).

준비: Google AI Studio 키를 환경변수 GEMINI_API_KEY 에 넣는다. 키를 코드나 git 에 넣지 않는다.
      (GEMINI_API_KEY_PREVIEW 는 읽지 않는다)
사용:
  python scripts/build_video_similar.py <K-Wave-Data 경로> --dry-run   # 작품 수·호출 수·예상 비용만 (API 호출 없음)
  python scripts/build_video_similar.py <K-Wave-Data 경로>             # 임베딩 계산 → CSV 쓰기
캐시: 계산한 임베딩을 작품 ID·글 해시와 함께 --cache 파일(기본 ~/.cache/kwave/video_embeddings.jsonl)에 저장해,
      다시 돌리면 글이 바뀐 작품만 호출한다.
"""
import argparse
import csv
import hashlib
import json
import os
import pathlib
import sys
import time
import urllib.error
import urllib.request

MODEL = "gemini-embedding-001"
DIMENSIONS = 768
BATCH_SIZE = 100
TOP_PER_TYPE = 30
# gemini-embedding-001 유료 단가 (입력 1M 토큰당 달러, 2026-12 기준 공식 가격표). 무료 등급이면 0
PRICE_PER_MILLION = 0.15
URL = f"https://generativelanguage.googleapis.com/v1beta/models/{MODEL}:batchEmbedContents"
TYPES = {"드라마": "drama", "영화": "movie"}


def read_works(data_dir):
    """k_video_base.csv + k_video_background.csv → [{id, type, title, text}]"""
    base = pathlib.Path(data_dir) / "K-Video"
    with open(base / "k_video_background.csv", encoding="utf-8-sig", newline="") as f:
        backgrounds = {row["작품_ID"]: row["한국적_배경_설명"] for row in csv.DictReader(f)}
    works = []
    with open(base / "k_video_base.csv", encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            kind = TYPES.get(row["세부유형"].strip())
            if kind is None:
                raise SystemExit(f"모르는 세부유형: {row['세부유형']} ({row['ID']})")
            works.append({"id": row["ID"].strip(), "type": kind, "title": row["제목"].strip(),
                          "text": document_text(row["장르"], row["개요"], backgrounds.get(row["ID"], ""))})
    ids = [w["id"] for w in works]
    if len(ids) != len(set(ids)):
        raise SystemExit("작품 ID 중복")
    return works


def document_text(genres, overview, background):
    parts = [f"장르: {genres.strip()}" if genres.strip() else "", f"줄거리: {overview.strip()}" if overview.strip() else "",
             f"한국적 배경: {background.strip()}" if background.strip() else ""]
    return "\n".join(p for p in parts if p)


def text_hash(text):
    return hashlib.sha1(f"{MODEL}|{DIMENSIONS}|{text}".encode("utf-8")).hexdigest()


def load_cache(path):
    cache = {}
    if path.exists():
        with open(path, encoding="utf-8") as f:
            for line in f:
                if line.strip():
                    item = json.loads(line)
                    cache[(item["id"], item["hash"])] = item["vector"]
    return cache


def embed_batch(texts, api_key):
    body = {"requests": [{"model": f"models/{MODEL}", "content": {"parts": [{"text": t}]},
                          "taskType": "SEMANTIC_SIMILARITY", "outputDimensionality": DIMENSIONS} for t in texts]}
    data = json.dumps(body).encode("utf-8")
    for attempt in range(4):
        request = urllib.request.Request(URL, data=data, method="POST",
                                         headers={"x-goog-api-key": api_key, "Content-Type": "application/json"})
        try:
            with urllib.request.urlopen(request, timeout=120) as response:
                result = json.load(response)
            vectors = [e["values"] for e in result["embeddings"]]
            if len(vectors) != len(texts):
                raise ValueError(f"임베딩 수가 다름: {len(vectors)} != {len(texts)}")
            return vectors
        except urllib.error.HTTPError as e:
            # 과부하·한도 초과는 잠시 뒤 다시, 그 밖의 오류(키·요청 형식)는 바로 멈춤
            if e.code not in (429, 500, 503) or attempt == 3:
                raise SystemExit(f"임베딩 요청 실패: HTTP {e.code}")
            time.sleep(10 * (attempt + 1))
    raise SystemExit("임베딩 요청 실패")


def neighbors(works, vectors, top):
    """작품마다 드라마·영화 각각 코사인 유사도가 높은 top 편 → [(기준 index, 비슷한 index, 순위, 점수)]"""
    import numpy as np
    matrix = np.asarray(vectors, dtype=np.float64)
    norms = np.linalg.norm(matrix, axis=1, keepdims=True)
    if np.any(norms == 0) or not np.all(np.isfinite(matrix)):
        raise SystemExit("잘못된 임베딩 (0 벡터 또는 NaN)")
    matrix = matrix / norms
    scores = matrix @ matrix.T
    np.fill_diagonal(scores, -np.inf)
    types = np.array([w["type"] for w in works])
    rows = []
    for i in range(len(works)):
        for kind in TYPES.values():
            candidates = np.where(types == kind)[0]
            ordered = candidates[np.argsort(-scores[i, candidates], kind="stable")]
            ordered = [j for j in ordered if j != i][:top]
            rows.extend((i, int(j), rank, float(scores[i, j])) for rank, j in enumerate(ordered, 1))
    return rows


def write_csv(path, works, rows):
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(".tmp")
    with open(tmp, "w", encoding="utf-8-sig", newline="") as f:
        writer = csv.writer(f, lineterminator="\n")
        writer.writerow(["tmdb_id", "video_type", "video_title", "similar_tmdb_id", "similar_video_type",
                         "similar_video_title", "rank", "score"])
        for i, j, rank, score in rows:
            writer.writerow([works[i]["id"], works[i]["type"], works[i]["title"], works[j]["id"], works[j]["type"],
                             works[j]["title"], rank, f"{score:.4f}"])
    os.replace(tmp, path)


def main():
    parser = argparse.ArgumentParser(description="작품별 비슷한 작품 목록 (Gemini 임베딩)")
    parser.add_argument("data_dir", help="K-Wave-Data 경로")
    parser.add_argument("--dry-run", action="store_true", help="호출 수·예상 비용만 출력 (API 호출 없음)")
    parser.add_argument("--cache", default=str(pathlib.Path.home() / ".cache" / "kwave" / "video_embeddings.jsonl"))
    parser.add_argument("--out", help="출력 CSV (기본 <K-Wave-Data>/K-Video/k_video_similar.csv)")
    parser.add_argument("--top", type=int, default=TOP_PER_TYPE, help="드라마·영화 각각 몇 편까지")
    args = parser.parse_args()

    works = read_works(args.data_dir)
    cache_path = pathlib.Path(args.cache)
    cache = load_cache(cache_path)
    pending = [w for w in works if (w["id"], text_hash(w["text"])) not in cache]
    chars = sum(len(w["text"]) for w in pending)
    requests = -(-len(pending) // BATCH_SIZE)
    # 한국어는 글자당 토큰이 1 보다 적어 실제는 이보다 적다 (글자 수 = 넉넉한 상한)
    print(f"작품 {len(works)}편 (드라마 {sum(w['type'] == 'drama' for w in works)}, 영화 {sum(w['type'] == 'movie' for w in works)}), "
          f"새로 계산 {len(pending)}편 · 요청 {requests}번 · 글자 {chars:,}자 · 예상 비용 최대 ${chars / 1e6 * PRICE_PER_MILLION:.3f}")
    if args.dry_run:
        return
    if pending:
        api_key = os.environ.get("GEMINI_API_KEY", "").strip()
        if not api_key:
            raise SystemExit("환경변수 GEMINI_API_KEY 가 비어 있습니다.")
        cache_path.parent.mkdir(parents=True, exist_ok=True)
        with open(cache_path, "a", encoding="utf-8") as f:
            for start in range(0, len(pending), BATCH_SIZE):
                batch = pending[start:start + BATCH_SIZE]
                for work, vector in zip(batch, embed_batch([w["text"] for w in batch], api_key)):
                    cache[(work["id"], text_hash(work["text"]))] = vector
                    f.write(json.dumps({"id": work["id"], "hash": text_hash(work["text"]), "vector": vector}) + "\n")
                print(f"  {min(start + BATCH_SIZE, len(pending))}/{len(pending)}", flush=True)
                time.sleep(1)
    vectors = [cache[(w["id"], text_hash(w["text"]))] for w in works]
    rows = neighbors(works, vectors, args.top)
    out = pathlib.Path(args.out) if args.out else pathlib.Path(args.data_dir) / "K-Video" / "k_video_similar.csv"
    write_csv(out, works, rows)
    print(f"{len(rows):,}줄 → {out}")


if __name__ == "__main__":
    sys.exit(main())
