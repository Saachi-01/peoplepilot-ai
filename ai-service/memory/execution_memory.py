from dataclasses import dataclass, field
from typing import Any


@dataclass
class ExecutionMemory:
    execution_id: str
    organization_id: str
    user_id: str
    user_roles: list[str]
    steps_completed: list[str] = field(default_factory=list)
    artifacts: dict[str, Any] = field(default_factory=dict)

    def checkpoint(self, step_name: str, data: Any = None) -> None:
        self.steps_completed.append(step_name)
        if data is not None:
            self.artifacts[step_name] = data
