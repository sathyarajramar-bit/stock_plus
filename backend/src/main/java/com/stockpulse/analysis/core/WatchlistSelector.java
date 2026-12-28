package com.stockpulse.analysis.core;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Decides which stocks go on a strategy's research watchlist of a day.
 *
 * <p>A stock qualifies when it meets the strategy's conditions and, if the
 * strategy asks for a lowest score, has a score of at least that. Qualifying
 * stocks are ordered by score, highest first (stocks without a score last, then
 * by symbol), and the first {@code maxStocks} of them make the list.
 */
public final class WatchlistSelector {

    private WatchlistSelector() {
    }

    /**
     * @param conditionsMet whether the stock meets the strategy's conditions (true when it has none)
     * @param score         the stock's score of the day; null when it has none
     */
    public record Candidate(String symbol, boolean conditionsMet, BigDecimal score) {
    }

    /**
     * @param scoreMet whether the score requirement is met (true when the strategy has none)
     * @param rank     position on the watchlist, from 1; null when not selected
     */
    public record Selection(String symbol, boolean scoreMet, boolean selected, Integer rank) {
    }

    /**
     * @param minScore  the lowest score a stock must have; null for no requirement
     * @param maxStocks how many stocks the watchlist holds at most
     * @return one selection per candidate, in the order of the candidates
     */
    public static List<Selection> select(List<Candidate> candidates, Integer minScore, int maxStocks) {
        if (maxStocks < 1) {
            throw new IllegalArgumentException("A watchlist holds at least one stock");
        }
        BigDecimal lowest = minScore == null ? null : BigDecimal.valueOf(minScore);
        Map<String, Boolean> scoreMet = new HashMap<>();
        List<Candidate> qualifying = new ArrayList<>();
        for (Candidate candidate : candidates) {
            boolean met = lowest == null || (candidate.score() != null && candidate.score().compareTo(lowest) >= 0);
            if (scoreMet.put(candidate.symbol(), met) != null) {
                throw new IllegalArgumentException("Stock listed twice: " + candidate.symbol());
            }
            if (met && candidate.conditionsMet()) {
                qualifying.add(candidate);
            }
        }
        qualifying.sort(Comparator
                .comparing(Candidate::score, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Candidate::symbol));
        Map<String, Integer> ranks = new HashMap<>();
        for (int i = 0; i < Math.min(maxStocks, qualifying.size()); i++) {
            ranks.put(qualifying.get(i).symbol(), i + 1);
        }
        return candidates.stream()
                .map(candidate -> new Selection(candidate.symbol(), scoreMet.get(candidate.symbol()),
                        ranks.containsKey(candidate.symbol()), ranks.get(candidate.symbol())))
                .toList();
    }
}
