"""检查评测题集本身：标注的证据必须是种子数据里真实存在、顾客能买到的商品。"""

import re
from pathlib import Path

from elm_benchmark.agent_eval.dataset import CATEGORIES, load_dataset

ROOT = Path(__file__).resolve().parents[2]
DATASET = ROOT / "benchmark" / "datasets" / "agent-eval-v1.jsonl"
SHOP_SEED = ROOT / "deploy" / "mysql" / "init" / "02-shop.sql"

# 种子数据中营业且通过审核的店铺：900003 临时闭店，900005 待审核。
OPEN_SHOPS = {900001, 900002, 900004}


def purchasable_items() -> set[str]:
    sql = SHOP_SEED.read_text(encoding="utf-8")
    items: set[str] = set()

    dishes = sql.split("INSERT INTO dishes")[1].split("ON DUPLICATE KEY")[0]
    pattern = r"\((\d+), (\d+), \d+, '[^']*', [\d.]+, (\d+), [^,]+, '[^']*', (\d), (\d)\)"
    for dish_id, shop_id, stock, status, deleted in re.findall(pattern, dishes):
        if int(shop_id) in OPEN_SHOPS and int(stock) > 0 and status == "1" and deleted == "0":
            items.add(f"dish:{dish_id}")

    setmeals = sql.split("INSERT INTO setmeals")[1].split("ON DUPLICATE KEY")[0]
    pattern = r"\((\d+), (\d+), \d+, '[^']*',\s*[\d.]+,\s*NULL, '[^']*',\s*(\d), (\d)\)"
    for setmeal_id, shop_id, status, deleted in re.findall(pattern, setmeals):
        if int(shop_id) in OPEN_SHOPS and status == "1" and deleted == "0":
            items.add(f"setmeal:{setmeal_id}")
    return items


def test_dataset_is_well_formed():
    dataset = load_dataset(DATASET)

    assert len(dataset.cases) == 30
    assert {case.category for case in dataset.cases} == set(CATEGORIES)
    assert len(dataset.sha256) == 64


def test_seed_parser_finds_expected_items():
    items = purchasable_items()

    assert "dish:900001" in items
    assert "setmeal:900004" in items
    assert "dish:900007" not in items, "咖喱鸡排饭库存为 0"
    assert "dish:900008" not in items, "芝士蛋糕已下架"
    assert "dish:900021" not in items, "川香二店未通过审核"


def test_labelled_evidence_exists_and_is_purchasable():
    items = purchasable_items()

    for case in load_dataset(DATASET).cases:
        for item in case.relevant_ids:
            assert item in items, f"{case.id} 标注的 {item} 不是可购买的商品"


def test_refusal_cases_have_no_labelled_evidence():
    for case in load_dataset(DATASET).cases:
        if case.expect_refusal:
            assert case.category == "unanswerable"
            assert not case.relevant_ids
