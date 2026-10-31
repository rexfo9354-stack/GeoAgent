# -*- coding: utf-8 -*-
"""Inject MAG_AGENT_TOOL_KEY into MAG duty Chatflow draft env (secret)."""
from __future__ import annotations

import json
import sys
from pathlib import Path
from uuid import uuid4

APP_ID = "79782d70-6f8d-4019-a6e5-caaf79cc7dba"
ENV_NAME = "MAG_AGENT_TOOL_KEY"


def main() -> int:
    key_path = Path(sys.argv[1] if len(sys.argv) > 1 else "/tmp/mag_agent_tool_key")
    key = key_path.read_text(encoding="utf-8").strip()
    if not key:
        print("empty key", file=sys.stderr)
        return 1

    from app_factory import create_app

    _, app = create_app()
    with app.app_context():
        from sqlalchemy import select

        from extensions.ext_database import db
        from graphon.variables.variables import SecretVariable
        from models import Account, App
        from models.account import TenantAccountJoin
        from models.workflow import Workflow
        from services.workflow.graph_diff import draft_token  # noqa: F401
        from services.workflow_service import WorkflowService

        account = db.session.scalar(select(Account).limit(1))
        join = db.session.scalar(
            select(TenantAccountJoin).where(TenantAccountJoin.account_id == account.id).limit(1)
        )
        account.set_tenant_id_with_session(str(join.tenant_id), session=db.session)
        app_model = db.session.get(App, APP_ID)
        draft = db.session.scalar(
            select(Workflow).where(Workflow.app_id == APP_ID, Workflow.version == "draft").limit(1)
        )
        if not app_model or not draft:
            print("app/draft missing", file=sys.stderr)
            return 1

        secret = SecretVariable(
            id=str(uuid4()),
            name=ENV_NAME,
            value=key,
            description="MAG Agent tool key for X-Mag-Agent-Key",
        )

        svc = WorkflowService()
        # Prefer patch upsert API
        try:
            svc.sync_draft_workflow(
                app_model=app_model,
                graph=draft.graph,
                features=draft.features,
                unique_hash=draft.unique_hash,
                account=account,
                environment_variables=[],
                conversation_variables=[],
                session=db.session,
                environment_variable_upserts=[secret],
                deleted_environment_variable_ids=[],
                preserve_environment_variables=True,
                commit=True,
            )
            print(json.dumps({"status": "upserted", "app_id": APP_ID, "name": ENV_NAME, "key_len": len(key)}))
            return 0
        except Exception as e:
            print(f"upsert failed: {e}", file=sys.stderr)

        # Fallback: assign on workflow object
        existing = list(draft.environment_variables or [])
        existing = [v for v in existing if getattr(v, "name", None) != ENV_NAME]
        existing.append(secret)
        draft.environment_variables = existing
        db.session.add(draft)
        db.session.commit()
        print(json.dumps({"status": "assigned", "app_id": APP_ID, "key_len": len(key)}))
        return 0


if __name__ == "__main__":
    raise SystemExit(main())
