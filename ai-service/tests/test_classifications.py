import json

import httpx2
import pytest
from fastapi.testclient import TestClient
from google.genai.errors import ClientError, ServerError

from app.main import app
from app.schemas.classification import GeminiClassificationResult
from app.services import classifier

client = TestClient(app)


class FakeModels:
    def __init__(self, result: str | Exception):
        self.result = result
        self.last_kwargs = None

    def generate_content(self, **kwargs):
        self.last_kwargs = kwargs
        if isinstance(self.result, Exception):
            raise self.result
        return type("FakeResponse", (), {"text": self.result})()


class FakeClient:
    def __init__(self, result: str | Exception):
        self.models = FakeModels(result)

    def __enter__(self):
        return self

    def __exit__(self, *_args):
        return False


def mock_gemini(monkeypatch, result: str | Exception) -> None:
    monkeypatch.setenv("GEMINI_API_KEY", "test-api-key")
    monkeypatch.setenv("GEMINI_MODEL", "test-flash-model")
    fake_client = FakeClient(result)
    monkeypatch.setattr(classifier.genai, "Client", lambda **_kwargs: fake_client)
    return fake_client


@pytest.mark.parametrize(
    ("category", "abstained"),
    [
        ("PAYMENT", False),
        ("ACCOUNT", False),
        ("TECHNICAL", False),
        ("UNCATEGORIZED", True),
    ],
)
def test_classification_categories_use_mocked_gemini(
    monkeypatch,
    category: str,
    abstained: bool,
) -> None:
    mock_gemini(
        monkeypatch,
        json.dumps({
            "category": category,
            "confidenceScore": 0.62,
            "reason": "The ticket describes this customer issue.",
        }),
    )

    response = client.post(
        "/internal/v1/classifications",
        json={"requestId": "test-request-001", "content": "Fake ticket text"},
    )

    assert response.status_code == 200
    result = response.json()
    assert result["requestId"] == "test-request-001"
    assert result["category"] == category
    assert result["confidenceScore"] == 0.62
    assert result["modelVersion"] == "test-flash-model"
    assert result["abstained"] is abstained
    assert result["reason"] == "The ticket describes this customer issue."


def test_gemini_request_uses_json_schema_with_api_field_aliases(monkeypatch) -> None:
    fake_client = mock_gemini(
        monkeypatch,
        json.dumps({
            "category": "PAYMENT",
            "confidenceScore": 0.62,
            "reason": "The ticket is about a payment.",
        }),
    )

    response = client.post(
        "/internal/v1/classifications",
        json={"requestId": "schema-check-001", "content": "Fake payment request"},
    )

    assert response.status_code == 200
    request_config = fake_client.models.last_kwargs["config"]
    schema = request_config.response_json_schema
    assert request_config.response_schema is None
    assert request_config.response_mime_type == "application/json"
    assert schema == GeminiClassificationResult.model_json_schema(by_alias=True)
    assert set(schema["properties"]) == {"category", "confidenceScore", "reason"}
    assert schema["properties"]["category"]["enum"] == [
        "PAYMENT", "TECHNICAL", "ACCOUNT", "UNCATEGORIZED"
    ]
    assert schema["properties"]["confidenceScore"]["type"] == "number"
    assert schema["properties"]["reason"]["type"] == "string"
    assert set(schema["required"]) == {"category", "confidenceScore", "reason"}


def test_classification_rejects_missing_content() -> None:
    response = client.post(
        "/internal/v1/classifications",
        json={"requestId": "test-request-001"},
    )

    assert response.status_code == 422
    assert any(error["loc"][-1] == "content" for error in response.json()["detail"])


def test_classification_rejects_missing_request_id() -> None:
    response = client.post(
        "/internal/v1/classifications",
        json={"content": "A ticket description"},
    )

    assert response.status_code == 422
    assert any(error["loc"][-1] == "requestId" for error in response.json()["detail"])


def test_classification_returns_503_when_api_key_is_missing(monkeypatch) -> None:
    monkeypatch.delenv("GEMINI_API_KEY", raising=False)
    monkeypatch.setenv("GEMINI_MODEL", "test-flash-model")

    response = client.post(
        "/internal/v1/classifications",
        json={"requestId": "test-request-001", "content": "Fake ticket text"},
    )

    assert response.status_code == 503
    assert "GEMINI_API_KEY" in response.json()["detail"]


@pytest.mark.parametrize(
    ("model_text", "expected_detail", "error_type", "field_path"),
    [
        (None, "Gemini returned an empty response or invalid JSON.", "json_parsing", "-"),
        ("", "Gemini returned an empty response or invalid JSON.", "json_parsing", "-"),
        ("{\"category\":", "Gemini returned an empty response or invalid JSON.", "json_parsing", "-"),
        (
            "```json\n{\"category\":\"TECHNICAL\"}\n```",
            "Gemini returned an empty response or invalid JSON.",
            "json_parsing",
            "-",
        ),
        (
            json.dumps({"category": "technical", "confidenceScore": 0.8, "reason": "Reason"}),
            "Gemini returned a category outside the allowed values.",
            "category_validation",
            "category",
        ),
        (
            json.dumps({"category": " TECHNICAL ", "confidenceScore": 0.8, "reason": "Reason"}),
            "Gemini returned a category outside the allowed values.",
            "category_validation",
            "category",
        ),
        (
            json.dumps({"category": "DELIVERY", "confidenceScore": 0.8, "reason": "Reason"}),
            "Gemini returned a category outside the allowed values.",
            "category_validation",
            "category",
        ),
        (
            json.dumps({"category": "TECHNICAL", "reason": "Reason"}),
            "Gemini response did not match the required schema.",
            "schema_validation",
            "confidenceScore",
        ),
        (
            json.dumps({"category": "TECHNICAL", "confidenceScore": 0.8}),
            "Gemini response did not match the required schema.",
            "schema_validation",
            "reason",
        ),
        (
            json.dumps({"category": "TECHNICAL", "confidenceScore": 1.01, "reason": "Reason"}),
            "Gemini response did not match the required schema.",
            "schema_validation",
            "confidenceScore",
        ),
        (
            json.dumps({"category": "TECHNICAL", "confidenceScore": 0.8, "reason": "   "}),
            "Gemini response did not match the required schema.",
            "schema_validation",
            "reason",
        ),
        (
            json.dumps({"category": "TECHNICAL", "confidenceScore": 0.8, "reason": "R" * 241}),
            "Gemini response did not match the required schema.",
            "schema_validation",
            "reason",
        ),
        (
            json.dumps({"category": "TECHNICAL", "confidenceScore": 0.8, "reason": "Reason", "extra": "value"}),
            "Gemini response did not match the required schema.",
            "schema_validation",
            "extra",
        ),
    ],
)
def test_invalid_gemini_output_is_classified_and_logged_safely(
    monkeypatch,
    caplog,
    model_text,
    expected_detail: str,
    error_type: str,
    field_path: str,
) -> None:
    mock_gemini(monkeypatch, model_text)

    with caplog.at_level("WARNING", logger=classifier.__name__):
        response = client.post(
            "/internal/v1/classifications",
            json={"requestId": "parse-test-001", "content": "Fake ticket text"},
        )

    assert response.status_code == 502
    assert response.json() == {"detail": expected_detail}
    assert f"error_type={error_type}" in caplog.text
    assert f"field_path={field_path}" in caplog.text
    assert "request_id=parse-test-001" in caplog.text
    assert "model_id=test-flash-model" in caplog.text
    assert "occurred_at=" in caplog.text
    assert "Fake ticket text" not in caplog.text
    assert "test-api-key" not in caplog.text
    if isinstance(model_text, str) and model_text:
        assert model_text not in caplog.text


def test_valid_technical_response_contract_is_unchanged(monkeypatch) -> None:
    mock_gemini(
        monkeypatch,
        json.dumps({
            "category": "TECHNICAL",
            "confidenceScore": 0.81,
            "reason": "The ticket describes a website failure.",
        }),
    )

    response = client.post(
        "/internal/v1/classifications",
        json={"requestId": "technical-test-001", "content": "Fake ticket text"},
    )

    assert response.status_code == 200
    assert set(response.json()) == {
        "requestId", "category", "confidenceScore", "modelVersion", "abstained", "reason"
    }
    assert response.json() == {
        "requestId": "technical-test-001",
        "category": "TECHNICAL",
        "confidenceScore": 0.81,
        "modelVersion": "test-flash-model",
        "abstained": False,
        "reason": "The ticket describes a website failure.",
    }


@pytest.mark.parametrize(
    ("error", "expected_status", "message_fragment"),
    [
        (httpx2.TimeoutException("timeout"), 504, "did not respond"),
        (httpx2.ConnectError("connection failed"), 503, "Could not connect"),
        (ServerError(500, {"error": {"message": "upstream"}}), 502, "server error (HTTP 500)"),
        (ServerError(502, {"error": {"message": "upstream"}}), 502, "server error (HTTP 502)"),
        (ServerError(503, {"error": {"message": "upstream"}}), 503, "temporarily unavailable"),
        (ServerError(504, {"error": {"message": "upstream"}}), 504, "timed out"),
        (ClientError(401, {"error": {"message": "unauthorized"}}), 502, "API key"),
        (ClientError(403, {"error": {"message": "forbidden"}}), 502, "API key"),
        (ClientError(429, {"error": {"message": "quota"}}), 429, "quota"),
        (ClientError(400, {"error": {"message": "API key not valid"}}), 502, "API key"),
        (ClientError(400, {"error": {"message": "bad request"}}), 502, "HTTP 400"),
        (ClientError(404, {"error": {"message": "model"}}), 502, "GEMINI_MODEL"),
        (ClientError(500, {"error": {"message": "upstream"}}), 502, "HTTP 500"),
    ],
)
def test_classification_maps_gemini_errors_without_fabricating_result(
    monkeypatch,
    error: Exception,
    expected_status: int,
    message_fragment: str,
) -> None:
    mock_gemini(monkeypatch, error)

    response = client.post(
        "/internal/v1/classifications",
        json={"requestId": "test-request-001", "content": "Fake ticket text"},
    )

    assert response.status_code == expected_status
    assert message_fragment in response.json()["detail"]
