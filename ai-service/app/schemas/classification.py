from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, Field, StringConstraints

from app.core.config import MAX_CONTENT_LENGTH

RequestId = Annotated[
    str,
    StringConstraints(strip_whitespace=True, min_length=1, max_length=128),
]
TicketContent = Annotated[
    str,
    StringConstraints(
        strip_whitespace=True,
        min_length=1,
        max_length=MAX_CONTENT_LENGTH,
    ),
]


class ClassificationRequest(BaseModel):
    model_config = ConfigDict(extra="forbid", populate_by_name=True)

    request_id: RequestId = Field(alias="requestId")
    content: TicketContent


class GeminiClassificationResult(BaseModel):
    """Validated structured output returned by Gemini."""

    model_config = ConfigDict(extra="forbid", populate_by_name=True)

    category: Literal["PAYMENT", "TECHNICAL", "ACCOUNT", "UNCATEGORIZED"]
    confidence_score: float = Field(alias="confidenceScore", ge=0, le=1)
    reason: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=240)]


class ClassificationResponse(BaseModel):
    """Public response; confidenceScore is an uncalibrated model self-assessment."""

    model_config = ConfigDict(extra="forbid", populate_by_name=True)

    request_id: str = Field(alias="requestId", min_length=1)
    category: Literal["PAYMENT", "TECHNICAL", "ACCOUNT", "UNCATEGORIZED"]
    confidence_score: float = Field(alias="confidenceScore", ge=0, le=1)
    model_version: str = Field(alias="modelVersion", min_length=1)
    abstained: bool
    reason: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=240)]
