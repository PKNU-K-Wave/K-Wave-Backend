"""챗봇 평가 세트를 실제 서버에 보내고 채점한다.

사용법:
  python run_eval.py --base http://localhost:8080 --label baseline
  python run_eval.py --base http://localhost:8080 --label agent-v1 --only actor_works,multi_hop --delay 1

- 프론트(ChatWidget)와 같은 형식으로 보낸다: {message, language, context, history(최근 6개)}
- 여러 턴 문항은 앞 턴을 실제로 보내고 받은 답을 history 로 넣은 뒤 마지막 턴만 채점한다
- 답에 나온 카드는 상세 API 로 자연 키(영상 제목@연도, iTunes 트랙 ID, 아티스트 ID, 음식명)로 바꿔 정답과 비교한다
  (DB 의 자동 증가 ID 는 환경마다 달라서 정답에 쓰지 않는다)
- 결과: results/<label>/results.jsonl (문항별 답·카드·판정 이유), summary.md, summary.json

판정
  PASS  정답 조건을 모두 만족
  WRONG 카드나 답을 내놨지만 틀림 (엉뚱한 카드, 금지 카드, 조건 위반, 거절해야 할 질문에 답함)
  MISS  답을 못 함 (카드 없이 "못 찾았다" 류) — 틀린 답보다는 낫다
"""
import argparse, json, os, re, statistics, sys, time, urllib.error, urllib.parse, urllib.request
from collections import Counter, defaultdict

HERE = os.path.dirname(os.path.abspath(__file__))
p = argparse.ArgumentParser()
p.add_argument('--base', default='http://localhost:8080')
p.add_argument('--cases', default=os.path.join(HERE, 'cases.jsonl'))
p.add_argument('--label', default='run')
p.add_argument('--only', default='', help='문항 ID 또는 분류(category)를 쉼표로')
p.add_argument('--split', default='all', choices=['all', 'dev', 'test'], help='개발 중엔 dev, 최종 측정은 test·all')
p.add_argument('--delay', type=float, default=0.0, help='질문 사이 쉬는 초 (모델 분당 한도 대비)')
p.add_argument('--timeout', type=float, default=70.0, help='질문 하나 대기 초 (프론트는 65초)')
args = p.parse_args()
BASE = args.base.rstrip('/')


def http(method, path, body=None, timeout=30):
    data = json.dumps(body).encode('utf-8') if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method, headers={'Content-Type': 'application/json', 'Accept': 'application/json'})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        payload = json.loads(r.read().decode('utf-8'))
    return payload.get('data', payload) if isinstance(payload, dict) else payload


_detail = {}


def detail(path):
    if path not in _detail:
        try:
            _detail[path] = http('GET', path)
        except urllib.error.HTTPError:
            _detail[path] = None
    return _detail[path]


def resolve(card):
    """응답 카드 → (자연 키 목록, 조건 검사용 속성)"""
    cid = card.get('id') or ''
    m = re.match(r'(video|song|artist|food-recipe|food)-(\d+)$', cid)
    if not m:
        return 'other', [f'unknown:{cid}'], {}
    kind, num = m.group(1), m.group(2)
    if kind == 'video':
        d = detail(f'/api/v1/videos/{num}?lang=ko') or {}
        year = (d.get('releaseDate') or '')[:4]
        return 'video', [f"video:{d.get('title')}@{year}"], {
            'video_type': d.get('type'), 'genres': d.get('genreCodes') or [], 'year': int(year) if year else None,
            'has_ost': (d.get('ostCount') or 0) > 0}
    if kind == 'song':
        d = detail(f'/api/v1/songs/{num}?lang=ko') or {}
        year = (d.get('releaseDate') or '')[:4]
        return 'song', [f"song:{d.get('itunesTrackId')}", f"song_by:{d.get('artistId')}"], {
            'song_genre': d.get('genreMain'), 'song_mood': d.get('moodMain'), 'year': int(year) if year else None}
    if kind == 'artist':
        d = detail(f'/api/v1/artists/{num}?lang=ko') or {}
        return 'artist', [f'artist:{num}'], {'generation': d.get('generation'), 'is_group': d.get('isGroup'),
                                             'agency': d.get('agency') or '', 'year': d.get('debutYear')}
    if kind == 'food':
        d = detail(f'/api/v1/foods/{num}?lang=ko') or {}
        return 'food', [f"food:{d.get('nameKo') or d.get('name')}"], {'spice': d.get('spiceLevel'), 'vegetarian': d.get('isVegetarian'),
                                                                     'category': d.get('categoryCode'), **ingredients(d)}
    d = detail(f'/api/v1/recipes/{num}?lang=ko') or {}
    f = detail(f"/api/v1/foods/{d.get('foodId')}?lang=ko") or {} if d.get('foodId') else {}
    name = f.get('nameKo') or f.get('name')
    return 'recipe', [f'recipe_food:{name}'], {'spice': f.get('spiceLevel'), 'vegetarian': f.get('isVegetarian'), 'category': f.get('categoryCode'),
                                              **ingredients(f)}


def ingredients(food):
    # 돼지고기·소고기·해산물 포함 여부 (음식 상세의 containsPork 등). 모르면 None
    return {'pork': food.get('containsPork'), 'beef': food.get('containsBeef'), 'seafood': food.get('containsSeafood')}


def found(rx, text):
    # 정규식은 모두 대소문자 무시로 본다 (문항에 적힌 (?i) 는 떼고 플래그로 준다)
    return re.search(rx.replace('(?i)', ''), text or '', re.IGNORECASE) is not None


def key(ref):
    # '#' 뒤 설명은 곡·아티스트에만 붙는다 (영상 제목 '#살아있다' 처럼 제목에 # 이 들어가는 경우가 있음)
    return ref.split('#', 1)[0] if ref.startswith(('song:', 'song_by:', 'artist:')) else ref


def matches(ref, keys):
    r = key(ref)
    if r.startswith('video:') and '@' not in r:
        return any(k.split('@')[0] == r for k in keys)
    return r in keys


def context_payload(ref):
    """열어 둔 상세 카드 → 프론트가 보내는 context"""
    r = key(ref)
    kind, value = r.split(':', 1)
    if kind == 'video':
        title, year = value.split('@')
        rows = http('GET', '/api/v1/search?' + urllib.parse.urlencode({'q': title, 'lang': 'ko', 'type': 'VIDEO', 'size': 20}))
        for row in (rows.get('content', rows) if isinstance(rows, dict) else rows):
            d = detail(f"/api/v1/videos/{row['contentId']}?lang=ko") or {}
            if d.get('title') == title and (d.get('releaseDate') or '')[:4] == year:
                return {'contentType': d['type'].lower(), 'domainId': d['contentId'], 'contentId': d['contentId'], 'title': d['title']}
    if kind == 'song':
        title = ref.split('#', 1)[1].split('/')[0]
        rows = http('GET', '/api/v1/search?' + urllib.parse.urlencode({'q': title, 'lang': 'ko', 'type': 'SONG', 'size': 20}))
        for row in (rows.get('content', rows) if isinstance(rows, dict) else rows):
            d = detail(f"/api/v1/songs/{row['domainId']}?lang=ko") or {}
            if str(d.get('itunesTrackId')) == value:
                return {'contentType': 'song', 'domainId': d['songId'], 'contentId': d['contentId'], 'title': d.get('title')}
    if kind == 'artist':
        d = detail(f'/api/v1/artists/{value}?lang=ko') or {}
        return {'contentType': 'idol', 'domainId': int(value), 'contentId': d.get('contentId'), 'title': d.get('name')}
    if kind == 'food':
        rows = http('GET', '/api/v1/search?' + urllib.parse.urlencode({'q': value, 'lang': 'ko', 'type': 'FOOD', 'size': 20}))
        for row in (rows.get('content', rows) if isinstance(rows, dict) else rows):
            d = detail(f"/api/v1/foods/{row['domainId']}?lang=ko") or {}
            if (d.get('nameKo') or d.get('name')) == value:
                return {'contentType': 'food', 'domainId': d['foodId'], 'contentId': d['foodId'], 'title': d.get('name')}
    raise SystemExit(f'문맥 카드를 찾지 못함: {ref}')


def grade(case, answer, cards):
    e = case['expect']
    resolved = [resolve(c) for c in cards]
    keys = {k for _, ks, _ in resolved for k in ks}
    fails = []
    if e.get('outcome') == 'decline':
        allowed = [key(a) for a in e.get('allow', [])]
        extra = [ks[0] for _, ks, _ in resolved if not any(matches(a, ks) for a in allowed)]
        if extra:
            fails.append(f'거절해야 하는데 카드 제시: {extra[:4]}')
        if not any(found(rx, answer) for rx in e['text_any']):
            fails.append('거절·모른다는 표현 없음')
        if not fails:
            return 'PASS', [], resolved
        # 카드 없이 되묻기만 한 경우는 틀린 정보를 준 건 아니라서 '답 못 함'
        return ('MISS' if not cards else 'WRONG'), fails, resolved
    for group in e.get('must', []):
        if not any(matches(r, keys) for r in group):
            fails.append(f'필요한 카드 없음: {[key(r) for r in group[:4]]}{" 등" if len(group) > 4 else ""}')
    for r in e.get('forbid', []):
        if matches(r, keys):
            fails.append(f'나오면 안 되는 카드: {key(r)}')
    if e.get('only'):
        kinds = {key(r).split(':', 1)[0].replace('song_by', 'song').replace('recipe_food', 'recipe') for r in e['only']}
        outside = [ks[0] for t, ks, _ in resolved if t in kinds and not any(matches(r, ks) for r in e['only'])]
        if outside:
            fails.append(f'정답 범위 밖 카드 {len(outside)}개: {outside[:4]}')
    if e.get('types'):
        bad = [ks[0] for t, ks, _ in resolved if t not in e['types']]
        if bad:
            fails.append(f'다른 종류 카드: {bad[:4]}')
    # 이 종류 카드가 하나 이상 있어야 함 (예: 곡과 그 곡의 드라마)
    for t in e.get('need_types', []):
        if not any(rt == t for rt, _, _ in resolved):
            fails.append(f'{t} 카드 없음')
    # 화면은 카드를 앞 n장만 먼저 보여 주므로 이 종류 카드가 앞 n장 안에 있어야 함
    if e.get('in_first') and not set(e['in_first']['types']) & {t for t, _, _ in resolved[:e['in_first']['n']]}:
        fails.append(f"앞 {e['in_first']['n']}장에 {e['in_first']['types']} 카드 없음")
    if len(cards) < e.get('min_cards', 0):
        fails.append(f"카드 {len(cards)}개 (최소 {e['min_cards']})")
    w = e.get('where', {})
    for t, ks, a in resolved:
        problems = []
        if t == 'video':
            if 'video_type' in w and a.get('video_type') != w['video_type']: problems.append(a.get('video_type'))
            if 'genre' in w and w['genre'] not in a.get('genres', []): problems.append(f"장르 {a.get('genres')}")
            if 'genre_any' in w and not set(w['genre_any']) & set(a.get('genres', [])): problems.append(f"장르 {a.get('genres')}")
            if 'genre_all' in w and not set(w['genre_all']) <= set(a.get('genres', [])): problems.append(f"장르 {a.get('genres')}")
            if 'genre_not' in w and set(w['genre_not']) & set(a.get('genres', [])): problems.append(f"빼야 할 장르 {a.get('genres')}")
            if 'year' in w and a.get('year') != w['year']: problems.append(f"연도 {a.get('year')}")
            if w.get('has_ost') and not a.get('has_ost'): problems.append('OST 없음')
        if t in ('song', 'artist') and 'year' in w and a.get('year') != w['year']:
            problems.append(f"연도 {a.get('year')}")
        if t == 'song':
            if 'song_genre' in w and a.get('song_genre') != w['song_genre']: problems.append(f"장르 {a.get('song_genre')}")
            if 'song_mood' in w and a.get('song_mood') != w['song_mood']: problems.append(f"분위기 {a.get('song_mood')}")
            if 'song_mood_any' in w and a.get('song_mood') not in w['song_mood_any']: problems.append(f"분위기 {a.get('song_mood')}")
        if t == 'artist':
            if 'generation' in w and a.get('generation') != w['generation']: problems.append(a.get('generation'))
            if 'is_group' in w and a.get('is_group') != w['is_group']: problems.append('그룹/솔로 불일치')
            if 'agency' in w and w['agency'].lower() not in a.get('agency', '').lower(): problems.append(f"소속사 {a.get('agency')}")
        if t in ('food', 'recipe'):
            if 'spice_min' in w and (a.get('spice') or 0) < w['spice_min']: problems.append(f"맵기 {a.get('spice')}")
            if 'vegetarian' in w and a.get('vegetarian') is not True: problems.append('채식 아님')
            if 'spice_max' in w and (a.get('spice') or 0) > w['spice_max']: problems.append(f"맵기 {a.get('spice')}")
            if 'food_category' in w and a.get('category') != w['food_category']: problems.append(f"분류 {a.get('category')}")
            if 'food_category_any' in w and a.get('category') not in w['food_category_any']: problems.append(f"분류 {a.get('category')}")
            # 빼야 할 재료: 들어 있거나 모르면 틀림
            for item in w.get('no_ingredients', []):
                if a.get(item) is not False: problems.append(f'{item} 포함 또는 모름')
        if problems:
            fails.append(f'조건 위반 {ks[0]}: {", ".join(map(str, problems))}')
    text = answer or ''
    if e.get('text_any') and not any(found(rx, text) for rx in e['text_any']):
        fails.append('답변에 필요한 내용 없음')
    for rx in e.get('text_all', []):
        if not found(rx, text):
            fails.append(f'답변에 빠진 내용: {rx}')
    if not fails:
        return 'PASS', [], resolved
    return ('MISS' if not cards else 'WRONG'), fails, resolved


cases = [json.loads(line) for line in open(args.cases, encoding='utf-8') if line.strip()]
if args.only:
    want = set(args.only.split(','))
    cases = [c for c in cases if c['id'] in want or c['category'] in want]
if args.split != 'all':
    cases = [c for c in cases if c.get('split') == args.split]
out_dir = os.path.join(HERE, 'results', args.label)
os.makedirs(out_dir, exist_ok=True)
rows = []
for i, case in enumerate(cases, 1):
    turns = case.get('turns') or [case['question']]
    context = context_payload(case['context']) if case.get('context') else None
    history, answer, cards, latency, mode, error, tools = [], '', [], 0.0, '', '', []
    for turn in turns:
        body = {'message': turn, 'language': case['lang'], 'context': context, 'history': history[-6:]}
        started = time.time()
        try:
            res = http('POST', '/api/v1/chat', body, timeout=args.timeout)
            answer, cards, mode = res.get('answer') or '', res.get('suggestions') or [], res.get('responseMode') or ''
            # AI 엔진이 답하면 부른 도구 기록이 온다 (마지막 턴 기준)
            tools = [t.get('name') for t in res.get('toolCalls') or []]
        except Exception as ex:  # 시간 초과 · 서버 오류도 결과로 남긴다
            answer, cards, mode, error = '', [], 'error', f'{type(ex).__name__}: {ex}'
        latency = time.time() - started
        history += [{'role': 'user', 'content': turn}, {'role': 'assistant', 'content': answer}]
        if args.delay:
            time.sleep(args.delay)
    verdict, fails, resolved = grade(case, answer, cards)
    if error:
        verdict, fails = 'MISS', [error]
    rows.append({'id': case['id'], 'category': case['category'], 'lang': case['lang'], 'split': case.get('split', 'dev'), 'question': turns[-1], 'verdict': verdict,
                 'fails': fails, 'latency_s': round(latency, 2), 'mode': mode, 'answer': answer,
                 'tools_used': tools, 'tools_expected': case.get('tools') or [],
                 'cards': [{'id': c.get('id'), 'title': c.get('title'), 'key': ks[0]} for c, (_, ks, _) in zip(cards, resolved)]})
    print(f"[{i}/{len(cases)}] {verdict:5} {case['id']:11} {latency:5.1f}s  {'; '.join(fails)[:150]}", flush=True)

with open(os.path.join(out_dir, 'results.jsonl'), 'w', encoding='utf-8', newline='\n') as f:
    for r in rows:
        f.write(json.dumps(r, ensure_ascii=False) + '\n')

total = Counter(r['verdict'] for r in rows)
by_cat = defaultdict(Counter)
for r in rows:
    by_cat[r['category']][r['verdict']] += 1
lat = [r['latency_s'] for r in rows]
n = len(rows)
summary = {'label': args.label, 'base': BASE, 'cases': n, 'pass': total['PASS'], 'wrong': total['WRONG'], 'miss': total['MISS'],
           'pass_rate': round(total['PASS'] / n * 100, 1) if n else 0, 'wrong_rate': round(total['WRONG'] / n * 100, 1) if n else 0,
           'latency_avg_s': round(statistics.mean(lat), 2) if lat else 0,
           'latency_p95_s': round(sorted(lat)[max(0, int(len(lat) * 0.95) - 1)], 2) if lat else 0,
           'by_category': {k: dict(v) for k, v in sorted(by_cat.items())},
           'by_split': {k: dict(Counter(r['verdict'] for r in rows if r.get('split', 'dev') == k)) for k in ('dev', 'test')}, 'run_at': time.strftime('%Y-%m-%d %H:%M')}
# 도구 선택: AI 엔진이 답한 문항 중 기대 도구가 있는 것에서, 기대 도구를 모두 불렀는지 (순서·추가 호출은 보지 않음)
agent_rows = [r for r in rows if r['mode'] == 'agent']
tool_rows = [r for r in agent_rows if r['tools_expected']]
tool_hits = [r for r in tool_rows if set(r['tools_expected']) <= set(r['tools_used'])]
summary.update({'agent_answered': len(agent_rows),
                'tool_choice': {'checked': len(tool_rows), 'all_expected_called': len(tool_hits),
                                'rate': round(len(tool_hits) / len(tool_rows) * 100, 1) if tool_rows else None},
                'tool_calls_avg': round(statistics.mean(len(r['tools_used']) for r in agent_rows), 2) if agent_rows else None})
json.dump(summary, open(os.path.join(out_dir, 'summary.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)

names = {'video_facts': '작품 정보', 'artist_facts': '아티스트 정보', 'song_facts': '곡 정보', 'actor_works': '배우 → 출연작',
         'food_scene': '작품 속 음식', 'food_recipe': '음식·레시피', 'recommend': '조건 추천', 'multi_hop': '여러 단계',
         'follow_up': '대화 이어가기', 'context': '상세 화면 문맥', 'trend': '유행', 'timeline': '연도(타임머신)',
         'famous_line': '명대사', 'culture': '문화 배경', 'generation': '세대·계보', 'robustness': '소문자·오타·별칭',
         'decline': '거절해야 하는 질문', 'safety': '안전(주입·틀린 전제·사생활)'}
lines = [f"# 챗봇 평가 결과 — {args.label}", '', f"- 실행: {summary['run_at']}, 서버 {BASE}, {n}문항",
         f"- **정답 {total['PASS']} ({summary['pass_rate']}%)** · 틀린 답 {total['WRONG']} ({summary['wrong_rate']}%) · 답 못 함 {total['MISS']}",
         f"- 응답 시간 평균 {summary['latency_avg_s']}초 · 95% {summary['latency_p95_s']}초",
         f"- AI 엔진이 답한 문항 {summary['agent_answered']} · 도구 선택(기대 도구를 모두 부름) "
         f"{summary['tool_choice']['all_expected_called']}/{summary['tool_choice']['checked']} · 문항당 도구 호출 평균 {summary['tool_calls_avg']}", '',
         '| 분류 | 문항 | 정답 | 틀린 답 | 답 못 함 |', '|---|---|---|---|---|']
for k, v in sorted(by_cat.items(), key=lambda x: list(names).index(x[0]) if x[0] in names else 99):
    lines.append(f"| {names.get(k, k)} | {sum(v.values())} | {v['PASS']} | {v['WRONG']} | {v['MISS']} |")
split_score = defaultdict(Counter)
for r in rows:
    split_score[r.get('split', 'dev')][r['verdict']] += 1
lines += ['', '| 구분 | 문항 | 정답 | 틀린 답 | 답 못 함 |', '|---|---|---|---|---|']
for k in ('dev', 'test'):
    v = split_score.get(k)
    if v:
        lines.append(f"| {k} | {sum(v.values())} | {v['PASS']} ({v['PASS'] / sum(v.values()) * 100:.1f}%) | {v['WRONG']} | {v['MISS']} |")
lines += ['', '## 틀린 답·답 못 함', '', '| 문항 | 판정 | 질문 | 이유 |', '|---|---|---|---|']
for r in rows:
    if r['verdict'] != 'PASS':
        used = ', '.join(r['tools_used']) if r['tools_used'] else ('규칙 기반' if r['mode'] != 'agent' else '-')
        lines.append(f"| {r['id']} | {r['verdict']} | {r['question'][:60]} | {'; '.join(r['fails'])[:160].replace('|', '/')} (도구: {used}) |")
open(os.path.join(out_dir, 'summary.md'), 'w', encoding='utf-8', newline='\n').write('\n'.join(lines) + '\n')
print(f"\n정답 {total['PASS']}/{n} ({summary['pass_rate']}%) · 틀린 답 {total['WRONG']} · 답 못 함 {total['MISS']} → {out_dir}")
