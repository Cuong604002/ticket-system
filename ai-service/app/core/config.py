import os
from pathlib import Path

from dotenv import load_dotenv

AI_SERVICE_ROOT = Path(__file__).resolve().parents[2]
load_dotenv(AI_SERVICE_ROOT / ".env", override=False)

SERVICE_NAME = os.getenv("SERVICE_NAME", "ticket-ai-service")
MAX_CONTENT_LENGTH = int(os.getenv("MAX_CONTENT_LENGTH", "10000"))
DEFAULT_GEMINI_TIMEOUT_MS = 30000

if MAX_CONTENT_LENGTH < 1:
    raise ValueError("MAX_CONTENT_LENGTH must be a positive integer")


def get_gemini_settings() -> tuple[str | None, str | None, int]:
    """Read credentials and model configuration without exposing the key."""
    timeout_value = os.getenv("GEMINI_TIMEOUT_MS", str(DEFAULT_GEMINI_TIMEOUT_MS))
    try:
        timeout_ms = int(timeout_value)
    except ValueError as error:
        raise ValueError("GEMINI_TIMEOUT_MS must be a positive integer") from error
    if timeout_ms < 1:
        raise ValueError("GEMINI_TIMEOUT_MS must be a positive integer")

    return (
        os.getenv("GEMINI_API_KEY"),
        os.getenv("GEMINI_MODEL"),
        timeout_ms,
    )
