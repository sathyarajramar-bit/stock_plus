package com.stockpulse.portfolio.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Works out the position in one stock from its trades, by the weighted average cost method.
 *
 * <ul>
 *   <li>A purchase adds its amount and its charges to the cost of the shares held.</li>
 *   <li>A sale takes out the shares at the average cost at that moment. Its profit or loss is
 *       what was received (amount less charges) less that cost.</li>
 *   <li>Selling the whole position takes out the whole remaining cost, so that no rounding
 *       residue is left behind.</li>
 *   <li>Shares that are not held cannot be sold: short positions are not supported.</li>
 * </ul>
 *
 * <p>Trades are replayed in the order given: by trading day, and within a day in the order in
 * which they were entered.
 */
public final class PositionLedger {

    public static final int MONEY_SCALE = 2;
    public static final int COST_SCALE = 4;

    private PositionLedger() {
    }

    /**
     * @param price   per share
     * @param charges brokerage, taxes and fees of the trade as one amount; never negative
     */
    public record Trade(TransactionType type, LocalDate tradeDate, long quantity, BigDecimal price,
                        BigDecimal charges) {
    }

    /**
     * @param quantity       shares held now
     * @param averageCost    cost per share held, charges of the purchases included; zero when none are held
     * @param investedAmount cost of the shares held
     * @param realizedPnl    profit or loss of all sales so far, after charges
     * @param chargesPaid    charges of all trades
     */
    public record Position(long quantity, BigDecimal averageCost, BigDecimal investedAmount, BigDecimal realizedPnl,
                           BigDecimal chargesPaid) {

        public static final Position NONE = new Position(0, zero(COST_SCALE), zero(MONEY_SCALE), zero(MONEY_SCALE),
                zero(MONEY_SCALE));
    }

    /** A sale of more shares than were held on its day. */
    public static final class OversoldException extends RuntimeException {

        private final transient Trade sale;
        private final long held;

        public OversoldException(Trade sale, long held) {
            super("Sale of " + sale.quantity() + " on " + sale.tradeDate() + " exceeds the " + held + " held");
            this.sale = sale;
            this.held = held;
        }

        public Trade sale() {
            return sale;
        }

        /** Shares held just before the sale. */
        public long held() {
            return held;
        }
    }

    /**
     * @param tradesInOrder the trades of one stock, oldest first
     * @throws OversoldException when a sale exceeds what was held at that point
     */
    public static Position replay(List<Trade> tradesInOrder) {
        long quantity = 0;
        BigDecimal invested = zero(MONEY_SCALE);
        BigDecimal realized = zero(MONEY_SCALE);
        BigDecimal charges = zero(MONEY_SCALE);

        for (Trade trade : tradesInOrder) {
            BigDecimal amount = money(trade.price().multiply(BigDecimal.valueOf(trade.quantity())));
            BigDecimal tradeCharges = money(trade.charges());
            charges = charges.add(tradeCharges);
            if (trade.type() == TransactionType.BUY) {
                quantity += trade.quantity();
                invested = invested.add(amount).add(tradeCharges);
            } else {
                if (trade.quantity() > quantity) {
                    throw new OversoldException(trade, quantity);
                }
                BigDecimal costOfSold = trade.quantity() == quantity
                        ? invested
                        : money(averageCost(invested, quantity).multiply(BigDecimal.valueOf(trade.quantity())));
                quantity -= trade.quantity();
                invested = invested.subtract(costOfSold);
                realized = realized.add(amount).subtract(tradeCharges).subtract(costOfSold);
            }
        }
        return new Position(quantity, averageCost(invested, quantity), invested, realized, charges);
    }

    private static BigDecimal averageCost(BigDecimal invested, long quantity) {
        return quantity == 0
                ? zero(COST_SCALE)
                : invested.divide(BigDecimal.valueOf(quantity), COST_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero(int scale) {
        return BigDecimal.ZERO.setScale(scale);
    }
}
