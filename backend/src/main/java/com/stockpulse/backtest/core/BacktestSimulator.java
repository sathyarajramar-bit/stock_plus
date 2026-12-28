package com.stockpulse.backtest.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Replays history day by day and trades the signals it is given, long only.
 *
 * <p><b>No look-ahead.</b> A signal belongs to the day whose close made it known. It is acted on
 * at the open of the stock's next trading day, never on its own day, and an exit decision of a
 * day uses that day's prices only.
 *
 * <p>The rules, in the order they apply on each day:
 * <ol>
 *   <li><b>Entries</b> at the open, for yesterday's signals, best priority first, while a position
 *       slot and enough cash are free. Each position is given the same fixed amount, the initial
 *       capital divided by the number of slots; profits are not reinvested. A stock already held
 *       is not bought again. A slot freed by a sale is available from the next day.</li>
 *   <li><b>Exits</b>, for every open position including those bought this morning:
 *       <ul>
 *         <li>a position bought earlier that opens at or below its stop is sold at the open, the
 *             worse price, not at the stop; one that opens at or above its target is sold at the
 *             open;</li>
 *         <li>otherwise the stop is hit when the day's low reaches it, the target when the high
 *             does. A day that reaches both is counted as the stop: daily candles do not say
 *             which came first, so the worse outcome is assumed;</li>
 *         <li>otherwise the position is sold at the close once it was held the longest allowed
 *             time.</li>
 *       </ul></li>
 *   <li><b>Equity</b> at the close: cash plus the open positions at their latest close.</li>
 * </ol>
 *
 * <p>Every fill is made worse by the slippage, and every order pays brokerage and taxes on its
 * amount. Positions still open at the end are valued as if sold at their last close.
 */
public final class BacktestSimulator {

    private static final int MONEY_SCALE = 2;
    private static final int PRICE_SCALE = 4;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private BacktestSimulator() {
    }

    public record Bar(LocalDate date, BigDecimal open, BigDecimal high, BigDecimal low, BigDecimal close) {
    }

    /**
     * A stock passed the entry rule at the close of a day.
     *
     * @param priority decides which signals are taken when there are more than free slots,
     *                 highest first; null goes last
     */
    public record Signal(String symbol, LocalDate date, BigDecimal priority) {
    }

    /**
     * A completed round trip.
     *
     * @param entryPrice    the fill, slippage included
     * @param exitPrice     the fill, slippage included
     * @param grossPnl      (exit − entry) × quantity
     * @param costs         brokerage and taxes of both orders
     * @param netPnl        gross less costs
     * @param returnPercent net result in percent of what the purchase cost
     * @param holdingDays   trading days held, counting the entry day
     */
    public record Trade(String symbol, LocalDate signalDate, LocalDate entryDate, BigDecimal entryPrice,
                        LocalDate exitDate, BigDecimal exitPrice, long quantity, ExitReason exitReason,
                        BigDecimal grossPnl, BigDecimal costs, BigDecimal netPnl, BigDecimal returnPercent,
                        int holdingDays) {
    }

    public record EquityPoint(LocalDate date, BigDecimal equity) {
    }

    /**
     * @param trades            in the order they were closed
     * @param equityCurve       one point per trading day of the period
     * @param signals           signals that could have been acted on (the stock traded again afterwards)
     * @param signalsNotTaken   of those, the ones passed over: no free slot, the stock was already
     *                          held, or the cash did not buy a single share
     */
    public record Result(List<Trade> trades, List<EquityPoint> equityCurve, int signals, int signalsNotTaken) {
    }

    /**
     * @param barsBySymbol each stock's candles of the tested period, oldest first
     * @param signals      entry signals; one whose stock has no later candle is ignored
     */
    public static Result run(BacktestSettings settings, Map<String, List<Bar>> barsBySymbol, List<Signal> signals) {
        Map<String, Map<LocalDate, Bar>> bars = new HashMap<>();
        // For each stock and day, the signal of its previous trading day: what may be bought this morning.
        Map<LocalDate, List<Signal>> actionable = new TreeMap<>();
        Set<LocalDate> calendar = new TreeSet<>();
        Map<String, Map<LocalDate, LocalDate>> nextDay = new HashMap<>();
        barsBySymbol.forEach((symbol, series) -> {
            Map<LocalDate, Bar> byDate = new HashMap<>();
            Map<LocalDate, LocalDate> next = new HashMap<>();
            for (int i = 0; i < series.size(); i++) {
                Bar bar = series.get(i);
                if (i > 0 && !series.get(i - 1).date().isBefore(bar.date())) {
                    throw new IllegalArgumentException("Candles of " + symbol + " are not in order");
                }
                byDate.put(bar.date(), bar);
                calendar.add(bar.date());
                if (i + 1 < series.size()) {
                    next.put(bar.date(), series.get(i + 1).date());
                }
            }
            bars.put(symbol, byDate);
            nextDay.put(symbol, next);
        });
        Set<String> seen = new HashSet<>();
        for (Signal signal : signals) {
            LocalDate entryDay = nextDay.getOrDefault(signal.symbol(), Map.of()).get(signal.date());
            if (entryDay != null && seen.add(signal.symbol() + "@" + signal.date())) {
                actionable.computeIfAbsent(entryDay, day -> new ArrayList<>()).add(signal);
            }
        }

        BigDecimal slot = settings.initialCapital()
                .divide(BigDecimal.valueOf(settings.maxPositions()), MONEY_SCALE, RoundingMode.DOWN);
        BigDecimal costRate = settings.brokeragePercent().add(settings.taxesPercent())
                .divide(HUNDRED, 8, RoundingMode.HALF_UP);
        BigDecimal slippage = settings.slippagePercent().divide(HUNDRED, 8, RoundingMode.HALF_UP);

        BigDecimal cash = settings.initialCapital().setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        Map<String, Position> open = new TreeMap<>();
        Map<String, BigDecimal> lastClose = new HashMap<>();
        List<Trade> trades = new ArrayList<>();
        List<EquityPoint> curve = new ArrayList<>();
        int signalCount = 0;
        int notTaken = 0;

        for (LocalDate day : calendar) {
            // 1. Entries at the open.
            List<Signal> todays = new ArrayList<>(actionable.getOrDefault(day, List.of()));
            todays.sort(Comparator.comparing(Signal::priority, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(Signal::symbol));
            for (Signal signal : todays) {
                signalCount++;
                Bar bar = bars.get(signal.symbol()).get(day);
                if (open.containsKey(signal.symbol()) || open.size() >= settings.maxPositions()) {
                    notTaken++;
                    continue;
                }
                BigDecimal fill = price(bar.open().multiply(BigDecimal.ONE.add(slippage)));
                BigDecimal budget = cash.min(slot);
                // The shares and the costs of buying them must both fit into the budget.
                long quantity = budget.divide(fill.multiply(BigDecimal.ONE.add(costRate)), 0, RoundingMode.DOWN)
                        .longValue();
                if (quantity < 1) {
                    notTaken++;
                    continue;
                }
                BigDecimal amount = money(fill.multiply(BigDecimal.valueOf(quantity)));
                BigDecimal entryCosts = money(amount.multiply(costRate));
                cash = cash.subtract(amount).subtract(entryCosts);
                open.put(signal.symbol(), new Position(signal.symbol(), signal.date(), day, fill, quantity, amount,
                        entryCosts,
                        settings.stopLossPercent() == null ? null : price(fill.multiply(
                                BigDecimal.ONE.subtract(settings.stopLossPercent().divide(HUNDRED, 8, RoundingMode.HALF_UP)))),
                        settings.targetPercent() == null ? null : price(fill.multiply(
                                BigDecimal.ONE.add(settings.targetPercent().divide(HUNDRED, 8, RoundingMode.HALF_UP))))));
            }

            // 2. Exits.
            for (Position position : List.copyOf(open.values())) {
                Bar bar = bars.get(position.symbol).get(day);
                if (bar == null) {
                    continue; // the stock did not trade today
                }
                position.daysHeld++;
                boolean boughtToday = position.entryDate.equals(day);
                BigDecimal quoted = null;
                ExitReason reason = null;
                if (!boughtToday && position.stop != null && bar.open().compareTo(position.stop) <= 0) {
                    quoted = bar.open();
                    reason = ExitReason.STOP_LOSS;
                } else if (!boughtToday && position.target != null && bar.open().compareTo(position.target) >= 0) {
                    quoted = bar.open();
                    reason = ExitReason.TARGET;
                } else if (position.stop != null && bar.low().compareTo(position.stop) <= 0) {
                    quoted = position.stop;
                    reason = ExitReason.STOP_LOSS;
                } else if (position.target != null && bar.high().compareTo(position.target) >= 0) {
                    quoted = position.target;
                    reason = ExitReason.TARGET;
                } else if (position.daysHeld >= settings.maxHoldingDays()) {
                    quoted = bar.close();
                    reason = ExitReason.TIME;
                }
                if (reason != null) {
                    Trade trade = close(position, day, quoted, reason, slippage, costRate);
                    cash = cash.add(proceeds(trade, position));
                    trades.add(trade);
                    open.remove(position.symbol);
                }
            }

            // 3. Equity at the close.
            barsBySymbol.keySet().forEach(symbol -> {
                Bar bar = bars.get(symbol).get(day);
                if (bar != null) {
                    lastClose.put(symbol, bar.close());
                }
            });
            BigDecimal equity = cash;
            for (Position position : open.values()) {
                equity = equity.add(money(lastClose.get(position.symbol).multiply(BigDecimal.valueOf(position.quantity))));
            }
            curve.add(new EquityPoint(day, equity));
        }

        // What is still open is valued as if sold at its last close, so that the result is all in cash.
        if (!open.isEmpty()) {
            LocalDate lastDay = curve.get(curve.size() - 1).date();
            for (Position position : List.copyOf(open.values())) {
                Trade trade = close(position, lastDay, lastClose.get(position.symbol), ExitReason.END_OF_DATA,
                        slippage, costRate);
                cash = cash.add(proceeds(trade, position));
                trades.add(trade);
            }
            curve.set(curve.size() - 1, new EquityPoint(lastDay, cash));
        }
        return new Result(List.copyOf(trades), List.copyOf(curve), signalCount, notTaken);
    }

    private static Trade close(Position position, LocalDate day, BigDecimal quoted, ExitReason reason,
                               BigDecimal slippage, BigDecimal costRate) {
        BigDecimal fill = price(quoted.multiply(BigDecimal.ONE.subtract(slippage)));
        BigDecimal amount = money(fill.multiply(BigDecimal.valueOf(position.quantity)));
        BigDecimal exitCosts = money(amount.multiply(costRate));
        BigDecimal gross = amount.subtract(position.amount);
        BigDecimal costs = position.entryCosts.add(exitCosts);
        BigDecimal net = gross.subtract(costs);
        BigDecimal paid = position.amount.add(position.entryCosts);
        return new Trade(position.symbol, position.signalDate, position.entryDate, position.entryPrice, day, fill,
                position.quantity, reason, gross, costs, net,
                net.multiply(HUNDRED).divide(paid, MONEY_SCALE, RoundingMode.HALF_UP), Math.max(position.daysHeld, 1));
    }

    /** The cash a sale brings in: what was paid for the position plus its net result. */
    private static BigDecimal proceeds(Trade trade, Position position) {
        return position.amount.add(position.entryCosts).add(trade.netPnl());
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal price(BigDecimal value) {
        return value.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
    }

    private static final class Position {

        private final String symbol;
        private final LocalDate signalDate;
        private final LocalDate entryDate;
        private final BigDecimal entryPrice;
        private final long quantity;
        private final BigDecimal amount;
        private final BigDecimal entryCosts;
        private final BigDecimal stop;
        private final BigDecimal target;
        private int daysHeld;

        Position(String symbol, LocalDate signalDate, LocalDate entryDate, BigDecimal entryPrice, long quantity,
                 BigDecimal amount, BigDecimal entryCosts, BigDecimal stop, BigDecimal target) {
            this.symbol = symbol;
            this.signalDate = signalDate;
            this.entryDate = entryDate;
            this.entryPrice = entryPrice;
            this.quantity = quantity;
            this.amount = amount;
            this.entryCosts = entryCosts;
            this.stop = stop;
            this.target = target;
        }
    }
}
