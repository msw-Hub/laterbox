"""앱과 같은 지시문·입력으로 Ollama를 직접 불러 요약을 비교한다. DB는 읽기만 한다.

실행: python -I docs/summary-experiments/run_experiment.py <temperature> <반복> <모델>...
Ollama는 127.0.0.1:11434에 임시로 열어 둔 상태여야 한다(확인 뒤 닫는다).
"""
import html
import json
import re
import secrets
import subprocess
import sys
import time
import urllib.request

ARTICLES = (11, 16, 20)
MAX_CHARS = 10000
JAVA = 'backend/src/main/java/com/laterbox/infra/ollama/SummaryPrompt.java'
OUT = 'docs/summary-experiments/results.jsonl'


def java_prompt():
    """SummaryPrompt.java의 SYSTEM, REMINDER 문구를 그대로 읽는다."""
    source = open(JAVA, encoding='utf-8').read().replace('\r\n', '\n')
    block = re.search(r'String SYSTEM = """\n(.*?)""";', source, re.S).group(1)
    system = '\n'.join(line[12:] for line in block.split('\n'))
    reminder = re.search(r'String REMINDER = "(.*?)";', source).group(1)
    return system, reminder


def load_articles():
    """비교할 글의 정제 본문에서 글자만 뽑는다(Jsoup text()의 근사)."""
    sql = ("select json_agg(json_build_object('id', a.id, 'title', a.title, 'html', c.content_html) order by a.id) "
           "from articles a join article_contents c on c.article_id = a.id "
           f"where a.id in {ARTICLES}")
    raw = subprocess.run(['docker', 'exec', '-i', 'laterbox-db-1', 'sh', '-c',
                          'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -At'],
                         input=sql, capture_output=True, encoding='utf-8', check=True).stdout
    articles = json.loads(raw)
    for article in articles:
        text = html.unescape(re.sub(r'<[^>]+>', ' ', article.pop('html')))
        text = re.sub(r'\s+', ' ', text).strip()
        text = re.sub(r'>{3,}', '>>', re.sub(r'<{3,}', '<<', text))
        article['text'] = text[:MAX_CHARS]
    return articles


def main():
    temperature, repeat, models = float(sys.argv[1]), int(sys.argv[2]), sys.argv[3:]
    system, reminder = java_prompt()
    schema = {'type': 'object', 'required': ['lines', 'keywords'], 'properties': {
        'lines': {'type': 'array', 'items': {'type': 'string'}, 'minItems': 3, 'maxItems': 5},
        'keywords': {'type': 'array', 'items': {'type': 'string', 'maxLength': 30}, 'minItems': 3, 'maxItems': 5}}}
    articles = load_articles()
    for model in models:
        for article in articles:
            for run in range(1, repeat + 1):
                nonce = secrets.token_hex(8)
                opening, closing = f'<<<본문 시작 {nonce}>>>', f'<<<본문 끝 {nonce}>>>'
                body = {'model': model, 'stream': False, 'think': False, 'format': schema,
                        'options': {'num_ctx': 16384, 'num_predict': 1024, 'temperature': temperature},
                        'messages': [{'role': 'system', 'content': system % (opening, closing)},
                                     {'role': 'user',
                                      'content': f"{opening}\n{article['text']}\n{closing}\n{reminder}"}]}
                request = urllib.request.Request('http://127.0.0.1:11434/api/chat',
                                                 data=json.dumps(body).encode(),
                                                 headers={'Content-Type': 'application/json'})
                started = time.time()
                with urllib.request.urlopen(request, timeout=1200) as response:
                    answer = json.load(response)
                record = {'model': model, 'temperature': temperature, 'article': article['id'], 'run': run,
                          'seconds': round(time.time() - started), 'prompt_tokens': answer.get('prompt_eval_count'),
                          'output_tokens': answer.get('eval_count'), 'done_reason': answer.get('done_reason'),
                          'content': answer['message']['content']}
                with open(OUT, 'a', encoding='utf-8') as out:
                    out.write(json.dumps(record, ensure_ascii=False) + '\n')
                print(model, article['id'], run, record['seconds'], record['done_reason'], flush=True)


main()
