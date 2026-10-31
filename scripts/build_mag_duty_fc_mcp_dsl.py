import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
graph = json.loads((ROOT / "tmp_dify_fc_graph_new.json").read_text(encoding="utf-8"))
features = {
    "opening_statement": (
        "你好，我是 MAG 晨间值班助手（Function Calling + MAG MCP）。"
        "可以问设备在线情况、最近飞行任务、某个任务详情或未处理告警。"
        "下发任务请到飞行任务页确认。"
    ),
    "suggested_questions": [
        "当前有几台设备在线？",
        "最近飞行任务什么状态？",
        "有哪些未处理告警？",
    ],
    "suggested_questions_after_answer": {"enabled": False},
    "speech_to_text": {"enabled": False},
    "text_to_speech": {"enabled": False, "language": "", "voice": ""},
    "retriever_resource": {"enabled": False},
    "sensitive_word_avoidance": {"enabled": False},
    "file_upload": {},
}
dsl = {
    "app": {
        "name": "MAG晨间值班问询-FC",
        "description": (
            "地磁飞行晨间值班：Function Calling 调用 MAG MCP 只读工具"
            "（kpi/device/mission/alarm），禁止编造数字；下发仅引导人工确认。"
        ),
        "icon": "🛰️",
        "icon_background": "#E8F5E9",
        "mode": "advanced-chat",
        "use_icon_as_answer_icon": False,
    },
    "dependencies": [
        {
            "current_identifier": None,
            "type": "package",
            "value": {
                "plugin_unique_identifier": (
                    "langgenius/agent:0.0.51@"
                    "3c6c32e593b33476cb52f4e5aaf1bf23e1c71b3d07ba64d40690e0dbce3a7e34"
                )
            },
        }
    ],
    "kind": "app",
    "version": "0.7.0",
    "workflow": {
        "conversation_variables": [],
        "environment_variables": [],
        "features": features,
        "graph": graph,
    },
}
out = ROOT / "scripts" / "mag_duty_fc_mcp.yml"
try:
    import yaml

    out.write_text(yaml.safe_dump(dsl, allow_unicode=True, sort_keys=False), encoding="utf-8")
except Exception:
    out.write_text(json.dumps(dsl, ensure_ascii=False, indent=2), encoding="utf-8")
print(out)
