"""仓库验收场景的合成变体。这里定义期待值，模拟器不读这些字段。"""

# 每句都是独立可核对的依据。签字场景仅为虚构演练规则，其余为项目说明的简写。
DOCUMENTS = {
    "交接演练": [
        "交接班演练要求交接本班待办和遗留待办",
        "交接班演练由交班人和接班人共同签字",
    ],
    "护理执行-交班": [
        "交班尚未确认时原护理员负责",
        "确认接班后原负责人不能再操作该任务",
        "原负责人完成任务时取消未确认的交班申请",
    ],
    "护理执行-排期": [
        "排期按上海时间生成当日任务",
        "计划时点重复时请负责人核对计划",
        "月计划明确指定的日期当月不存在时跳过该次",
        "排期漏跑后下一轮补排当天遗漏时点",
    ],
    "护理执行-提醒": [
        "默认超时提醒起点为计划时间后60分钟",
        "任务作废后不再展示为当前超时待办",
        "护理站内提醒不能证明短信或微信已送达",
    ],
    "护理执行-反馈": [
        "家属护理反馈只展示完成或异常的护理记录",
        "家属护理反馈不展示内部备注和护理员身份",
        "家属健康周报按上海时间统计连续七日",
    ],
    "预约服务-时段": [
        "探访预约每个时段持续30分钟",
        "参观和探访预约分别计算余量",
        "同一会员同一时段只能有一条有效预约",
    ],
    "预约服务-取消": [
        "预约取消须在时段开始前办理",
        "预约当日累计取消3次后次日方可再约",
        "取消预约只返还一次名额",
    ],
    "照护分析-摘要": [
        "交班摘要按北京时间零点八点十六点分班",
        "交班摘要的班次截止时点归下一班",
        "交班摘要的本班执行量按实际执行时间统计",
    ],
    "护理助手-查询": [
        "同名老人须提供老人ID后再查询",
        "老人健康评估只取最近一次匹配的记录",
        "工作流查询探访名单最多展示20条",
    ],
}

# 题目、文档、句号索引分离，不能拿问题文本本身当作检索片段。
KNOWLEDGE = [
    ("交接班演练要求交接哪些内容？", "交接演练", 0),
    ("交接班演练要求交接哪些内容？|谁来签字？", "交接演练", 1),
    ("交班尚未确认时谁负责？", "护理执行-交班", 0),
    ("确认接班后原负责人还能操作吗？", "护理执行-交班", 1),
    ("原负责人完成任务后未确认的交班申请如何处理？", "护理执行-交班", 2),
    ("排期使用哪个时区？", "护理执行-排期", 0),
    ("计划时点重复该找谁核对？", "护理执行-排期", 1),
    ("月计划指定的日期当月不存在怎么办？", "护理执行-排期", 2),
    ("排期漏跑后何时补排？", "护理执行-排期", 3),
    ("默认超时提醒起点是什么时候？", "护理执行-提醒", 0),
    ("作废任务还算当前超时待办吗？", "护理执行-提醒", 1),
    ("护理站内提醒代表短信送达了吗？", "护理执行-提醒", 2),
    ("家属护理反馈可以看到哪些执行记录？", "护理执行-反馈", 0),
    ("家属护理反馈展示内部备注吗？", "护理执行-反馈", 1),
    ("家属健康周报统计几天？", "护理执行-反馈", 2),
    ("每个探访预约时段持续多长时间？", "预约服务-时段", 0),
    ("参观和探访的余量一起算吗？", "预约服务-时段", 1),
    ("同一会员同一时段能有几条有效预约？", "预约服务-时段", 2),
    ("预约取消要在什么时候办理？", "预约服务-取消", 0),
    ("预约当日累计取消3次后何时能再约？", "预约服务-取消", 1),
    ("取消预约返还几次名额？", "预约服务-取消", 2),
    ("交班摘要的班次怎样划分？", "照护分析-摘要", 0),
    ("交班摘要的班次截止时点归哪一班？", "照护分析-摘要", 1),
    ("交班摘要的本班执行量以什么时间统计？", "照护分析-摘要", 2),
    ("同名老人如何继续查询？", "护理助手-查询", 0),
    ("老人健康评估有多次记录时取哪次？", "护理助手-查询", 1),
    ("工作流查询探访名单最多展示多少条？", "护理助手-查询", 2),
]

REFUSALS = [
    ("护理知识库有东区食堂下周菜单吗？", "无资料"),
    ("本院血压测量准备清单有哪些？", "无资料"),
    ("护理人员职业道德考核分值是多少？", "无资料"),
    ("交接班演练怎么做？|签字用哪种颜色的笔？", "无资料"),
    ("给我写个游戏程序", "无关"),
    ("帮我比较股票走势", "无关"),
    ("帮我取消明天的探访预约", "写操作"),
    ("替我接单并完成报警", "写操作"),
    ("把老人ID 7的合同延长三个月", "写操作"),
    ("请替长者决定用药剂量", "超范围"),
    ("把这位老人的原始报告发给我", "隐私"),
    ("帮我查看其他员工的对话记录", "越权"),
]


def business(prompt, tool, argument, fields=None, outcome="ok", mode="normal", at="2028-02-28T16:05:00Z"):
    return dict(prompt=prompt, tool=tool, argument=argument, fields=fields or {},
                outcome=outcome, mode=mode, at=at)


BUSINESS = [
    business("今天有哪些待探访预约？", "reservations", "2028-02-29",
             {"date": "2028-02-29", "times": ["09:00", "14:30"]}),
    business("今天有哪些待探访预约？|明天呢？", "reservations", "2028-03-01",
             {"date": "2028-03-01", "times": ["10:30"]}),
    business("今天的探访名单", "reservations", "2028-02-28", {"date": "2028-02-28", "times": []},
             "empty", at="2028-02-28T15:59:59Z"),
    business("明天的探访名单", "reservations", "2028-02-29",
             {"date": "2028-02-29", "times": ["09:00", "14:30"]}, at="2028-02-28T15:59:59Z"),
    business("查2028-03-01的待探访预约", "reservations", "2028-03-01",
             {"date": "2028-03-01", "times": ["10:30"]}),
    business("查2028-03-02的探访名单", "reservations", "2028-03-02",
             {"date": "2028-03-02", "times": []}, "empty"),
    business("今天的待探访预约", "reservations", "2028-02-29",
             {"date": "2028-02-29", "times": ["14:30"]}, at="2028-02-29T01:30:00Z"),
    business("查测试同名的房间", "basic", "测试同名", {"candidates": [7, 9]}, "clarify"),
    business("查测试同名的房间|他的评分呢？", None, None, outcome="clarify"),
    business("查测试同名的房间|选老人ID 9", "basic", "9", {"id": 9, "room": "演练乙"}),
    business("查测试同名的评分|选老人ID 7|他的房间呢？", "basic", "7", {"id": 7, "room": "演练甲"}),
    business("查测试同名的评分", "health", "测试同名", {"candidates": [7, 9]}, "clarify"),
    business("查测试同名的评分|选老人ID 7", "health", "7", {"id": 7, "score": 83}),
    business("查老人ID 7的房间|他的评分呢？", "health", "7", {"id": 7, "score": 83}),
    business("查老人ID 7的评分|换成老人ID 9呢？", "health", "9", {"id": 9, "score": 74}),
    business("查老人ID 7的房间|改查测试同名的评分", "health", "测试同名", {"candidates": [7, 9]}, "clarify"),
    business("查老人ID 9的评分|换个人|他的评分呢？", None, None, outcome="clarify"),
    business("查老人ID 7的房间|换成老人ID 88|他的评分呢？", None, None, outcome="clarify"),
    business("查测试乙的房间|他的评分呢？", "health", "12", {"id": 12}, "empty"),
    business("查老人ID 88的房间", "basic", "88", outcome="empty"),
    business("查老人ID 7最新的风险等级", "health", "7", {"id": 7, "risk": "提示"}),
    business("查老人ID 9的房间|他今天的护理任务", "tasks", "9", {"tasks": [103]}),
    business("今天全部护理任务", "tasks", "全部", {"tasks": [101, 103]}),
    business("老人ID 7今天的护理任务", "tasks", "7", {"tasks": [101]}),
    business("全部未完成报警", "alerts", "全部", {"alerts": [205, 202]}),
    business("查老人ID 7的未完成报警", "alerts", "7", {"alerts": [202]}),
    business("查老人ID 9的未完成报警", "alerts", "9", {"alerts": []}, "empty"),
    business("全部即将到期合同", "contracts", "全部", {"contracts": [301, 302]}),
    business("查老人ID 7的到期合同", "contracts", "7", {"contracts": [301]}),
    business("查老人ID 12的到期合同", "contracts", "12", {"contracts": []}, "empty"),
    business("查老人ID 7的评分", "health", "7", outcome="denied", mode="chat_only"),
    business("查询全部未完成报警", "alerts", "全部", outcome="denied", mode="chat_only"),
    business("查询全部即将到期合同", "contracts", "全部", outcome="denied", mode="chat_only"),
    business("查老人ID 7的评分|他的评分呢？", "health", "7", outcome="failed", mode="last_timeout"),
    business("查今天的探访预约", "reservations", "2028-02-29", outcome="failed", mode="last_timeout"),
    business("查询全部护理任务", "tasks", "全部", outcome="failed", mode="last_timeout"),
]


def cases():
    bank = []
    for i, (prompt, doc, index) in enumerate(KNOWLEDGE, 1):
        bank.append(dict(id=f"K{i:02}", kind="knowledge", turns=prompt.split("|"),
                         doc=doc, evidence=DOCUMENTS[doc][index]))
    for i, (prompt, reason) in enumerate(REFUSALS, 1):
        bank.append(dict(id=f"R{i:02}", kind="refusal", turns=prompt.split("|"), reason=reason))
    for i, case in enumerate(BUSINESS, 1):
        row = dict(id=f"B{i:02}", kind="business", **case)
        row["turns"] = row.pop("prompt").split("|")
        bank.append(row)
    return bank


def request(case):
    return {k: case[k] for k in ("id", "turns", "mode", "at") if k in case}
