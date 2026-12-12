FROM python:3.11-slim
WORKDIR /app

RUN pip install --no-cache-dir uv

# 先拷依赖清单装依赖（缓存层），再拷源码
# README.md 必须带上：pyproject 的 readme 字段在构建时要读取它
COPY pyproject.toml uv.lock README.md ./
COPY app app
RUN uv sync --frozen --no-dev

EXPOSE 8000
CMD ["uv", "run", "--no-sync", "uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
