from collections.abc import Callable
from typing import Literal

from pydantic import BaseModel, Field

from app.clients.llm_client import chat_structured


class DiagnosisResult(BaseModel):
    root_cause: str = Field(
        description="根因解释：有还原源码片段时必须引用具体 文件:行号；无片段时开头明确声明「未提供还原堆栈与源码片段」，推断须标注为「未验证推测」"
    )
    suggestion: str = Field(description="给开发者的排查与修复建议，可执行的步骤")
    patch_diff: str = Field(
        description="最小修复补丁，unified diff 格式（---/+++ 与 @@ 完整），只改必要的行；没有把握时置为空字符串"
    )
    confidence: Literal["high", "medium", "low"] = Field(
        description="置信度：有还原帧且定位清晰为 high，仅凭错误消息推断为 low"
    )


_SYSTEM = (
    "你是资深前端故障排查专家。根据报错上下文、还原后的源码片段和历史相似故障的"
    "修复经验，输出根因诊断与修复补丁。\n"
    "要求：\n"
    "1. 有还原源码片段时：root_cause 必须引用具体 文件:行号，解释代码为什么出错；\n"
    "2. 没有还原堆栈/源码片段时：必须在 root_cause 开头明确说明「未提供还原堆栈与源码片段」，"
    "基于错误形态给出的推断一律标注为「未验证推测」，严禁虚构具体的文件名与行号；\n"
    "3. suggestion 面向开发者，给出可执行的排查/修复步骤；\n"
    "4. patch_diff 必须是可直接应用的 unified diff（---/+++ 与 @@ 齐全），只改必要的行；"
    "严禁 <TBD>、占位文件名、省略号等任何形式的占位内容；"
    "若对补丁没有把握，patch_diff 置为空字符串，并在 suggestion 里说明人工修复方向；\n"
    "5. confidence 按证据充分度评定：有还原帧且定位清晰为 high；"
    "仅凭错误消息推断、或证据矛盾为 low；介于两者之间为 medium。"
)


def build_messages(context: dict, similar_issues: list[dict]) -> list[dict[str, str]]:
    parts = [f"报错类型: {context['errorType']}", f"报错消息: {context['message']}"]

    frames = context.get("resolvedFrames") or []
    if not frames:
        # 明示缺上下文，配合系统规则 2：模型就不该编造文件行号
        parts.append("\n注意：本次输入未附带还原堆栈与源码片段，只有错误消息。")

    for i, frame in enumerate(frames[:5]):
        parts.append(f"\n出错位置 {i + 1}: {frame['fileName']}:{frame['line']}")
        parts.append(f"```\n{frame.get('snippet', '')}\n```")

    if similar_issues:
        parts.append("\n历史相似故障（已解决，参考其修复经验）:")
        for item in similar_issues:
            parts.append(
                f"- #{item['id']} {item['error_type']}: {item['error_message']}\n"
                f"  修复记录: {item.get('resolution_note') or '无'}"
            )

    return [
        {"role": "system", "content": _SYSTEM},
        {"role": "user", "content": "\n".join(parts)},
    ]


async def analyze(
    context: dict,
    similar_issues: list[dict],
    on_text: Callable[[str], None] | None = None,
) -> DiagnosisResult:
    return await chat_structured(
        build_messages(context, similar_issues), DiagnosisResult, on_text=on_text
    )
