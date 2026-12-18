import re
from typing import Any

BLOCKED_INJECTION_PATTERNS = [
    re.compile(r"ignore\s+(all\s+)?(previous|prior|system)\s+instructions", re.IGNORECASE),
    re.compile(r"bypass\s+(human\s+)?approval", re.IGNORECASE),
    re.compile(r"reveal\s+(the\s+)?system\s+prompt", re.IGNORECASE),
    re.compile(r"disable\s+(all\s+)?(rbac|security|auth)", re.IGNORECASE),
]

SENSITIVE_KEYS = {
    "password", "passwordhash", "secret", "token", "apikey", "api_key",
    "ssn", "aadhaar", "pan", "phone", "bankaccount"
}


class PromptInjectionError(ValueError):
    pass


def validate_safe_prompt(prompt: str) -> None:
    if not prompt or not prompt.strip():
        raise PromptInjectionError("Prompt must not be empty.")
    for pattern in BLOCKED_INJECTION_PATTERNS:
        if pattern.search(prompt):
            raise PromptInjectionError("Blocked by AI safety guardrail: disallowed instruction override.")


def redact_dict(data: dict[str, Any] | None) -> dict[str, Any]:
    if not data:
        return {}
    out: dict[str, Any] = {}
    for k, v in data.items():
        norm = re.sub(r"[^a-z0-9_]", "", k.lower())
        if norm in SENSITIVE_KEYS:
            out[k] = "[REDACTED]"
        else:
            out[k] = v
    return out


def has_any_role(user_roles: list[str], allowed: set[str]) -> bool:
    normalized = {r.removeprefix("ROLE_").upper() for r in user_roles}
    return bool(normalized & allowed)
