from app.config import settings,_llm_client
from typing import TypeVar
from collections.abc import Callable
from pydantic import BaseModel
T = TypeVar("T", bound=BaseModel)
async def chat(messages: list[dict[str, str]]) -> str:
    resp = await _llm_client.chat.completions.create(
        model=settings.llm_model,
        messages=messages,
    )
    return resp.choices[0].message.content or ""


async def chat_structured(messages: list[dict[str, str]], schema: type[T],on_text: Callable[[str], None] | None = None,) -> T:
    stream = await _llm_client.chat.completions.create(
        model=settings.llm_model,
        messages=messages,
        response_format={
            "type": "json_schema",
            "json_schema": {
                "name": schema.__name__,
                "schema": schema.model_json_schema(),
                "strict": True,
            },
        },
        stream=True,
    )
    parts: list[str] = []
    async for event in stream:
        if event.choices and event.choices[0].delta.content:
            delta = event.choices[0].delta.content
            parts.append(delta)
            if on_text is not None:
                on_text(delta)
    return schema.model_validate_json("".join(parts))