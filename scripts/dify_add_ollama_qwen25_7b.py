# -*- coding: utf-8 -*-
"""Register Ollama qwen2.5:7b (LLM + Function Calling) in local Dify."""
from __future__ import annotations

import json
import sys

TENANT_ID = "74c75dba-73bf-486f-8b99-533c5af148d1"
PROVIDER = "langgenius/ollama/ollama"
SRC_MODEL = "qwen3.5:9b"
NEW_MODEL = "qwen2.5:7b"
SRC_CREDENTIAL_ID = "01a1734c-2df9-75e6-a081-0b4fc49835e5"


def main() -> int:
    from app_factory import create_app

    _, app = create_app()
    with app.app_context():
        from services.model_provider.service import ModelProviderService

        svc = ModelProviderService()
        wrapped = svc.get_model_credential(
            TENANT_ID, PROVIDER, "llm", SRC_MODEL, SRC_CREDENTIAL_ID
        )
        if not wrapped or not isinstance(wrapped.get("credentials"), dict):
            print("source credential missing", file=sys.stderr)
            return 1

        cred = dict(wrapped["credentials"])
        # Force chat + FC for Agent Function Calling
        cred["mode"] = cred.get("mode") or "chat"
        cred["vision_support"] = "false"
        cred["function_call_support"] = "true"
        if not cred.get("base_url"):
            cred["base_url"] = "http://host.docker.internal:11434"
        if not cred.get("context_size"):
            cred["context_size"] = "32768"
        if not cred.get("max_tokens"):
            cred["max_tokens"] = "4096"

        # Skip if already present
        existing = svc.get_models_by_provider(TENANT_ID, PROVIDER)
        already = False
        for block in existing or []:
            for m in getattr(block, "models", None) or []:
                name = getattr(m, "model", None) or getattr(m, "model_name", None)
                if name == NEW_MODEL:
                    already = True
        if already:
            print(json.dumps({"status": "exists", "model": NEW_MODEL}, ensure_ascii=False))
            return 0

        svc.validate_model_credentials(TENANT_ID, PROVIDER, "llm", NEW_MODEL, cred)
        cred_id = svc.create_model_credential(
            TENANT_ID,
            PROVIDER,
            "llm",
            NEW_MODEL,
            cred,
            credential_name="ollama-qwen2.5-7b-fc",
        )
        svc.add_model_credential_to_model_list(
            TENANT_ID, PROVIDER, "llm", NEW_MODEL, cred_id
        )
        try:
            svc.enable_model(TENANT_ID, PROVIDER, NEW_MODEL, "llm")
        except Exception as e:
            print(f"enable warn: {e}", file=sys.stderr)

        names = []
        for block in svc.get_models_by_provider(TENANT_ID, PROVIDER) or []:
            for m in getattr(block, "models", None) or []:
                names.append(getattr(m, "model", None) or getattr(m, "model_name", None))
        print(json.dumps({
            "status": "ok",
            "model": NEW_MODEL,
            "credential_id": cred_id,
            "function_call_support": cred.get("function_call_support"),
            "provider_llm_models": [n for n in names if n],
        }, ensure_ascii=False))
        return 0


if __name__ == "__main__":
    raise SystemExit(main())
