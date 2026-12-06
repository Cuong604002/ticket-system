from fastapi import FastAPI

from app.api.routes.classifications import router as classifications_router
from app.api.routes.health import router as health_router
from app.core.config import SERVICE_NAME

app = FastAPI(
    title=SERVICE_NAME,
    description="Independent AI service for ticket classification.",
    version="0.1.0",
)

app.include_router(health_router)
app.include_router(classifications_router)
