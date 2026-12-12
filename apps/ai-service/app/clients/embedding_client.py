
from app.config import settings,_embedding_client


async def embed_texts(texts: list[str]) -> list[list[float]]:
    resp = await _embedding_client.embeddings.create(model=settings.embedding_model, input=texts)
    data = sorted(resp.data, key=lambda item: item.index)  # 返回不保证顺序
    return [item.embedding for item in data]