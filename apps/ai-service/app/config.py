from pydantic_settings import BaseSettings,SettingsConfigDict
from pathlib import Path
import httpx
from openai import AsyncOpenAI
local_dev_path = ".local.env"
local_env = Path(local_dev_path)
class Settings(BaseSettings):
    java_base_url: str = "http://localhost:8080"
    internal_token: str = "dev-internal-toke"
    embedding_base_url: str = ""
    embedding_api_key: str = ""
    embedding_model: str = "BAAI/bge-m3"
    database_url: str = ""
    llm_base_url: str = ""
    llm_api_key: str = ""
    llm_model: str = ""



    model_config = SettingsConfigDict(
        env_file=local_dev_path if local_env.exists() else ".env" ,
        env_file_encoding="utf-8",
        extra="ignore",
    )

settings = Settings()

_embedding_client = AsyncOpenAI(
    base_url=settings.embedding_base_url,
    api_key=settings.embedding_api_key,
    timeout=30.0,
    http_client=httpx.AsyncClient(trust_env=False),
)

_llm_client = AsyncOpenAI(
    base_url=settings.llm_base_url,
    api_key=settings.llm_api_key,
    timeout=120.0,
    http_client=httpx.AsyncClient(trust_env=False),
)