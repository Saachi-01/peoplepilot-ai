import json
import os
import re
from typing import Any
from prompts.system_prompts import SUPERVISOR_SYSTEM_PROMPT


class LlmPlannerClient:
    """
    Plans HR workflow intent and extracts structured parameters via Anthropic Claude API
    when ANTHROPIC_API_KEY is configured, or falls back to a deterministic Demo Planner
    for offline / test execution without faking live API connectivity.
    """

    def __init__(self) -> None:
        self.api_key = os.getenv("ANTHROPIC_API_KEY", "").strip()
        self.model = os.getenv("ANTHROPIC_MODEL", "claude-sonnet-4-20250514")

    def plan_request(self, prompt: str, workflow_hint: str | None = None) -> dict[str, Any]:
        if self.api_key:
            try:
                import anthropic
                client = anthropic.Anthropic(api_key=self.api_key)
                msg = client.messages.create(
                    model=self.model,
                    max_tokens=600,
                    system=SUPERVISOR_SYSTEM_PROMPT,
                    messages=[{
                        "role": "user",
                        "content": f"Workflow hint: {workflow_hint or 'AUTO'}\nRequest: {prompt}",
                    }],
                )
                text = "".join(block.text for block in msg.content if hasattr(block, "text"))
                parsed = json.loads(text)
                parsed["planner_mode"] = "CLAUDE_API"
                return parsed
            except Exception:
                # Fall back safely to deterministic parser if structured parse fails
                pass

        return self._deterministic_demo_plan(prompt, workflow_hint)

    def _deterministic_demo_plan(self, prompt: str, workflow_hint: str | None) -> dict[str, Any]:
        low = prompt.lower()
        hint = (workflow_hint or "").upper()

        if hint == "POLICY_QA" or any(
            k in low for k in ("policy", "leave", "holiday", "benefit", "vacation", "sick", "parental", "stipend", "handbook")
        ):
            return {
                "planner_mode": "MOCK_DEMO_PLANNER",
                "intent": "POLICY_QA",
                "steps": ["HR_KNOWLEDGE_AGENT"],
                "extracted_entities": {"raw_prompt": prompt},
            }

        if hint == "OFFBOARDING" or any(k in low for k in ("offboard", "exit", "resign", "deactivate")):
            code_match = re.search(r"\b(EMP[-_]?\d+)\b", prompt, re.IGNORECASE)
            return {
                "planner_mode": "MOCK_DEMO_PLANNER",
                "intent": "OFFBOARDING",
                "steps": ["OFFBOARDING_AGENT", "IT_OPERATIONS_AGENT", "COMMUNICATION_AGENT"],
                "extracted_entities": {
                    "employee_code": code_match.group(1).upper() if code_match else None,
                    "raw_prompt": prompt,
                },
            }

        if hint == "STATUS_QUERY" or any(
            k in low for k in ("show all", "which employees", "incomplete", "waiting", "summarize", "ongoing", "status")
        ):
            return {
                "planner_mode": "MOCK_DEMO_PLANNER",
                "intent": "STATUS_QUERY",
                "steps": ["ONBOARDING_AGENT"],
                "extracted_entities": {"raw_prompt": prompt},
            }

        if hint == "ONBOARDING" or any(k in low for k in ("onboard", "new hire", "joining")):
            name_match = re.search(
                r"(?i:onboard(?:ing)?(?:\s+for)?)\s+([A-Z][a-z]+(?:\s+[A-Z][a-z]+){0,2})",
                prompt,
            )
            role_match = re.search(r"\bas\s+(?:a|an)\s+([A-Za-z0-9 &/-]+?)(?:\s+in\b|\.|,|$)", prompt, re.IGNORECASE)
            dept_match = re.search(r"\bin\s+([A-Za-z0-9 &/-]+?)(?:\.|,|\s+His|\s+Her|\s+Joining|$)", prompt, re.IGNORECASE)
            return {
                "planner_mode": "MOCK_DEMO_PLANNER",
                "intent": "ONBOARDING",
                "steps": [
                    "ONBOARDING_AGENT",
                    "DOCUMENT_AGENT",
                    "IT_OPERATIONS_AGENT",
                    "COMMUNICATION_AGENT",
                ],
                "extracted_entities": {
                    "full_name": name_match.group(1).strip() if name_match else None,
                    "designation": role_match.group(1).strip() if role_match else "Software Engineer",
                    "department_name": dept_match.group(1).strip() if dept_match else "Engineering",
                },
            }

        if "document" in low or "pdf" in low:
            return {
                "planner_mode": "MOCK_DEMO_PLANNER",
                "intent": "DOCUMENT_REVIEW",
                "steps": ["DOCUMENT_AGENT"],
                "extracted_entities": {"raw_prompt": prompt},
            }

        if "remind" in low or "email" in low or "welcome" in low:
            return {
                "planner_mode": "MOCK_DEMO_PLANNER",
                "intent": "COMMUNICATION",
                "steps": ["COMMUNICATION_AGENT"],
                "extracted_entities": {"raw_prompt": prompt},
            }

        return {
            "planner_mode": "MOCK_DEMO_PLANNER",
            "intent": "STATUS_QUERY",
            "steps": ["ONBOARDING_AGENT"],
            "extracted_entities": {"raw_prompt": prompt},
        }
