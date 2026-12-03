"""Confluence Strategy Engine (Python mirror of Android StrategyEngine.kt)."""
from typing import Dict, List
from indicators import compute_snapshot


def analyze_candles(candles: List[Dict]) -> Dict:
    if len(candles) < 25:
        return {
            "action": "WAIT",
            "confidence": 0,
            "summary": f"Collecting candles ({len(candles)}/25)...",
            "reasons": ["Minimum 25 candles needed for multi-indicator confirmation"],
        }

    snap = compute_snapshot(candles)
    last_price = float(candles[-1]["close"])
    prev_price = float(candles[-2]["close"])

    bull_score = 0
    bear_score = 0
    bull_reasons: List[str] = []
    bear_reasons: List[str] = []

    if snap["rsi14"] <= 32.0:
        bull_score += 25
        bull_reasons.append(f"RSI(14) oversold at {snap['rsi14']:.1f}")
    elif snap["rsi14"] >= 68.0:
        bear_score += 25
        bear_reasons.append(f"RSI(14) overbought at {snap['rsi14']:.1f}")
    elif 52.0 <= snap["rsi14"] <= 65.0:
        bull_score += 10
        bull_reasons.append(f"RSI bullish momentum ({snap['rsi14']:.1f})")
    elif 35.0 <= snap["rsi14"] <= 48.0:
        bear_score += 10
        bear_reasons.append(f"RSI bearish momentum ({snap['rsi14']:.1f})")

    if snap["ema9"] > snap["ema21"]:
        bull_score += 15
        bull_reasons.append("EMA 9 above EMA 21 (uptrend)")
        if last_price > snap["ema50"]:
            bull_score += 10
            bull_reasons.append("Price trading above EMA 50")
    elif snap["ema9"] < snap["ema21"]:
        bear_score += 15
        bear_reasons.append("EMA 9 below EMA 21 (downtrend)")
        if last_price < snap["ema50"]:
            bear_score += 10
            bear_reasons.append("Price trading below EMA 50")

    if snap["macdLine"] > snap["macdSignal"] and snap["macdHistogram"] > 0:
        bull_score += 20
        bull_reasons.append("MACD bullish histogram (+)")
    elif snap["macdLine"] < snap["macdSignal"] and snap["macdHistogram"] < 0:
        bear_score += 20
        bear_reasons.append("MACD bearish histogram (-)")

    band_range = max(snap["bbUpper"] - snap["bbLower"], 1e-9)
    bb_pos = (last_price - snap["bbLower"]) / band_range
    if bb_pos <= 0.15 and last_price >= prev_price:
        bull_score += 15
        bull_reasons.append("Lower Bollinger Band bounce zone")
    elif bb_pos >= 0.85 and last_price <= prev_price:
        bear_score += 15
        bear_reasons.append("Upper Bollinger Band rejection zone")

    if snap["alligatorLips"] > snap["alligatorTeeth"] > snap["alligatorJaw"]:
        bull_score += 15
        bull_reasons.append("Alligator mouth open UP")
    elif snap["alligatorLips"] < snap["alligatorTeeth"] < snap["alligatorJaw"]:
        bear_score += 15
        bear_reasons.append("Alligator mouth open DOWN")

    net_diff = abs(bull_score - bear_score)
    dominant = max(bull_score, bear_score)
    confidence = min(98, int((dominant * 0.65) + (net_diff * 0.55)))

    if bull_score > bear_score and confidence >= 65:
        return {
            "action": "BUY",
            "confidence": confidence,
            "summary": "PYTHON HIGH-PROBABILITY BUY",
            "reasons": bull_reasons,
            "indicators": snap,
        }
    if bear_score > bull_score and confidence >= 65:
        return {
            "action": "SELL",
            "confidence": confidence,
            "summary": "PYTHON HIGH-PROBABILITY SELL",
            "reasons": bear_reasons,
            "indicators": snap,
        }

    return {
        "action": "WAIT",
        "confidence": confidence,
        "summary": "NO CLEAR CONFLUENCE · WAIT",
        "reasons": [f"Mixed signals (Bull {bull_score} vs Bear {bear_score})"],
        "indicators": snap,
    }
