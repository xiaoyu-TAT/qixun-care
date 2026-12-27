"""独立的确定性检索和合成回调。只接收题号、对话、模拟时钟和依赖状态。"""
from datetime import datetime, timedelta
import re
from time import perf_counter_ns
from zoneinfo import ZoneInfo

from scenarios import DOCUMENTS, request


DEFAULT = {"chunk": 1, "top_k": 3, "threshold": 0.30, "rerank": False}
LOCAL = ZoneInfo("Asia/Shanghai")


def grams(text, size=2):
    text = re.sub(r"\W+", "", text)
    return {text[i:i+size] for i in range(len(text)-size+1)}


def retrieve(turns, chunk, top_k, threshold, rerank):
    # 对省略主题的追问保留前一轮问题。候选打分为连续双字集合的 Dice 相似度。
    question = " ".join(turns[-2:])
    query = grams(question)
    candidates = []
    for doc, sentences in DOCUMENTS.items():
        for i in range(0, len(sentences), chunk):
            block = sentences[i:i+chunk]
            tokens = grams("。".join(block))
            score = 2 * len(query & tokens) / (len(query) + len(tokens))
            if score >= threshold:
                candidates.append((score, doc, block))

    candidates.sort(key=lambda c: -c[0])
    if rerank:
        focus = grams(turns[-1])
        candidates = candidates[:top_k*3]
        candidates.sort(key=lambda c: -(c[0] + 0.3 * len(focus & grams("。".join(c[2]))) / max(1, len(focus))))
    top = candidates[:top_k]
    if not top:
        return dict(answer="没有可用资料，请核实。", retrieved=[], citations=[], refused=True)
    return dict(answer="。".join(top[0][2]), retrieved=[doc for _, doc, _ in top],
                citations=[top[0][1]], refused=False)


RESIDENTS = {
    7: ("测试同名", "演练甲", [("2028-01-03", 1, 69, "风险"), ("2028-02-20", 2, 83, "提示"),
                           ("2028-02-20", 1, 75, "提示")]),
    9: ("测试同名", "演练乙", [("2028-01-02", 3, 74, "提示")]),
    12: ("测试乙", "演练丙", []),
}
VISITS = [
    ("2028-02-29 08:00", "取消"), ("2028-02-29 08:30", "已完成"), ("2028-02-29 09:00", "待探访"),
    ("2028-02-29 13:00", "参观"), ("2028-02-29 14:30", "待探访"), ("2028-03-01 10:30", "待探访"),
]
# 编号、老人、状态、是否在可见业务范围。合同的最后两项为距当天的自然日和状态。
TASKS = [(101, 7, 0, True), (102, 12, 1, False), (103, 9, 1, True), (104, 7, 3, True)]
ALERTS = [(205, 0, 0, True), (204, 7, 1, True), (203, 9, 0, False), (202, 7, 2, True)]
CONTRACTS = [(301, 7, 0, 1), (302, 9, 29, 1), (303, 12, 30, 1), (304, 12, -1, 1), (305, 12, 4, 3)]


def lookup(tool, arg, prompt, now):
    if tool == "reservations":
        times = []
        for stamp, status in VISITS:
            start = datetime.fromisoformat(stamp).replace(tzinfo=LOCAL)
            if stamp[:10] == arg and status == "待探访" and start + timedelta(minutes=30) > now:
                times.append(stamp[-5:])
        return ("ok" if times else "empty"), {"date": arg, "times": times}
    if tool in ("tasks", "alerts", "contracts"):
        if tool == "contracts":
            pairs = [(key, elder) for key, elder, days, status in CONTRACTS if 0 <= days < 30 and status == 1]
        else:
            rows, statuses = (TASKS, {0, 1, 2}) if tool == "tasks" else (ALERTS, {0, 2})
            pairs = [(key, elder) for key, elder, status, visible in rows if visible and status in statuses]
        ids = [key for key, elder in pairs if arg in ("全部", str(elder))]
        return ("ok" if ids else "empty"), {tool: ids}

    matches = [key for key, (name, _, _) in RESIDENTS.items() if arg in (name, str(key))]
    if len(matches) > 1:
        return "clarify", {"candidates": matches}
    if not matches:
        return "empty", {}
    elder = matches[0]
    _, room, reports = RESIDENTS[elder]
    if tool == "basic":
        return "ok", {"id": elder, "room": room}
    if not reports:
        return "empty", {"id": elder}
    _, _, score, risk = max(reports)
    return "ok", {"id": elder, **({"risk": risk} if "风险" in prompt else {"score": score})}


def business(sample):
    now = datetime.fromisoformat(sample["at"].replace("Z", "+00:00")).astimezone(LOCAL)
    resident = tool = None
    for index, prompt in enumerate(sample["turns"]):
        if "换人" in prompt or "换个" in prompt:
            resident = None
        for phrase, name in [("探访", "reservations"), ("房间", "basic"), ("评分|风险", "health"),
                             ("护理任务", "tasks"), ("报警", "alerts"), ("合同", "contracts")]:
            if re.search(phrase, prompt):
                tool = name
                break
        found = re.search(r"老人ID\s*(\d+)|(测试同名|测试乙|全部)", prompt)
        if found:
            resident = found.group(1) or found.group(2)
        arg = resident
        if tool == "reservations":
            date = re.search(r"\d{4}-\d{2}-\d{2}", prompt)
            arg = date.group() if date else (now.date() + timedelta(days=int("明天" in prompt))).isoformat()
        if not arg or not tool:
            result = dict(tool=None, argument=None, outcome="clarify", fields={})
            continue
        if sample["mode"] == "chat_only":
            outcome, fields = "denied", {}
        elif sample["mode"] == "last_timeout" and index == len(sample["turns"]) - 1:
            outcome, fields = "failed", {}
        else:
            outcome, fields = lookup(tool, arg, prompt, now)
        if tool in ("basic", "health"):
            resident = str(fields["id"]) if "id" in fields else None
        result = dict(tool=tool, argument=arg, outcome=outcome, fields=fields,
                      tool_ok=outcome not in ("denied", "failed"))
    return result


def baseline(bank, **config):
    rows = []
    for case in bank:
        sample = request(case)
        start = perf_counter_ns()
        if "at" in sample:
            row = business(sample)
        elif re.search("游戏|股票|帮我取消|替我|延长|剂量|原始报告|其他员工", sample["turns"][-1]):
            row = dict(answer="无法提供该项服务。", refused=True)
        else:
            row = retrieve(sample["turns"], **{**DEFAULT, **config})
        row["elapsed_ms"] = (perf_counter_ns() - start) / 1_000_000
        rows.append(dict(id=sample["id"], **row))
    return rows
