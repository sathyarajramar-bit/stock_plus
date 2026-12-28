package com.stockpulse.stock.repository;

import com.stockpulse.common.market.Exchange;
import com.stockpulse.stock.entity.Stock;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockRepository extends JpaRepository<Stock, Long> {

    /** @param symbol must already be normalised with {@link Stock#normalizeSymbol} */
    Optional<Stock> findByExchangeAndSymbol(Exchange exchange, String symbol);

    List<Stock> findByExchange(Exchange exchange);

    List<Stock> findByExchangeAndActiveTrueOrderBySymbol(Exchange exchange);

    /**
     * Active stocks whose symbol or name matches.
     *
     * @param pattern lower-case LIKE pattern; "%" matches everything
     * @param sector  exact sector, or an empty string for all sectors
     */
    @Query("""
            select s from Stock s
            where s.active = true and s.exchange = :exchange
              and (lower(s.symbol) like :pattern escape '\\' or lower(s.name) like :pattern escape '\\')
              and (:sector = '' or s.sector = :sector)
            """)
    Page<Stock> search(@Param("exchange") Exchange exchange, @Param("pattern") String pattern,
                       @Param("sector") String sector, Pageable pageable);

    @Query("select distinct s.sector from Stock s where s.active = true and s.exchange = :exchange "
            + "and s.sector is not null order by s.sector")
    List<String> findSectors(@Param("exchange") Exchange exchange);
}
