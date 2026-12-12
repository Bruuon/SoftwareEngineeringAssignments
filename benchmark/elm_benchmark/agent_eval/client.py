"""通过对外入口调用导购助手，与顾客在页面上的调用路径一致（nginx → 网关 → agent 服务）。"""

from __future__ import annotations

import json
import time
import urllib.error
import urllib.request
from dataclasses import dataclass
from http.cookiejar import CookieJar
from typing import Any


class AgentCallError(RuntimeError):
    """接口返回了非 2xx 状态或无法连接。"""


@dataclass(frozen=True)
class AgentReply:
    answer: str
    contexts: list[dict[str, Any]]
    tool_traces: list[str]
    latency_ms: int


class AgentClient:
    def __init__(self, base_url: str, timeout_seconds: float = 240) -> None:
        self._api = base_url.rstrip("/") + "/api/v1"
        self._timeout = timeout_seconds
        self._opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(CookieJar()))

    def _request(self, method: str, path: str, body: dict | None = None) -> Any:
        data = None if body is None else json.dumps(body, ensure_ascii=False).encode("utf-8")
        request = urllib.request.Request(
            self._api + path,
            data=data,
            method=method,
            headers={"Content-Type": "application/json"},
        )
        try:
            with self._opener.open(request, timeout=self._timeout) as response:
                payload = response.read().decode("utf-8")
        except urllib.error.HTTPError as failure:
            detail = failure.read().decode("utf-8", errors="replace")
            try:
                message = json.loads(detail).get("msg", detail)
            except json.JSONDecodeError:
                message = detail
            raise AgentCallError(f"HTTP {failure.code}：{message}") from failure
        except (urllib.error.URLError, TimeoutError) as failure:
            raise AgentCallError(f"无法连接 {self._api}：{failure}") from failure
        if not payload:
            return None
        return json.loads(payload).get("data")

    def login(self, phone: str, password: str) -> None:
        self._request(
            "POST",
            "/auth/login",
            {"role": "CUSTOMER", "account": phone, "password": password},
        )

    def status(self) -> dict[str, Any]:
        return self._request("GET", "/agent/status")

    def ask(self, session_id: str, question: str, current_shop_id: int | None) -> AgentReply:
        body: dict[str, Any] = {"message": question, "includeContexts": True}
        if current_shop_id is not None:
            body["currentShopId"] = current_shop_id

        started = time.perf_counter()
        data = self._request("POST", f"/agent/sessions/{session_id}/messages", body)
        latency_ms = int((time.perf_counter() - started) * 1000)

        return AgentReply(
            answer=data.get("reply", ""),
            contexts=list(data.get("contexts", [])),
            tool_traces=list(data.get("toolTraces", [])),
            latency_ms=latency_ms,
        )

    def clear(self, session_id: str) -> None:
        self._request("DELETE", f"/agent/sessions/{session_id}")
