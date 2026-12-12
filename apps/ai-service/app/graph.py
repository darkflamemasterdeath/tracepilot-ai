import time
from typing import Any,TypedDict
from langgraph.graph import END, START, StateGraph
from app.clients.embedding_client import embed_texts
from app.clients.java_client import fetch_event_context
from app.db import issue_repo
from langgraph.config import get_stream_writer
from langgraph.graph.state import CompiledStateGraph
from app.feature_text import build_feature_text
from app.diagnosis import analyze

class DiagnosisState(TypedDict, total =False):
    event_id: int
    context: dict[str, Any]
    feature_text: str
    similar_issues: list[dict[str, Any]]
    analysis: str
    suggestion: str
    patch: str
    confidence: str
    latency_ms: int

async def node_fetch_context(state: DiagnosisState)  -> dict[str,Any]:
    return {"context": await fetch_event_context(state["event_id"])}

async def node_retrieve_similar(state:DiagnosisState) -> dict[str,Any]:
    context = state["context"]
    feature_text = build_feature_text(context)
    vectors = await embed_texts([feature_text])
    items = await  issue_repo.find_similar(context["projectId"], vectors[0])
    return {"feature_text": feature_text, "similar_issues": items}

async def node_analyze_and_patch(state: DiagnosisState) -> dict[str, Any]:
    writer = get_stream_writer()
    started = time.perf_counter()
    result = await analyze(state["context"], state.get("similar_issues") or [],
                           on_text=lambda text: writer({"text": text}),
                           )
    return {
        "analysis": result.root_cause,
        "suggestion": result.suggestion,
        "patch": result.patch_diff,
        "confidence": result.confidence,
        "latency_ms": int((time.perf_counter() - started) * 1000),
    }
async def node_save_result(state: DiagnosisState) -> dict[str, Any]:
    # 诊断结果落库：不再只活在 SSE 流和浏览器内存里，可回看、可对比调优前后效果
    await issue_repo.save_diagnosis(
        issue_id=state["context"]["issueId"],
        event_id=state["event_id"],
        root_cause=state.get("analysis", ""),
        suggestion=state.get("suggestion", ""),
        confidence=state.get("confidence", ""),
        suggested_patch=state.get("patch", ""),
        similar_issue_ids=[item["id"] for item in state.get("similar_issues") or []],
        latency_ms=state.get("latency_ms", 0),
    )
    return {}




def build_diagnosis_graph()->CompiledStateGraph:
    graph = StateGraph(DiagnosisState)
    graph.add_node("fetch_context", node_fetch_context)
    graph.add_node("retrieve_similar", node_retrieve_similar)
    graph.add_node("analyze_and_patch", node_analyze_and_patch)
    graph.add_node("save_result", node_save_result)

    graph.add_edge(START, "fetch_context")
    graph.add_edge("fetch_context", "retrieve_similar")
    graph.add_edge("retrieve_similar", "analyze_and_patch")
    graph.add_edge("analyze_and_patch", "save_result")
    graph.add_edge("save_result", END)
    return graph.compile()


diagnosis_graph = build_diagnosis_graph()