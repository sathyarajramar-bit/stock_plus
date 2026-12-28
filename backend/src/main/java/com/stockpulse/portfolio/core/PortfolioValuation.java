package com.stockpulse.portfolio.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Values the shares held at the latest stored closing prices.
 *
 * <p>A holding without a stored price cannot be valued. It is listed without a value, and the
 * totals then cover only the holdings that could be valued: {@link Totals#investedAmount} still
 * counts every holding, while the value and the unrealised profit or loss count the valued ones,
 * with {@link Totals#valuedInvestedAmount} as their cost.
 */
public final class PortfolioValuation {

    private static final int MONEY_SCALE = 2;
    private static final int PERCENT_SCALE = 2;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private PortfolioValuation() {
    }

    /**
     * @param key           identifies the holding for the caller
     * @param close         latest stored close; null when the stock has no price
     * @param previousClose close of the trading day before; null when there is none
     */
    public record Holding(Long key, long quantity, BigDecimal investedAmount, BigDecimal close,
                          BigDecimal previousClose) {
    }

    /**
     * @param marketValue          quantity × close; null, like the figures below, without a price
     * @param unrealizedPnl        market value less the cost of the shares held
     * @param unrealizedPnlPercent of the cost
     * @param dayChange            quantity × (close − previous close); null without a previous close
     * @param allocationPercent    share of the holding in the value of all valued holdings
     */
    public record Valued(Long key, BigDecimal marketValue, BigDecimal unrealizedPnl, BigDecimal unrealizedPnlPercent,
                         BigDecimal dayChange, BigDecimal allocationPercent) {
    }

    /**
     * @param investedAmount       cost of all shares held
     * @param valuedInvestedAmount cost of the holdings that have a price
     * @param marketValue          value of the holdings that have a price
     * @param unrealizedPnlPercent of valuedInvestedAmount; null when that is zero
     * @param dayChange            sum over the holdings that have a previous close
     * @param holdingsWithoutPrice holdings left out of the value
     */
    public record Totals(BigDecimal investedAmount, BigDecimal valuedInvestedAmount, BigDecimal marketValue,
                         BigDecimal unrealizedPnl, BigDecimal unrealizedPnlPercent, BigDecimal dayChange,
                         int holdingsWithoutPrice) {
    }

    public record Result(List<Valued> holdings, Totals totals) {
    }

    public static Result value(List<Holding> holdings) {
        BigDecimal invested = BigDecimal.ZERO.setScale(MONEY_SCALE);
        BigDecimal valuedInvested = invested;
        BigDecimal totalValue = invested;
        BigDecimal dayChange = invested;
        int withoutPrice = 0;
        for (Holding holding : holdings) {
            invested = invested.add(holding.investedAmount());
            if (holding.close() == null) {
                withoutPrice++;
                continue;
            }
            valuedInvested = valuedInvested.add(holding.investedAmount());
            totalValue = totalValue.add(marketValue(holding));
            if (holding.previousClose() != null) {
                dayChange = dayChange.add(dayChange(holding));
            }
        }

        List<Valued> valued = new ArrayList<>();
        for (Holding holding : holdings) {
            if (holding.close() == null) {
                valued.add(new Valued(holding.key(), null, null, null, null, null));
                continue;
            }
            BigDecimal value = marketValue(holding);
            BigDecimal pnl = value.subtract(holding.investedAmount());
            valued.add(new Valued(holding.key(), value, pnl, percent(pnl, holding.investedAmount()),
                    holding.previousClose() == null ? null : dayChange(holding), percent(value, totalValue)));
        }
        BigDecimal totalPnl = totalValue.subtract(valuedInvested);
        return new Result(List.copyOf(valued), new Totals(invested, valuedInvested, totalValue, totalPnl,
                percent(totalPnl, valuedInvested), dayChange, withoutPrice));
    }

    private static BigDecimal marketValue(Holding holding) {
        return holding.close().multiply(BigDecimal.valueOf(holding.quantity()))
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal dayChange(Holding holding) {
        return holding.close().subtract(holding.previousClose()).multiply(BigDecimal.valueOf(holding.quantity()))
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    /** Null when the base is zero: a percentage of nothing has no meaning. */
    private static BigDecimal percent(BigDecimal part, BigDecimal base) {
        return base.signum() == 0 ? null : part.multiply(HUNDRED).divide(base, PERCENT_SCALE, RoundingMode.HALF_UP);
    }
}
