FROM python:3.12-slim

WORKDIR /app
ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    MAG_PPIGRF_MODEL=IGRF-14 \
    MAG_PPIGRF_MAX_CELLS=20000

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY app.py .

EXPOSE 8095
USER nobody
CMD ["uvicorn", "app:app", "--host", "0.0.0.0", "--port", "8095"]
