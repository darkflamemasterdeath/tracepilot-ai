import json
from typing import Any
import httpx
from app.config import  settings

class EventNotFoundError(Exception):
    pass

def _parse_json_field(raw:Any,default:Any) -> Any:
    if raw is None or raw  == "":
        return  default
    if(isinstance(raw,str)):
        try:
            return json.loads(raw)
        except  json.JSONDecodeError:
            return default

    return raw


async def fetch_event_context(event_id:int) -> dict[str,Any]:
    url = f"{settings.java_base_url.rstrip('/')}/internal/v1/events/{event_id}/context"
    headers = {"X-Internal-Token": settings.internal_token}
    async  with httpx.AsyncClient(timeout=10.0,trust_env=False) as client:
        resp = await  client.get(url,headers = headers)

    if resp.status_code == 404:
        raise LookupError(f"event {event_id} not found")
    resp.raise_for_status()
    data = resp.json()

    return {
        "projectId": data["projectId"],
        "issueId": data["issueId"],
        "errorType": data["errorType"],
        "message": data["message"],
        "resolvedFrames": _parse_json_field(data.get("resolvedFrames"), []),
        "breadcrumbs": _parse_json_field(data.get("breadcrumbs"), []),
    }