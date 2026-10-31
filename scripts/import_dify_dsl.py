"""Import MAG duty FC MCP DSL into local Dify via AppDslService (overwrite existing app)."""

from __future__ import annotations

import json
from pathlib import Path

from sqlalchemy import select

EMAIL = "413088646@qq.com"
TENANT_ID = "74c75dba-73bf-486f-8b99-533c5af148d1"
APP_ID = "866b090b-cdef-45ad-bbb4-c478711d0a00"
DSL_PATH = Path("/tmp/mag_duty_fc_mcp.yml")


def main() -> None:
    from app_factory import create_app
    from extensions.ext_database import db
    from models.account import Account, Tenant
    from services.app_dsl_service import AppDslService
    from services.entities.dsl_entities import ImportStatus

    yaml_content = DSL_PATH.read_text(encoding="utf-8")
    _, flask_app = create_app()
    with flask_app.app_context():
        session = db.session
        account = session.scalar(select(Account).where(Account.email == EMAIL))
        tenant = session.scalar(select(Tenant).where(Tenant.id == TENANT_ID))
        if account is None or tenant is None:
            raise SystemExit(f"missing account or tenant: account={account} tenant={tenant}")
        account.set_current_tenant_with_session(tenant, session=session)
        service = AppDslService(session)
        result = service.import_app(
            account=account,
            import_mode="yaml-content",
            yaml_content=yaml_content,
            app_id=APP_ID,
        )
        if result.status == ImportStatus.PENDING:
            result = service.confirm_import(import_id=result.id, account=account)
        session.commit()
        payload = result.model_dump(mode="json")
        print(json.dumps(payload, ensure_ascii=False, default=str))


if __name__ == "__main__":
    main()
