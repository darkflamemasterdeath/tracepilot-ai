from datetime import datetime

from pgvector.sqlalchemy import Vector
from sqlalchemy import BigInteger, DateTime, String, Text, func, select, update
from sqlalchemy.dialects.postgresql import JSONB
from sqlalchemy.ext.asyncio import async_sessionmaker, create_async_engine
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column

from app.config import settings


class Base(DeclarativeBase):
    pass


class ObsIssue(Base):
    # obs_issue 的 ORM 映射。表由 Java 侧拥有，这里只读写，不负责建表。
    __tablename__ = "obs_issue"

    id: Mapped[int] = mapped_column(BigInteger, primary_key=True)
    project_id: Mapped[int] = mapped_column(BigInteger)
    fingerprint: Mapped[str] = mapped_column(String(64))
    error_type: Mapped[str] = mapped_column(String(64))
    error_message: Mapped[str] = mapped_column(Text)
    culprit: Mapped[str | None] = mapped_column(String(255))
    occurrence_count: Mapped[int] = mapped_column(BigInteger)
    affected_users: Mapped[int] = mapped_column(BigInteger)
    status: Mapped[str] = mapped_column(String(16))
    resolution_note: Mapped[str | None] = mapped_column(Text)
    first_seen_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    last_seen_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    embedding: Mapped[list | None] = mapped_column(Vector(1024))


class AiDiagnosis(Base):
    # obs_ai_diagnosis：AI 诊断结果存档（save_result 节点写入，建表见 db/004_ai_diagnosis.sql）
    __tablename__ = "obs_ai_diagnosis"

    id: Mapped[int] = mapped_column(BigInteger, primary_key=True)
    issue_id: Mapped[int] = mapped_column(BigInteger)
    event_id: Mapped[int] = mapped_column(BigInteger)
    status: Mapped[str] = mapped_column(String(16))
    root_cause: Mapped[str | None] = mapped_column(Text)
    suggestion: Mapped[str | None] = mapped_column(Text)
    confidence: Mapped[str | None] = mapped_column(String(8))
    suggested_patch: Mapped[str | None] = mapped_column(Text)
    similar_issue_ids: Mapped[list | None] = mapped_column(JSONB)
    latency_ms: Mapped[int | None] = mapped_column(BigInteger)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), server_default=func.now())


# SQLAlchemy 异步必须在 URL 里写明驱动：postgresql:// 要换成 postgresql+asyncpg://
_engine = create_async_engine(
    settings.database_url.replace("postgresql://", "postgresql+asyncpg://", 1)
)
# create_async_engine 不会真的连库，第一次 execute 才建连接。
# expire_on_commit=False：提交后对象字段不失效，方便提交后继续读。
session_factory = async_sessionmaker(_engine, expire_on_commit=False)


async def save_embedding(issue_id: int, vector: list[float]) -> None:
    # update 语句只改一列，不用先 SELECT 整行再赋值。
    async with session_factory() as session:
        await session.execute(
            update(ObsIssue).where(ObsIssue.id == issue_id).values(embedding=vector)
        )
        await session.commit()


async def find_similar(
    project_id: int, vector: list[float], top_k: int = 3
) -> list[dict]:
    # Vector 列自带 cosine_distance（就是 pgvector 的 <=>），SQL 里不用手写操作符。
    distance = ObsIssue.embedding.cosine_distance(vector)
    stmt = (
        select(
            ObsIssue.id,
            ObsIssue.error_type,
            ObsIssue.error_message,
            ObsIssue.resolution_note,
            ObsIssue.status,
            (1 - distance).label("score"),
        )
        .where(
            ObsIssue.project_id == project_id,
            ObsIssue.status == "RESOLVED",
            ObsIssue.embedding.is_not(None),
        )
        .order_by(distance)
        .limit(top_k)
    )
    async with session_factory() as session:
        rows = (await session.execute(stmt)).mappings().all()
    return [dict(row) for row in rows]


async def save_diagnosis(
    issue_id: int,
    event_id: int,
    root_cause: str,
    suggestion: str,
    confidence: str,
    suggested_patch: str,
    similar_issue_ids: list[int],
    latency_ms: int,
) -> None:
    async with session_factory() as session:
        session.add(
            AiDiagnosis(
                issue_id=issue_id,
                event_id=event_id,
                status="COMPLETED",
                root_cause=root_cause,
                suggestion=suggestion,
                confidence=confidence,
                suggested_patch=suggested_patch,
                similar_issue_ids=similar_issue_ids,
                latency_ms=latency_ms,
            )
        )
        await session.commit()


async def list_diagnoses(issue_id: int) -> list[dict]:
    # 按时间倒序：最新在前，供前端「诊断历史」回看
    async with session_factory() as session:
        rows = (
            await session.execute(
                select(AiDiagnosis)
                .where(AiDiagnosis.issue_id == issue_id)
                .order_by(AiDiagnosis.created_at.desc())
            )
        ).scalars().all()
    return [
        {
            "id": row.id,
            "status": row.status,
            "root_cause": row.root_cause,
            "suggestion": row.suggestion,
            "confidence": row.confidence,
            "suggested_patch": row.suggested_patch,
            "similar_issue_ids": row.similar_issue_ids or [],
            "latency_ms": row.latency_ms,
            "created_at": row.created_at.isoformat() if row.created_at else None,
        }
        for row in rows
    ]
