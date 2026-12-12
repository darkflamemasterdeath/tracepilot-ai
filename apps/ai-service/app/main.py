from typing import Any
from fastapi import FastAPI, HTTPException
from app.clients.llm_client import chat
from app.clients.embedding_client import embed_texts
from app.clients.java_client import fetch_event_context
from app.db import issue_repo
from app.feature_text import build_feature_text
from app.graph import diagnosis_graph
import json
from typing import Any, AsyncIterator
from fastapi import FastAPI, HTTPException
from fastapi.responses import StreamingResponse

app  = FastAPI(title="TracePilot AI Service")


@app.get("/health")
async def health() -> dict[str,str]:
    return {"status":"ok"}

@app.get("/internal/v1/debug/events/{event_id}/context")
async def debug_event_context(event_id:int) -> dict[str,Any]:
    try:
        return await fetch_event_context(event_id)
    except LookupError:
        raise HTTPException(status_code=404, detail="Event not found")

@app.get("/internal/v1/debug/embedding")
async def debug_embedding(text: str) -> dict[str, Any]:
    vectors = await embed_texts([text])
    vec = vectors[0]
    return {"dim": len(vec), "head": vec[:8]}

@app.get("/internal/v1/debug/events/{event_id}/feature-text")
async def debug_feature_text(event_id: int) -> dict[str, str]:
    try:
        context = await fetch_event_context(event_id)
    except LookupError:
        raise HTTPException(status_code=404, detail="Event not found")
    return {"text": build_feature_text(context)}



@app.post("/internal/v1/events/{event_id}/embed")

async def debug_save_embedding(event_id: int) -> dict[str, Any]:
    # 全链路：取上下文 → 拼特征文本 → 向量化 → 写进该事件所属的 Issue
    try:
        context = await fetch_event_context(event_id)
    except LookupError:
        raise HTTPException(status_code=404, detail="Event not found")
    vectors = await embed_texts([build_feature_text(context)])
    await issue_repo.save_embedding(context["issueId"], vectors[0])
    return {"issueId": context["issueId"], "dim": len(vectors[0])}

@app.get("/internal/v1/debug/events/{event_id}/similar")
async def debug_similar(event_id: int) -> dict[str, Any]:
    # 用同一段特征文本检索相似的已解决 Issue
    try:
        context = await fetch_event_context(event_id)
    except LookupError:
        raise HTTPException(status_code=404, detail="Event not found")
    vectors = await embed_texts([build_feature_text(context)])
    items = await issue_repo.find_similar(context["projectId"], vectors[0])
    return {"items": items}

@app.post("/internal/v1/debug/events/{event_id}/diagnose")
async def debug_diagnose(event_id: int) -> dict[str, Any]:
    try:
        result = await diagnosis_graph.ainvoke({"event_id": event_id})
    except LookupError:
        raise HTTPException(status_code=404, detail="Event not found")
    return result



@app.get("/internal/v1/debug/chat")
async def debug_chat(text: str) -> dict[str, str]:
    reply = await chat([{"role": "user", "content": text}])
    return {"reply": reply}


def _sse(event:str,data:dict[str,Any]) -> str:
    return f"event: {event}\ndata: {json.dumps(data,ensure_ascii=False)}\n\n"


@app.get("/internal/v1/issues/{issue_id}/diagnoses")
async def list_diagnoses(issue_id: int) -> list[dict[str, Any]]:
    return await issue_repo.list_diagnoses(issue_id)


@app.post("/internal/v1/events/{event_id}/diagnose/stream")
async def debug_diagnose_stream(event_id:int) -> StreamingResponse:
    async def gen() -> AsyncIterator[str]:
        try:
            async for kind, payload in diagnosis_graph.astream(
                    {"event_id": event_id}, stream_mode=["updates", "custom"]
            ):
                if kind == "custom":
                    yield _sse("chunk", payload)  # {"text": "碎片"}
                    continue
                for node_name, delta in payload.items():
                    yield _sse("step", {"node": node_name})
                    if node_name == "retrieve_similar":
                        yield _sse("similar_issues", {"items": delta.get("similar_issues", [])})
                    elif node_name == "analyze_and_patch":
                        yield _sse("patch", {"patch": delta.get("patch", "")})
                        yield _sse("result", {"analysis": delta.get("analysis", ""), "suggestion": delta.get("suggestion", ""), "confidence": delta.get("confidence", "")})
            yield _sse("done", {})
        except LookupError:
            yield _sse("error", {"message": "Event not found"})
    return StreamingResponse(
            gen(),
            media_type="text/event-stream",
            headers={"Cache-Control": "no-cache", "X-Accel-Buffering": "no"},
        )

