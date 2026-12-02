"""在本地演示站点用新顾客验证并发开户与重复充值。只操作该测试顾客的钱包。"""

from concurrent.futures import ThreadPoolExecutor
from decimal import Decimal
from http.cookiejar import CookieJar
import json
import secrets
from threading import Barrier
from urllib.request import build_opener
from urllib.request import HTTPCookieProcessor
from urllib.request import ProxyHandler
from urllib.request import Request
import uuid


BASE = "http://127.0.0.1:8080/api/v1"


def browser():
    return build_opener(ProxyHandler({}), HTTPCookieProcessor(CookieJar()))


def request(session, path, data=None):
    body = None if data is None else json.dumps(data).encode()
    call = Request(BASE + path, data=body, headers={"Content-Type": "application/json"})
    with session.open(call, timeout=30) as response:
        result = json.load(response, parse_float=Decimal)
    assert result["code"] == 1, result["msg"]
    return result["data"]


def simultaneously(sessions, action):
    barrier = Barrier(len(sessions))

    def start(session):
        barrier.wait(timeout=10)
        return action(session)

    with ThreadPoolExecutor(max_workers=len(sessions)) as pool:
        return list(pool.map(start, sessions))


def main():
    phone = "18" + "".join(secrets.choice("0123456789") for _ in range(9))
    password = uuid.uuid4().hex[:16]
    request(browser(), "/users", {"phone": phone, "password": password, "nickname": "钱包并发验收"})
    credentials = {"role": "CUSTOMER", "account": phone, "password": password}
    sessions = [browser() for _ in range(4)]
    for session in sessions:
        request(session, "/auth/login", credentials)

    wallets = simultaneously(sessions, lambda session: request(session, "/wallets/me"))
    assert len({row["balance"]["id"] for row in wallets}) == 1

    recharge = {"amount": "100", "requestNo": "concurrent-recharge"}
    receipts = simultaneously(
        sessions, lambda session: request(session, "/wallets/me/recharges", recharge)
    )
    assert len({receipt["txNo"] for receipt in receipts}) == 1
    balance = request(sessions[0], "/wallets/me")["balance"]
    assert balance["principalBalance"] == Decimal("100")
    assert request(sessions[0], "/wallets/me/transactions")["total"] == 1
    print("4 个首次请求共用同一钱包，4 次重复充值仅产生 1 笔本金和 1 条流水。")


if __name__ == "__main__":
    main()
