# -*- coding: utf-8 -*-
"""Build + import MAG morning-duty Chatflow into local Dify."""
from __future__ import annotations

import json
import sys
import uuid

import yaml

DATASET_ID = "54b4261d-0ee3-43a7-a707-0c72f543fec1"
MODEL = {
    "provider": "langgenius/ollama/ollama",
    "name": "qwen3.5:9b",
    "mode": "chat",
    "completion_params": {"temperature": 0.2},
}
# 分类器/参数提取必须关闭 think，否则 qwen3 思考链会导致 “could not find json block”
MODEL_STRUCT = {
    "provider": "langgenius/ollama/ollama",
    "name": "qwen3.5:9b",
    "mode": "chat",
    "completion_params": {"temperature": 0.0, "think": False},
}
START = "start"
ROUTE = "route_code"
IFELSE = "route_if"
KR = "knowledge_retrieval"
HTTP_DEV = "http_devices"
HTTP_MIS = "http_missions"
HTTP_ONE = "http_mission_one"
LLM_K = "llm_knowledge"
LLM_D = "llm_devices"
LLM_M = "llm_missions"
LLM_O = "llm_mission_one"
LLM_OTHER = "llm_other"
ANS_K = "answer_knowledge"
ANS_D = "answer_devices"
ANS_M = "answer_missions"
ANS_O = "answer_mission_one"
ANS_OTHER = "answer_other"
ANS_DISPATCH = "answer_dispatch"

# if-else case_id (= sourceHandle); else = false
C_KNOWLEDGE = "knowledge"
C_DEVICE = "device"
C_MISSION = "mission"
C_MISSION_DETAIL = "mission_detail"
C_DISPATCH = "dispatch"
C_OTHER = "false"  # if-else else branch

ROUTE_CODE = r'''
import re

def main(query: str) -> dict:
    """与 MAG MagAgentIntent 对齐的关键词意图（Dify 侧兜底）。"""
    text = query or ""
    mid = 0
    m = re.search(r"(?:任务|mission|id)\s*[#编号:]?\s*(\d+)", text, re.I)
    if not m and ("任务" in text or "mission" in text.lower()):
        m = re.search(r"\b(\d{1,8})\b", text)
    if m:
        mid = int(m.group(1))
    # 优先级对齐 MAG：dispatch > mission.get > device+mission overview > device > mission > knowledge > other
    if any(k in text for k in ("下发", "派发", "执行任务", "dispatch")):
        route = "dispatch"
    elif mid and any(k in text for k in ("任务", "详情", "怎么样", "状态", "mission")):
        route = "mission_detail"
    elif any(k in text for k in ("概况", "总览", "值班")) or (
        any(k in text for k in ("设备", "终端", "无人机")) and any(k in text for k in ("任务", "飞行"))
    ):
        # overview：先查设备（Dify 分支简化为 device；完整 overview 在 MAG）
        route = "device"
    elif any(k in text for k in ("设备", "终端", "无人机", "在线", "device", "uav")):
        route = "device"
    elif any(k in text for k in ("任务列表", "最近任务", "飞行任务", "有哪些任务")) or (
        "任务" in text and not mid
    ):
        route = "mission"
    elif any(k in text for k in ("磁扰", "重构", "深度学习", "论文", "知识", "方法", "地磁", "规范")):
        route = "knowledge"
    elif "任务" in text and mid:
        route = "mission_detail"
    else:
        route = "other"
    # 输出键必须与节点 outputs 声明完全一致，否则 Dify 报
    # "Not all output parameters are validated."
    return {"route": route, "mission_id": mid}
'''.strip()


def _eq_case(case_id: str, value: str) -> dict:
    return {
        "case_id": case_id,
        "id": case_id,
        "logical_operator": "and",
        "conditions": [
            {
                "id": str(uuid.uuid4()),
                "varType": "string",
                "variable_selector": [ROUTE, "route"],
                "comparison_operator": "is",
                "value": value,
            }
        ],
    }

ENV_KEY_ID = "env_mag_agent_tool_key"


def nid() -> str:
    return str(uuid.uuid4().int)[:13]


def edge(src: str, tgt: str, src_type: str, tgt_type: str, handle: str = "source") -> dict:
    return {
        "id": f"{src}-{handle}-{tgt}",
        "type": "custom",
        "source": src,
        "sourceHandle": handle,
        "target": tgt,
        "targetHandle": "target",
        "data": {
            "sourceType": src_type,
            "targetType": tgt_type,
            "isInIteration": False,
            "isInLoop": False,
        },
        "zIndex": 0,
    }


def node(node_id: str, data: dict, x: float, y: float, width: int = 244, height: int = 90) -> dict:
    return {
        "id": node_id,
        "type": "custom",
        "data": data,
        "position": {"x": x, "y": y},
        "positionAbsolute": {"x": x, "y": y},
        "sourcePosition": "right",
        "targetPosition": "left",
        "width": width,
        "height": height,
        "selected": False,
        "zIndex": 0,
    }


def llm_node(
    node_id: str,
    title: str,
    system: str,
    *,
    context_selector: list[str] | None = None,
    x: float,
    y: float,
) -> dict:
    ctx_enabled = bool(context_selector)
    return node(
        node_id,
        {
            "type": "llm",
            "title": title,
            "desc": "",
            "variables": [],
            "model": MODEL,
            "prompt_template": [{"id": str(uuid.uuid4()), "role": "system", "text": system}],
            "context": {
                "enabled": ctx_enabled,
                "variable_selector": context_selector or [],
            },
            "memory": {
                "query_prompt_template": "{{#sys.query#}}\n\n{{#sys.files#}}",
                "window": {"enabled": True, "size": 8},
                "role_prefix": {"user": "", "assistant": ""},
            },
            "vision": {"enabled": False},
            "selected": False,
        },
        x,
        y,
        height=108,
    )


def http_get(node_id: str, title: str, url: str, x: float, y: float) -> dict:
    return node(
        node_id,
        {
            "type": "http-request",
            "title": title,
            "desc": "MAG Agent 只读工具",
            "method": "get",
            "url": url,
            "authorization": {"type": "no-auth"},
            "headers": "X-Mag-Agent-Key:{{#env.MAG_AGENT_TOOL_KEY#}}",
            "params": "",
            "body": {"type": "none", "data": []},
            "timeout": {"max_connect_timeout": 10, "max_read_timeout": 30, "max_write_timeout": 30},
            "retry_config": {
                "retry_enabled": True,
                "max_retries": 2,
                "retry_interval": 1000,
            },
            "selected": False,
        },
        x,
        y,
    )


def build_graph() -> dict:
    nodes = [
        node(
            START,
            {
                "type": "start",
                "title": "用户输入",
                "desc": "晨间磁测值班问询入口",
                "variables": [],
                "selected": False,
            },
            40,
            320,
            width=182,
            height=97,
        ),
        node(
            ROUTE,
            {
                "type": "code",
                "title": "意图分流(代码)",
                "desc": "关键词路由，避免 qwen3 分类 JSON 解析失败",
                "variables": [
                    {"variable": "query", "value_selector": ["sys", "query"]},
                ],
                "code_language": "python3",
                "code": ROUTE_CODE,
                "outputs": {
                    "route": {"type": "string", "children": None},
                    "mission_id": {"type": "number", "children": None},
                },
                "selected": False,
            },
            280,
            300,
            height=120,
        ),
        node(
            IFELSE,
            {
                "type": "if-else",
                "title": "按意图分支",
                "desc": "",
                "logical_operator": "and",
                "conditions": [],
                "cases": [
                    _eq_case(C_DEVICE, "device"),
                    _eq_case(C_MISSION, "mission"),
                    _eq_case(C_MISSION_DETAIL, "mission_detail"),
                    _eq_case(C_KNOWLEDGE, "knowledge"),
                    _eq_case(C_DISPATCH, "dispatch"),
                    # else -> other (sourceHandle false)，当 route==other 或未匹配
                    _eq_case("other", "other"),
                ],
                "selected": False,
            },
            520,
            280,
            height=200,
        ),
        node(
            KR,
            {
                "type": "knowledge-retrieval",
                "title": "知识检索",
                "desc": "",
                "query_variable_selector": ["sys", "query"],
                "query_attachment_selector": [],
                "dataset_ids": [DATASET_ID],
                "retrieval_mode": "multiple",
                "multiple_retrieval_config": {
                    "top_k": 4,
                    "reranking_enable": False,
                    "reranking_mode": "weighted_score",
                    "weights": {
                        "weight_type": "customized",
                        "vector_setting": {
                            "vector_weight": 0.7,
                            "embedding_provider_name": "langgenius/ollama/ollama",
                            "embedding_model_name": "nomic-embed-text",
                        },
                        "keyword_setting": {"keyword_weight": 0.3},
                    },
                },
                "selected": False,
            },
            620,
            40,
            height=69,
        ),
        http_get(
            HTTP_DEV,
            "查设备",
            "http://host.docker.internal:8083/mag/agent/tools/devices?limit=20",
            620,
            200,
        ),
        http_get(
            HTTP_MIS,
            "查任务列表",
            "http://host.docker.internal:8083/mag/agent/tools/missions?limit=20",
            620,
            360,
        ),
        http_get(
            HTTP_ONE,
            "查任务详情",
            "http://host.docker.internal:8083/mag/agent/tools/missions/{{#route_code.mission_id#}}",
            900,
            520,
        ),
        llm_node(
            LLM_K,
            "知识回答",
            (
                "你是地磁业务知识助手。仅依据下列检索资料回答用户关于方法/论文/磁扰重构等问题。"
                "资料不足时明确说明无法从知识库确定，不要编造。\n"
                "检索资料：\n{{#context#}}"
            ),
            context_selector=[KR, "result"],
            x=900,
            y=40,
        ),
        llm_node(
            LLM_D,
            "设备摘要",
            (
                "你是 MAG 值班助手。根据工具返回的 JSON 用中文简洁汇报设备/终端情况"
                "（数量、关键字段如名称/状态/在线）。不要编造未出现的设备。"
                "若 HTTP 失败或 body 为空，说明查询失败并建议打开 /pp/devices。\n"
                "工具结果：\n{{#http_devices.body#}}"
            ),
            x=900,
            y=200,
        ),
        llm_node(
            LLM_M,
            "任务列表摘要",
            (
                "你是 MAG 值班助手。根据任务列表 JSON 汇总近期飞行任务状态，按状态归类。"
                "不要编造任务。失败时建议打开 /pp/tasks。\n"
                "工具结果：\n{{#http_missions.body#}}"
            ),
            x=900,
            y=360,
        ),
        llm_node(
            LLM_O,
            "任务详情摘要",
            (
                "根据单个任务 JSON 用中文说明该任务关键信息与状态。"
                "若缺少 mission_id 或请求失败，请提示用户补充任务编号。\n"
                "工具结果：\n{{#http_mission_one.body#}}"
            ),
            x=1180,
            y=520,
        ),
        llm_node(
            LLM_OTHER,
            "其他回复",
            (
                "你是 MAG 地磁飞行智能助手。可帮助：①查设备 ②查任务 ③回答地磁知识库问题。"
                "下发任务请到飞行任务页面人工确认。简洁友好地引导用户提问。"
            ),
            x=900,
            y=680,
        ),
        node(
            ANS_DISPATCH,
            {
                "type": "answer",
                "title": "下发引导",
                "desc": "",
                "answer": (
                    "出于安全考虑，对话侧**不直接下发任务**。\n\n"
                    "请到 MAG 门户 【飞行任务】页面确认后下发：http://127.0.0.1:8092/pp/tasks\n"
                    "或走系统两段确认（prepare → 人工确认 → execute）。\n\n"
                    "我可以帮你先查询任务状态，请告诉我任务编号。"
                ),
                "variables": [],
                "selected": False,
            },
            900,
            820,
            height=140,
        ),
        # 每条分支独立 Answer，避免发布时「跨跳过分支读变量」报错
        node(
            ANS_K,
            {
                "type": "answer",
                "title": "回复-知识",
                "desc": "",
                "answer": "{{#llm_knowledge.text#}}",
                "variables": [],
                "selected": False,
            },
            1180,
            40,
            height=100,
        ),
        node(
            ANS_D,
            {
                "type": "answer",
                "title": "回复-设备",
                "desc": "",
                "answer": "{{#llm_devices.text#}}",
                "variables": [],
                "selected": False,
            },
            1180,
            200,
            height=100,
        ),
        node(
            ANS_M,
            {
                "type": "answer",
                "title": "回复-任务列表",
                "desc": "",
                "answer": "{{#llm_missions.text#}}",
                "variables": [],
                "selected": False,
            },
            1180,
            360,
            height=100,
        ),
        node(
            ANS_O,
            {
                "type": "answer",
                "title": "回复-任务详情",
                "desc": "",
                "answer": "{{#llm_mission_one.text#}}",
                "variables": [],
                "selected": False,
            },
            1460,
            520,
            height=100,
        ),
        node(
            ANS_OTHER,
            {
                "type": "answer",
                "title": "回复-其他",
                "desc": "",
                "answer": "{{#llm_other.text#}}",
                "variables": [],
                "selected": False,
            },
            1180,
            680,
            height=100,
        ),
    ]

    edges = [
        edge(START, ROUTE, "start", "code"),
        edge(ROUTE, IFELSE, "code", "if-else"),
        edge(IFELSE, HTTP_DEV, "if-else", "http-request", C_DEVICE),
        edge(IFELSE, HTTP_MIS, "if-else", "http-request", C_MISSION),
        edge(IFELSE, HTTP_ONE, "if-else", "http-request", C_MISSION_DETAIL),
        edge(IFELSE, KR, "if-else", "knowledge-retrieval", C_KNOWLEDGE),
        edge(IFELSE, ANS_DISPATCH, "if-else", "answer", C_DISPATCH),
        edge(IFELSE, LLM_OTHER, "if-else", "llm", "other"),
        edge(IFELSE, LLM_OTHER, "if-else", "llm", "false"),  # 未匹配兜底
        edge(KR, LLM_K, "knowledge-retrieval", "llm"),
        edge(HTTP_DEV, LLM_D, "http-request", "llm"),
        edge(HTTP_MIS, LLM_M, "http-request", "llm"),
        edge(HTTP_ONE, LLM_O, "http-request", "llm"),
        edge(LLM_K, ANS_K, "llm", "answer"),
        edge(LLM_D, ANS_D, "llm", "answer"),
        edge(LLM_M, ANS_M, "llm", "answer"),
        edge(LLM_O, ANS_O, "llm", "answer"),
        edge(LLM_OTHER, ANS_OTHER, "llm", "answer"),
    ]

    return {
        "nodes": nodes,
        "edges": edges,
        "viewport": {"x": 0, "y": 0, "zoom": 0.7},
    }


def build_dsl() -> dict:
    return {
        "app": {
            "name": "MAG晨间值班问询",
            "description": (
                "地磁飞行晨间值班：意图分流后查询设备/任务（MAG Agent 工具）"
                "或检索地磁知识库；下发仅引导人工确认。"
            ),
            "icon": "🛰️",
            "icon_background": "#E8F5E9",
            "mode": "advanced-chat",
            "use_icon_as_answer_icon": False,
        },
        "dependencies": [],
        "kind": "app",
        "version": "0.7.0",
        "workflow": {
            "conversation_variables": [],
            "environment_variables": [
                {
                    "id": ENV_KEY_ID,
                    "name": "MAG_AGENT_TOOL_KEY",
                    "value": "",
                    "value_type": "secret",
                    "description": "与 mag-stack MAG_AGENT_TOOL_KEY 相同，用于 X-Mag-Agent-Key",
                }
            ],
            "features": {
                "opening_statement": (
                    "你好，我是 MAG 晨间值班助手。可以问：设备在线情况、最近飞行任务、"
                    "某个任务详情，或地磁知识库里的方法问题。下发任务请到飞行任务页确认。"
                ),
                "suggested_questions": [
                    "现在有哪些终端/设备？",
                    "最近飞行任务什么状态？",
                    "磁扰日地磁数据重构常用哪些方法？",
                ],
                "suggested_questions_after_answer": {"enabled": False},
                "speech_to_text": {"enabled": False},
                "text_to_speech": {"enabled": False, "language": "", "voice": ""},
                "retriever_resource": {"enabled": True},
                "sensitive_word_avoidance": {"enabled": False},
                "file_upload": {},
            },
            "graph": build_graph(),
        },
    }


APP_ID = "79782d70-6f8d-4019-a6e5-caaf79cc7dba"


def update_existing_draft(dsl: dict) -> None:
    """Replace draft graph of existing MAG duty chatflow (fix publish warning)."""
    from sqlalchemy import select

    from extensions.ext_database import db
    from models import Account, App
    from models.account import TenantAccountJoin
    from models.workflow import Workflow
    from services.workflow_service import WorkflowService

    account = db.session.scalar(select(Account).limit(1))
    if account is None:
        raise RuntimeError("no account")
    join = db.session.scalar(
        select(TenantAccountJoin).where(TenantAccountJoin.account_id == account.id).limit(1)
    )
    if join is None:
        raise RuntimeError("no tenant join")
    account.set_tenant_id_with_session(str(join.tenant_id), session=db.session)

    app = db.session.get(App, APP_ID)
    if app is None:
        raise RuntimeError(f"app {APP_ID} not found")

    draft = db.session.scalar(
        select(Workflow).where(Workflow.app_id == APP_ID, Workflow.version == "draft").limit(1)
    )
    if draft is None:
        raise RuntimeError("draft workflow not found")

    graph = dsl["workflow"]["graph"]
    features = dsl["workflow"]["features"]
    unique_hash = draft.unique_hash

    svc = WorkflowService()
    svc.sync_draft_workflow(
        app_model=app,
        graph=graph,
        features=features,
        unique_hash=unique_hash,
        account=account,
        environment_variables=[],
        conversation_variables=[],
        session=db.session,
        preserve_environment_variables=True,
        commit=True,
    )
    print(json.dumps({"status": "updated_via_sync_draft", "app_id": APP_ID}, ensure_ascii=False))


def import_into_dify(dsl: dict) -> None:
    from sqlalchemy import select
    from sqlalchemy.orm import Session

    from extensions.ext_database import db
    from models import Account
    from models.account import TenantAccountJoin
    from services.app_dsl_service import AppDslService, ImportMode, initialize_imported_app_creator_access

    account = db.session.scalar(select(Account).limit(1))
    if account is None:
        raise RuntimeError("no account")
    join = db.session.scalar(
        select(TenantAccountJoin).where(TenantAccountJoin.account_id == account.id).limit(1)
    )
    if join is None:
        raise RuntimeError("no tenant join")
    tenant_id = join.tenant_id
    account.set_tenant_id_with_session(str(tenant_id), session=db.session)

    svc = AppDslService(db.session)
    content = yaml.dump(dsl, allow_unicode=True, sort_keys=False)
    result = svc.import_app(
        account=account,
        import_mode=ImportMode.YAML_CONTENT.value,
        yaml_content=content,
        name=dsl["app"]["name"],
        description=dsl["app"]["description"],
    )
    db.session.commit()
    initialize_imported_app_creator_access(
        result, tenant_id=str(tenant_id), account_id=str(account.id)
    )
    db.session.commit()
    print(json.dumps({
        "status": str(result.status),
        "app_id": result.app_id,
        "app_mode": str(result.app_mode) if result.app_mode else None,
        "error": getattr(result, "error", None),
    }, ensure_ascii=False))


def main() -> int:
    dsl = build_dsl()
    out = "/tmp/mag_duty_chatflow.yml"
    with open(out, "w", encoding="utf-8") as f:
        yaml.dump(dsl, f, allow_unicode=True, sort_keys=False)
    print(f"wrote {out}", file=sys.stderr)

    # Flask app context for import
    from app_factory import create_app

    created = create_app()
    # create_app() -> (WSGIApp, DifyApp)
    app = created[1] if isinstance(created, tuple) else created
    mode = "update"
    if len(sys.argv) > 1:
        mode = sys.argv[1]
    with app.app_context():
        if mode == "import":
            import_into_dify(dsl)
        else:
            update_existing_draft(dsl)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
