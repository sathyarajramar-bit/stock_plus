package com.stockpulse.backtest.core;

import com.stockpulse.backtest.core.BacktestSimulator.EquityPoint;
import com.stockpulse.backtest.core.BacktestSimulator.Trade;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * What a simulation came to. A figure that cannot be worked out is null: a win rate without
 * trades, a risk/reward ratio without both a win and a loss.
 *
 * @param winningTrades       trades with a net profit
 * @param losingTrades        trades with a net loss; a trade that came out at exactly zero is neither
 * @param winRatePercent      winning trades in percent of all trades
 * @param netPnl              sum of the net results of all trades
 * @param averagePnl          net result per trade
 * @param averageWin          average net profit of the winning trades
 * @param averageLoss         average net loss of the losing trades, as a negative amount
 * @param riskReward          average win divided by the size of the average loss
 * @param profitFactor        all profits divided by the size of all losses
 * @param maxDrawdownPercent  the largest fall of the equity from an earlier high, in percent of that high
 * @param maxDrawdownAmount   the same fall as an amount
 * @param totalReturnPercent  net result in percent of the initial capital
 * @param totalCosts          brokerage and taxes of all orders
 * @param averageHoldingDays  trading days a position was held on average
 */
public record BacktestMetrics(int totalTrades, int winningTrades, int losingTrades, BigDecimal winRatePercent,
                              BigDecimal netPnl, BigDecimal averagePnl, BigDecimal averageWin,
                              BigDecimal averageLoss, BigDecimal riskReward, BigDecimal profitFactor,
                              BigDecimal maxDrawdownPercent, BigDecimal maxDrawdownAmount, BigDecimal finalEquity,
                              BigDecimal totalReturnPercent, BigDecimal totalCosts, BigDecimal averageHoldingDays) {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public static BacktestMetrics of(List<Trade> trades, List<EquityPoint> equityCurve, BigDecimal initialCapital) {
        BigDecimal zero = BigDecimal.ZERO.setScale(2);
        BigDecimal net = zero;
        BigDecimal profits = zero;
        BigDecimal losses = zero;
        BigDecimal costs = zero;
        int winning = 0;
        int losing = 0;
        long days = 0;
        for (Trade trade : trades) {
            net = net.add(trade.netPnl());
            costs = costs.add(trade.costs());
            days += trade.holdingDays();
            if (trade.netPnl().signum() > 0) {
                winning++;
                profits = profits.add(trade.netPnl());
            } else if (trade.netPnl().signum() < 0) {
                losing++;
                losses = losses.add(trade.netPnl());
            }
        }
        int total = trades.size();
        BigDecimal averageWin = winning == 0 ? null : divide(profits, winning);
        BigDecimal averageLoss = losing == 0 ? null : divide(losses, losing);

        // The fall from the highest equity so far; the starting capital is the first high.
        BigDecimal peak = initialCapital;
        BigDecimal worstAmount = zero;
        BigDecimal worstPercent = zero;
        for (EquityPoint point : equityCurve) {
            if (point.equity().compareTo(peak) > 0) {
                peak = point.equity();
            }
            BigDecimal fall = peak.subtract(point.equity());
            BigDecimal percent = fall.multiply(HUNDRED).divide(peak, 2, RoundingMode.HALF_UP);
            if (percent.compareTo(worstPercent) > 0) {
                worstPercent = percent;
                worstAmount = fall.setScale(2, RoundingMode.HALF_UP);
            }
        }
        BigDecimal finalEquity = initialCapital.add(net).setScale(2, RoundingMode.HALF_UP);
        return new BacktestMetrics(total, winning, losing,
                total == 0 ? null : BigDecimal.valueOf(winning).multiply(HUNDRED)
                        .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP),
                net,
                total == 0 ? null : divide(net, total),
                averageWin, averageLoss,
                averageWin == null || averageLoss == null ? null
                        : averageWin.divide(averageLoss.abs(), 2, RoundingMode.HALF_UP),
                winning == 0 || losing == 0 ? null : profits.divide(losses.abs(), 2, RoundingMode.HALF_UP),
                worstPercent, worstAmount, finalEquity,
                net.multiply(HUNDRED).divide(initialCapital, 2, RoundingMode.HALF_UP), costs,
                total == 0 ? null : BigDecimal.valueOf(days).divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP));
    }

    private static BigDecimal divide(BigDecimal amount, int count) {
        return amount.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
    }
}
