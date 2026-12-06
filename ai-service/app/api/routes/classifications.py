from fastapi import APIRouter, HTTPException, status

from app.schemas.classification import (
    ClassificationRequest,
    ClassificationResponse,
)
from app.services.classifier import (
    GeminiAuthenticationError,
    GeminiConfigurationError,
    GeminiModelUnavailableError,
    GeminiProviderError,
    GeminiQuotaError,
    GeminiServiceUnavailableError,
    GeminiTimeoutError,
    classify_ticket,
)

router = APIRouter(prefix="/internal/v1", tags=["classifications"])


@router.post(
    "/classifications",
    response_model=ClassificationResponse,
    responses={
        status.HTTP_501_NOT_IMPLEMENTED: {
            "description": "The classification model has not been integrated."
        }
    },
)
def create_classification(
    request: ClassificationRequest,
) -> ClassificationResponse:
    try:
        return classify_ticket(request)
    except GeminiConfigurationError as error:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail=str(error),
        ) from error
    except GeminiAuthenticationError as error:
        raise HTTPException(status_code=502, detail=str(error)) from error
    except GeminiModelUnavailableError as error:
        raise HTTPException(status_code=502, detail=str(error)) from error
    except GeminiQuotaError as error:
        raise HTTPException(status_code=429, detail=str(error)) from error
    except GeminiTimeoutError as error:
        raise HTTPException(status_code=504, detail=str(error)) from error
    except GeminiServiceUnavailableError as error:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail=str(error)
        ) from error
    except GeminiProviderError as error:
        raise HTTPException(status_code=502, detail=str(error)) from error
