# -*- coding: utf-8 -*-
"""Create + publish Chatflow: start → Agent(FunctionCalling + MAG tools) → answer."""
from __future__ import annotations

import json
import sys

import yaml

TENANT_ID = "74c75dba-73bf-486f-8b99-533c5af148d1"
PLUGIN_ID = "langgenius/agent:0.0.51@3c6c32e593b33476cb52f4e5aaf1bf23e1c71b3d07ba64d40690e0dbce3a7e34"
# tool_api_providers.id（运行时按 UUID 查，不能填显示名）
MAG_API_PROVIDER_ID = "dbc911b7-00b7-4989-ac29-aeed8a10cad4"
MAG_API_PROVIDER_NAME = "MAG值班工具"
APP_NAME = "MAG晨间值班问询-FC"

INSTRUCTION = """你是 MAG 地磁飞行运维值班助手。回答业务问题必须先调用工具，根据工具返回的 JSON 再总结，禁止编造设备或任务。

工具用法：
1) listDevices：用户问设备、终端、无人机、在线状态时调用。参数 limit 可选，默认 20。
2) listMissions：用户问飞行任务、任务列表、任务状态时调用。参数 limit 可选，默认 20。
3) getMission：用户给出具体任务 ID（如「任务 12」）时调用，参数 id 必填。

规则：
- 先调工具，再用人话简要回答；可点名 SN、状态、任务 ID。
- 工具失败时说明失败原因，并建议打开 /pp/devices 或 /pp/tasks。
- 用户要求「下发任务」时不要执行下发，只引导到 http://127.0.0.1:8092/pp/tasks 人工确认。
- 不要在回复里输出 <tool_call> 或 JSON 调用原文，使用系统提供的工具接口。
"""

MODEL = {
    "provider": "langgenius/ollama/ollama",
    "model": "qwen2.5:7b",
    "model_type": "llm",
    "mode": "chat",
    "completion_params": {"temperature": 0.2},
    "type": "model-selector",
}


def _api_tool(name: str, description: str, parameters: dict) -> dict:
    return {
        "provider_name": MAG_API_PROVIDER_ID,
        "provider_show_name": MAG_API_PROVIDER_NAME,
        "type": "api",
        "tool_name": name,
        "tool_label": name,
        "tool_description": description,
        "enabled": True,
        "schemas": [],
        "settings": {},
        "parameters": parameters,
        "extra": {"description": description},
    }


TOOLS = [
    _api_tool(
        "listDevices",
        "列出设备与终端状态；查询 MAG 平台当前设备/终端列表。",
        {"limit": None},
    ),
    _api_tool(
        "listMissions",
        "列出飞行任务；查询近期飞行任务及状态。",
        {"limit": None},
    ),
    _api_tool(
        "getMission",
        "按 ID 查询任务详情；根据任务 ID 获取单条飞行任务详情。",
        {"id": None},
    ),
]


def build_graph() -> dict:
    start = "start"
    agent = "agent_fc"
    answer = "answer"

    nodes = [
        {
            "id": start,
            "type": "custom",
            "data": {
                "type": "start",
                "title": "用户输入",
                "desc": "",
                "variables": [],
                "selected": False,
            },
            "position": {"x": 80, "y": 280},
            "targetPosition": "left",
            "sourcePosition": "right",
            "width": 244,
            "height": 90,
        },
        {
            "id": agent,
            "type": "custom",
            "data": {
                "type": "agent",
                "title": "MAG-DutyAgent-FC",
                "desc": "FunctionCalling + MAG值班工具",
                "selected": False,
                "agent_strategy_provider_name": "langgenius/agent/agent",
                "agent_strategy_name": "function_calling",
                "agent_strategy_label": "FunctionCalling",
                "plugin_unique_identifier": PLUGIN_ID,
                "tool_node_version": "2",
                "memory": {
                    "window": {"enabled": True, "size": 10},
                    "query_prompt_template": "{{#sys.query#}}",
                },
                "agent_parameters": {
                    "model": {"type": "constant", "value": MODEL},
                    "tools": {"type": "constant", "value": TOOLS},
                    "instruction": {"type": "constant", "value": INSTRUCTION},
                    "query": {"type": "mixed", "value": "{{#sys.query#}}"},
                    "maximum_iterations": {"type": "constant", "value": 5},
                },
            },
            "position": {"x": 420, "y": 240},
            "targetPosition": "left",
            "sourcePosition": "right",
            "width": 244,
            "height": 160,
        },
        {
            "id": answer,
            "type": "custom",
            "data": {
                "type": "answer",
                "title": "回复",
                "desc": "",
                "answer": "{{#agent_fc.text#}}",
                "variables": [],
                "selected": False,
            },
            "position": {"x": 760, "y": 280},
            "targetPosition": "left",
            "sourcePosition": "right",
            "width": 244,
            "height": 100,
        },
    ]

    edges = [
        {
            "id": f"{start}-source-{agent}",
            "type": "custom",
            "source": start,
            "sourceHandle": "source",
            "target": agent,
            "targetHandle": "target",
            "data": {"sourceType": "start", "targetType": "agent", "isInIteration": False},
        },
        {
            "id": f"{agent}-source-{answer}",
            "type": "custom",
            "source": agent,
            "sourceHandle": "source",
            "target": answer,
            "targetHandle": "target",
            "data": {"sourceType": "agent", "targetType": "answer", "isInIteration": False},
        },
    ]

    return {"nodes": nodes, "edges": edges, "viewport": {"x": 0, "y": 0, "zoom": 0.85}}


def build_dsl() -> dict:
    return {
        "app": {
            "name": APP_NAME,
            "description": (
                "晨间值班 Chatflow：Agent 节点 FunctionCalling，"
                "调用 MAG值班工具（listDevices / listMissions / getMission）。"
            ),
            "icon": "🛰️",
            "icon_background": "#E3F2FD",
            "mode": "advanced-chat",
            "use_icon_as_answer_icon": False,
        },
        "dependencies": [
            {
                "current_identifier": None,
                "type": "marketplace",
                "value": {"marketplace_plugin_unique_identifier": PLUGIN_ID},
            }
        ],
        "kind": "app",
        "version": "0.7.0",
        "workflow": {
            "conversation_variables": [],
            "environment_variables": [],
            "features": {
                "opening_statement": (
                    "你好，我是 MAG 晨间值班助手（Function Calling）。"
                    "可以问设备在线情况、最近飞行任务或某个任务详情。"
                ),
                "suggested_questions": [
                    "现在有哪些设备？",
                    "最近飞行任务什么状态？",
                    "任务 1 详情怎么样？",
                ],
                "suggested_questions_after_answer": {"enabled": False},
                "speech_to_text": {"enabled": False},
                "text_to_speech": {"enabled": False, "language": "", "voice": ""},
                "retriever_resource": {"enabled": False},
                "sensitive_word_avoidance": {"enabled": False},
                "file_upload": {},
            },
            "graph": build_graph(),
        },
    }


def import_and_publish(dsl: dict) -> dict:
    from sqlalchemy import select

    from extensions.ext_database import db
    from models import Account, App
    from models.account import TenantAccountJoin
    from models.workflow import Workflow
    from services.app_dsl_service import AppDslService, ImportMode, initialize_imported_app_creator_access
    from services.app_generate_service import AppGenerateService
    from services.workflow_service import WorkflowService

    account = db.session.scalar(select(Account).limit(1))
    if account is None:
        raise RuntimeError("no account")
    join = db.session.scalar(
        select(TenantAccountJoin).where(TenantAccountJoin.account_id == account.id).limit(1)
    )
    if join is None:
        raise RuntimeError("no tenant join")
    tenant_id = str(join.tenant_id)
    account.set_tenant_id_with_session(tenant_id, session=db.session)

    # Reuse if same name exists
    existing = db.session.scalar(
        select(App).where(App.name == APP_NAME, App.tenant_id == join.tenant_id).limit(1)
    )

    if existing is None:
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
            result, tenant_id=tenant_id, account_id=str(account.id)
        )
        db.session.commit()
        app_id = result.app_id
        import_status = str(result.status)
    else:
        app_id = str(existing.id)
        import_status = "reuse_existing"
        draft = db.session.scalar(
            select(Workflow).where(Workflow.app_id == existing.id, Workflow.version == "draft").limit(1)
        )
        if draft is None:
            raise RuntimeError("draft missing")
        WorkflowService().sync_draft_workflow(
            app_model=existing,
            graph=dsl["workflow"]["graph"],
            features=dsl["workflow"]["features"],
            unique_hash=draft.unique_hash,
            account=account,
            environment_variables=[],
            conversation_variables=[],
            session=db.session,
            preserve_environment_variables=True,
            commit=True,
        )

    app = db.session.get(App, app_id)
    if app is None:
        raise RuntimeError(f"app {app_id} not found after import")

    published = WorkflowService().publish_workflow(
        session=db.session,
        app_model=app,
        account=account,
        marked_name="",
        marked_comment="MAG Duty Agent FC chatflow",
    )
    db.session.commit()

    # Ensure site + API enabled
    app.enable_api = True
    app.enable_site = True
    db.session.add(app)
    db.session.commit()

    site_code = None
    try:
        from models.model import Site

        site = db.session.scalar(select(Site).where(Site.app_id == app.id).limit(1))
        if site is not None:
            site_code = site.code
    except Exception:
        pass

    return {
        "import_status": import_status,
        "app_id": str(app_id),
        "published_workflow_id": str(getattr(published, "id", published)),
        "site_code": site_code,
        "webapp": f"http://127.0.0.1:3080/chat/{site_code}" if site_code else None,
    }


def main() -> int:
    dsl = build_dsl()
    out = "/tmp/mag_duty_agent_fc_chatflow.yml"
    with open(out, "w", encoding="utf-8") as f:
        yaml.dump(dsl, f, allow_unicode=True, sort_keys=False)
    print(f"wrote {out}", file=sys.stderr)

    from app_factory import create_app

    created = create_app()
    app = created[1] if isinstance(created, tuple) else created
    with app.app_context():
        info = import_and_publish(dsl)
    print(json.dumps(info, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
