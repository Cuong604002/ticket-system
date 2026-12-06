from fastapi import APIRouter

from app.core.config import SERVICE_NAME

router = APIRouter()


@router.get("/health")
def get_health() -> dict[str, str]:
    return {"status": "UP", "service": SERVICE_NAME}
