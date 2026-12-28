package com.stockpulse.dashboard.core;

import com.stockpulse.stock.core.QuoteCalculator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * How the tracked stocks moved on one trading day: how many rose and fell, the
 * largest moves, the most traded, and each sector's average move.
 *
 * <p>It describes the stocks it is given, not the market as a whole: it is not an index.
 */
public record MarketOverview(Breadth breadth, List<Mover> gainers, List<Mover> losers, List<Mover> mostActive,
                             List<SectorMove> sectors) {

    /** Sector name for stocks that have none. */
    public static final String NO_SECTOR = "Other";

    /**
     * A stock's candle of the day and the close of the trading day before.
     *
     * @param previousClose null when the stock has no earlier candle
     */
    public record StockDay(String symbol, String name, String sector, BigDecimal close, BigDecimal previousClose,
                           long volume) {
    }

    /** @param withoutChange stocks without an earlier candle to compare with */
    public record Breadth(int advancing, int declining, int unchanged, int withoutChange) {
    }

    /** @param change null, like changePercent, when there is no previous close */
    public record Mover(String symbol, String name, String sector, BigDecimal close, BigDecimal change,
                        BigDecimal changePercent, long volume) {
    }

    /**
     * @param stocks               stocks of the sector that have a change
     * @param averageChangePercent the plain average of their changes in percent, two decimals
     */
    public record SectorMove(String sector, int stocks, int advancing, int declining,
                             BigDecimal averageChangePercent) {
    }

    /**
     * @param limit how many gainers, losers and most traded stocks to list
     */
    public static MarketOverview of(List<StockDay> days, int limit) {
        List<Mover> movers = days.stream()
                .map(day -> new Mover(day.symbol(), day.name(), day.sector(), day.close(),
                        QuoteCalculator.change(day.close(), day.previousClose()),
                        QuoteCalculator.changePercent(day.close(), day.previousClose()), day.volume()))
                .toList();
        List<Mover> changed = movers.stream().filter(mover -> mover.changePercent() != null).toList();

        int advancing = (int) changed.stream().filter(mover -> mover.change().signum() > 0).count();
        int declining = (int) changed.stream().filter(mover -> mover.change().signum() < 0).count();
        Breadth breadth = new Breadth(advancing, declining, changed.size() - advancing - declining,
                movers.size() - changed.size());

        Comparator<Mover> bySymbol = Comparator.comparing(Mover::symbol);
        List<Mover> gainers = changed.stream().filter(mover -> mover.change().signum() > 0)
                .sorted(Comparator.comparing(Mover::changePercent).reversed().thenComparing(bySymbol))
                .limit(limit).toList();
        List<Mover> losers = changed.stream().filter(mover -> mover.change().signum() < 0)
                .sorted(Comparator.comparing(Mover::changePercent).thenComparing(bySymbol))
                .limit(limit).toList();
        List<Mover> mostActive = movers.stream().filter(mover -> mover.volume() > 0)
                .sorted(Comparator.comparingLong(Mover::volume).reversed().thenComparing(bySymbol))
                .limit(limit).toList();
        return new MarketOverview(breadth, gainers, losers, mostActive, sectors(changed));
    }

    /** Highest average first; sectors with the same average by name. */
    private static List<SectorMove> sectors(List<Mover> changed) {
        Map<String, List<Mover>> bySector = new TreeMap<>();
        for (Mover mover : changed) {
            String sector = mover.sector() == null || mover.sector().isBlank() ? NO_SECTOR : mover.sector();
            bySector.computeIfAbsent(sector, name -> new ArrayList<>()).add(mover);
        }
        List<SectorMove> moves = new ArrayList<>();
        bySector.forEach((sector, members) -> {
            BigDecimal sum = members.stream().map(Mover::changePercent).reduce(BigDecimal.ZERO, BigDecimal::add);
            moves.add(new SectorMove(sector, members.size(),
                    (int) members.stream().filter(mover -> mover.change().signum() > 0).count(),
                    (int) members.stream().filter(mover -> mover.change().signum() < 0).count(),
                    sum.divide(BigDecimal.valueOf(members.size()), 2, RoundingMode.HALF_UP)));
        });
        moves.sort(Comparator.comparing(SectorMove::averageChangePercent).reversed()
                .thenComparing(SectorMove::sector));
        return List.copyOf(moves);
    }
}
