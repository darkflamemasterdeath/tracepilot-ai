from typing import Any

def build_feature_text(context: dict[str,Any]) -> str:

    parts = [f"{context['errorType']}: {context['message']}"]

    for frame in (context.get("resolvedFrames") or [])[:3]:
        name = str(frame["fileName"]).rsplit("/", 1)[-1]
        parts.append(f"at {name}:{frame['line']}")

    for crumb in (context.get("breadcrumbs") or [])[-3:]:
        kind = crumb.get("type")
        data = crumb.get("data") or {}
        if kind == "click":
            parts.append(f"click {data.get('text') or data.get('target')}")
        elif kind == "route":
            parts.append(f"route {data.get('to')}")
        elif kind == "http":
            url = str(data.get("url", ""))
            parts.append(f"http {data.get('method')} {url} {data.get('status')}")
    return "\n".join(parts)