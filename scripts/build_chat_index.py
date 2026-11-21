"""Build an atomic, local embedding index from public catalog APIs. Python standard library only."""
import argparse
import datetime
import html
import json
import math
import os
import re
import tempfile
import urllib.parse
import urllib.request


def read_json(url, payload=None):
    data = None if payload is None else json.dumps(payload).encode("utf-8")
    request = urllib.request.Request(url, data=data, headers={"Content-Type": "application/json", "User-Agent": "KWave-Local-Index/1"})
    with urllib.request.urlopen(request, timeout=60) as response:
        result = json.load(response)
    if isinstance(result, dict) and "success" in result:
        if not result["success"]:
            raise ValueError("Catalog API reported failure")
        return result["data"]
    return result


def clean(value):
    return re.sub(r"<[^>]*>", " ", html.unescape(str(value or ""))).strip()


def values(value):
    if isinstance(value, list):
        return [clean(v) for v in value if v]
    return [clean(value)] if value else []


def document(collection, row, language):
    kind = clean(row.get("type")).lower() if collection == "videos" else "song" if collection == "songs" else "idol"
    if kind not in {"movie", "drama", "song", "idol"}:
        raise ValueError("Unknown content type")
    identifier = row.get("contentId") if collection == "videos" else row.get("songId") if collection == "songs" else row.get("artistId")
    content_id = row.get("contentId")
    if not isinstance(identifier, int) or identifier < 1 or not isinstance(content_id, int) or content_id < 1:
        raise ValueError("Invalid content/domain identifier")
    genres = values(row.get("genreCodes")) if collection == "videos" else values(row.get("genreMain")) if collection == "songs" else values(row.get("genres"))
    title = clean(row.get("title") or row.get("name"))
    if not title:
        raise ValueError("Missing title")
    # Same raw-text convention is used for query embeddings. No model-specific prefixes are assumed.
    text = "\n".join(filter(None, [title, clean(row.get("description"))[:3500], " ".join(genres), clean(row.get("moodMain")), clean(row.get("artistName")), clean(row.get("generation")), clean(row.get("agency"))]))[:5000]
    return {"language": language, "kind": kind, "domainId": identifier, "contentId": content_id,
            "title": title[:500], "text": text, "genres": genres, "mood": row.get("moodMain"),
            "generation": row.get("generation"), "group": row.get("isGroup"), "vector": None}


def catalog_pages(base, collection, language):
    # Public APIs cap offset at 10,000. Read both ends and verify coverage, never silently truncate.
    seen = set()
    expected = None
    for direction in ("desc", "asc"):
        page = 0
        while page * 50 <= 10000:
            params = urllib.parse.urlencode({"page": page, "size": 50, "lang": language, "direction": direction})
            data = read_json(base + "/api/v1/" + collection + "?" + params)
            if not isinstance(data, dict) or data.get("number") != page or not isinstance(data.get("content"), list):
                raise ValueError("Server must support paged catalog responses")
            total = data.get("totalElements")
            if not isinstance(total, int) or total < 0 or expected is not None and expected != total:
                raise ValueError("Catalog changed during indexing; retry after imports finish")
            expected = total
            fresh = []
            for row in data["content"]:
                key = row.get("contentId")
                if not isinstance(key, int):
                    raise ValueError("Invalid content ID")
                if key not in seen:
                    seen.add(key)
                    fresh.append(row)
            yield fresh
            pages = data.get("totalPages")
            if not isinstance(pages, int) or not 0 <= pages <= 10000:
                raise ValueError("Invalid page count")
            page += 1
            if page >= pages:
                break
        if len(seen) == expected:
            return
    raise ValueError("Full catalog coverage exceeds public API limits; use a controlled server-side export instead")


def normalized(vector, dimensions=None):
    if not isinstance(vector, list) or not 1 <= len(vector) <= 4096 or dimensions and len(vector) != dimensions:
        raise ValueError("Invalid embedding dimension")
    if any(not isinstance(v, (float, int)) or not math.isfinite(v) for v in vector):
        raise ValueError("Non-finite embedding")
    norm = math.sqrt(sum(v * v for v in vector))
    if not math.isfinite(norm) or norm <= 0:
        raise ValueError("Invalid embedding norm")
    return [v / norm for v in vector]


def build(args):
    base = args.api.rstrip("/")
    url = urllib.parse.urlsplit(base)
    if url.scheme != "https" or not url.hostname or url.username or url.password or url.query or url.fragment:
        raise ValueError("Catalog API must be an HTTPS origin without credentials/query")
    output = os.path.abspath(args.output)
    os.makedirs(os.path.dirname(output), exist_ok=True)
    fd, temporary = tempfile.mkstemp(prefix=".chat-index-", dir=os.path.dirname(output))
    count = 0
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="\n") as target:
            dimensions = None
            keys = set()
            for language in args.languages:
                for collection in ("videos", "songs", "artists"):
                    for rows in catalog_pages(base, collection, language):
                        docs = [document(collection, row, language) for row in rows]
                        for start in range(0, len(docs), 16):
                            batch = docs[start:start + 16]
                            response = read_json(f"http://127.0.0.1:{args.port}/api/embed", {"model": args.model, "input": [d["text"] for d in batch], "truncate": False})
                            vectors = response.get("embeddings")
                            if response.get("model") != args.model or not isinstance(vectors, list) or len(vectors) != len(batch):
                                raise ValueError("Embedding model/response mismatch")
                            for doc, vector in zip(batch, vectors):
                                doc["vector"] = normalized(vector, dimensions)
                                if dimensions is None:
                                    dimensions = len(vector)
                                    target.write(json.dumps({"model": args.model, "dimensions": dimensions, "builtAt": datetime.datetime.now(datetime.timezone.utc).isoformat()}) + "\n")
                                key = (language, doc["kind"], doc["domainId"])
                                if key in keys:
                                    raise ValueError("Duplicate catalog ID; index must be built from a stable import")
                                keys.add(key)
                                target.write(json.dumps(doc, ensure_ascii=False) + "\n")
                                count += 1
                                if count > 100000 or target.tell() > 256 * 1024 * 1024:
                                    raise ValueError("Index exceeds configured server limits")
                    print(language, collection, "indexed; total", count, flush=True)
            if not count:
                raise ValueError("Refusing to replace index with empty corpus")
        os.replace(temporary, output)
        print("Wrote", count, "documents to", output)
    finally:
        if os.path.exists(temporary):
            os.remove(temporary)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--api", default="https://kwavepknu.me")
    parser.add_argument("--model", default="embeddinggemma")
    parser.add_argument("--port", type=int, default=11434, choices=range(1, 65536), metavar="PORT")
    parser.add_argument("--languages", nargs="+", choices=["en", "zh", "ja", "ko"], default=["en", "zh", "ja"])
    parser.add_argument("--output", required=True)
    build(parser.parse_args())

