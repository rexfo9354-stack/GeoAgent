# mag-algo-ppigrf

IGRF 参考场微服务（[ppigrf](https://github.com/IAGA-VMOD/ppigrf)）。  
契约：`marketplace/tools/ppigrf-reference/contract.md`

## 本地运行

```bash
cd algo/ppigrf
python -m venv .venv
# Windows: .venv\Scripts\activate
pip install -r requirements.txt
uvicorn app:app --host 127.0.0.1 --port 8095
```

```bash
curl -s http://127.0.0.1:8095/health
curl -s -X POST http://127.0.0.1:8095/v1/igrf/point -H "Content-Type: application/json" \
  -d "{\"lon\":121.47,\"lat\":31.23,\"altM\":80}"
```

## Docker

```bash
docker build -t mag-stack/algo-ppigrf:local .
docker run --rm -p 8095:8095 mag-stack/algo-ppigrf:local
```

Compose 服务名：`mag-algo-ppigrf`（见 `script/docker/docker-compose.mag-stack.yml`）。
