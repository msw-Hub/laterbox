"""Claude Code 대화 기록에서 구간별 토큰 사용량을 담당(메인 세션, 서브에이전트)별로 센다.

사용: python -I infra/scripts/agent-usage.py <세션.jsonl> [--from 2026-12-15T03:50] [--to 2026-12-15T07:14]

- 시각은 이 PC의 시간대로 적는다. 생략하면 세션 전체를 센다.
- 환산 비용은 API 단가로 바꾼 비교용 값이다. 구독 한도에서 깎이는 양과 같지 않다.
- 대화 내용은 출력하지 않는다. Antigravity(Gemini) 사용량은 이 기록에 없어 세지 않는다.
"""
import argparse
import json
import sys
from datetime import datetime
from pathlib import Path

# 100만 토큰당 달러: 새 입력, 캐시 쓰기, 캐시 읽기, 출력 (claude-api 스킬의 2026-11-03 단가표, 캐시 쓰기는 입력의 1.25배로 계산)
PRICES = {
    "opus-5-5": (4, 5, 0.2, 20),
    "sonnet-5-5": (2, 2.5, 0.1, 10),
    "haiku-5-5": (0.1, 0.125, 0.01, 0.5),
}
USAGE_KEYS = ("input_tokens", "cache_creation_input_tokens", "cache_read_input_tokens", "output_tokens")


def read_requests(path, start, end):
    """기록 파일에서 구간 안의 모델 요청을 중복 없이 모은다."""
    requests = {}
    with path.open(encoding="utf-8", errors="replace") as lines:
        for line in lines:
            # 1. 쓰는 중이라 잘린 줄은 건너뛴다
            try:
                record = json.loads(line)
            except json.JSONDecodeError:
                continue
            message = record.get("message")
            if not isinstance(message, dict) or not message.get("usage") or not record.get("timestamp"):
                continue
            # 2. 구간 밖의 요청을 뺀다
            when = datetime.fromisoformat(record["timestamp"].replace("Z", "+00:00"))
            if (start and when < start) or (end and when >= end):
                continue
            # 3. 응답 하나가 여러 줄로 나뉘어 기록되므로 메시지 ID마다 마지막 값만 남긴다
            requests[message.get("id")] = (message.get("model") or "", message["usage"])
    return list(requests.values())


def agent_name(path):
    """서브에이전트 기록 옆의 메타 파일에서 에이전트 종류를 얻는다."""
    meta = path.with_suffix(".meta.json")
    if not meta.exists():
        return "(종류 모름)"
    return json.loads(meta.read_text(encoding="utf-8")).get("agentType") or "(종류 모름)"


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser(description="구간별 토큰 사용량 집계")
    parser.add_argument("session", type=Path)
    parser.add_argument("--from", dest="start")
    parser.add_argument("--to", dest="end")
    args = parser.parse_args()
    start = datetime.fromisoformat(args.start).astimezone() if args.start else None
    end = datetime.fromisoformat(args.end).astimezone() if args.end else None

    # 1. 메인 세션 파일과 그 세션이 띄운 서브에이전트 파일을 모은다
    files = [("메인 세션", args.session)]
    for path in sorted((args.session.with_suffix("") / "subagents").glob("*.jsonl")):
        files.append((agent_name(path), path))

    # 2. 담당별로 요청 수, 토큰, 환산 비용을 더한다
    totals = {}
    unknown_models = set()
    for name, path in files:
        for model, usage in read_requests(path, start, end):
            price = None
            for key, value in PRICES.items():
                if key in model:
                    price = value
            if price is None:
                if model != "<synthetic>":
                    unknown_models.add(model)
                continue
            counts = [usage.get(key) or 0 for key in USAGE_KEYS]
            row = totals.setdefault(name, {"requests": 0, "fresh": 0, "cached": 0, "output": 0, "cost": 0.0})
            row["requests"] += 1
            row["fresh"] += counts[0] + counts[1]
            row["cached"] += counts[2]
            row["output"] += counts[3]
            for count, unit in zip(counts, price):
                row["cost"] += count * unit / 1_000_000

    # 3. 비용이 큰 순서로 표를 출력한다
    total_cost = sum(row["cost"] for row in totals.values())
    print("| 담당 | 요청 | 새 입력 | 캐시 읽기 | 출력 | 환산 비용($) | 비중 |")
    print("|---|---:|---:|---:|---:|---:|---:|")
    for name, row in sorted(totals.items(), key=lambda item: -item[1]["cost"]):
        share = 100 * row["cost"] / total_cost if total_cost else 0
        print(f"| {name} | {row['requests']:,} | {row['fresh']:,} | {row['cached']:,} | {row['output']:,} | {row['cost']:.2f} | {share:.1f}% |")
    print(f"\n합계 환산 비용: ${total_cost:.2f}")
    if unknown_models:
        print(f"단가표에 없어 뺀 모델: {', '.join(sorted(unknown_models))}")


if __name__ == "__main__":
    main()
