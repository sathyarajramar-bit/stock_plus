package com.stockpulse.marketdata.provider.bhavcopy;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of the provider that reads end-of-day files ("bhavcopy") from a directory.
 *
 * @param directory  where the files are; empty when the provider is not used
 * @param symbols    the stocks to track; empty for every stock of the series in the newest file
 * @param series     the exchange series to read, "EQ" for ordinary equity
 * @param dateFormat how the date column is written
 * @param cacheDays  how many parsed files are kept in memory
 * @param columns    the header of each column that is read
 */
@Validated
@ConfigurationProperties("stockpulse.market-data.bhavcopy")
public record BhavcopyProperties(
        @DefaultValue("") String directory,
        @DefaultValue List<String> symbols,
        @DefaultValue("EQ") @NotBlank String series,
        @DefaultValue("yyyy-MM-dd") @NotBlank String dateFormat,
        @DefaultValue("1000") @Min(1) @Max(5000) int cacheDays,
        @DefaultValue @NotNull @Valid Columns columns) {

    /**
     * The defaults are the header names of the exchanges' common end-of-day format (UDiFF).
     * A file with other headers is read by naming them here.
     */
    public record Columns(
            @DefaultValue("TradDt") @NotBlank String date,
            @DefaultValue("TckrSymb") @NotBlank String symbol,
            @DefaultValue("SctySrs") @NotBlank String series,
            @DefaultValue("FinInstrmNm") @NotBlank String name,
            @DefaultValue("ISIN") @NotBlank String isin,
            @DefaultValue("OpnPric") @NotBlank String open,
            @DefaultValue("HghPric") @NotBlank String high,
            @DefaultValue("LwPric") @NotBlank String low,
            @DefaultValue("ClsPric") @NotBlank String close,
            @DefaultValue("TtlTradgVol") @NotBlank String volume) {
    }
}
