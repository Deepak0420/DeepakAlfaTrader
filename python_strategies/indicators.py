"""Technical indicator calculations matching the Android Kotlin StrategyEngine."""
import math
from typing import List, Dict, Tuple


def ema_series(values: List[float], period: int) -> List[float]:
    if not values or period <= 0:
        return []
    k = 2.0 / (period + 1.0)
    out = [values[0]]
    ema = values[0]
    for v in values[1:]:
        ema = (v - ema) * k + ema
        out.append(ema)
    return out


def smma(values: List[float], period: int) -> float:
    if not values:
        return 0.0
    if len(values) < period:
        return values[-1]
    val = sum(values[:period]) / period
    for v in values[period:]:
        val = (val * (period - 1) + v) / period
    return val


def rsi(closes: List[float], period: int = 14) -> float:
    if len(closes) <= period:
        return 50.0
    gains = 0.0
    losses = 0.0
    for i in range(1, period + 1):
        diff = closes[i] - closes[i - 1]
        if diff >= 0:
            gains += diff
        else:
            losses -= diff
    avg_gain = gains / period
    avg_loss = losses / period
    for i in range(period + 1, len(closes)):
        diff = closes[i] - closes[i - 1]
        gain = diff if diff > 0 else 0.0
        loss = -diff if diff < 0 else 0.0
        avg_gain = (avg_gain * (period - 1) + gain) / period
        avg_loss = (avg_loss * (period - 1) + loss) / period
    if avg_loss == 0.0:
        return 100.0
    rs = avg_gain / avg_loss
    return 100.0 - (100.0 / (1.0 + rs))


def macd(closes: List[float], fast: int = 12, slow: int = 26, signal_period: int = 9) -> Tuple[float, float, float]:
    if len(closes) < slow:
        return 0.0, 0.0, 0.0
    fast_ema = ema_series(closes, fast)
    slow_ema = ema_series(closes, slow)
    macd_line = [f - s for f, s in zip(fast_ema, slow_ema)]
    sig_line = ema_series(macd_line, signal_period)
    return macd_line[-1], sig_line[-1], macd_line[-1] - sig_line[-1]


def bollinger_bands(closes: List[float], period: int = 20, mult: float = 2.0) -> Tuple[float, float, float]:
    if len(closes) < period:
        last = closes[-1] if closes else 0.0
        return last, last, last
    window = closes[-period:]
    mean = sum(window) / period
    variance = sum((x - mean) ** 2 for x in window) / period
    std = math.sqrt(variance)
    return mean + mult * std, mean, mean - mult * std


def compute_snapshot(candles: List[Dict]) -> Dict[str, float]:
    closes = [float(c["close"]) for c in candles]
    medians = [(float(c["high"]) + float(c["low"])) / 2.0 for c in candles]
    m_line, m_sig, m_hist = macd(closes)
    bb_up, bb_mid, bb_low = bollinger_bands(closes)
    return {
        "rsi14": rsi(closes, 14),
        "ema9": ema_series(closes, 9)[-1],
        "ema21": ema_series(closes, 21)[-1],
        "ema50": ema_series(closes, 50)[-1],
        "macdLine": m_line,
        "macdSignal": m_sig,
        "macdHistogram": m_hist,
        "bbUpper": bb_up,
        "bbMiddle": bb_mid,
        "bbLower": bb_low,
        "alligatorJaw": smma(medians, 13),
        "alligatorTeeth": smma(medians, 8),
        "alligatorLips": smma(medians, 5),
    }
