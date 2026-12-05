package pl.wishka.scraping.extract;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PriceParserTest {

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "1399|1399.00",
                "1099.00|1099.00",
                "149.99|149.99",
                "1 299,00 zł|1299.00",
                "1 299,00 zł|1299.00",
                "3 615,10zł|3615.10",
                "1,299.00|1299.00",
                "1.299,00|1299.00",
                "1.299|1299.00",
                "1,5|1.50",
                "Cena: 39,99 zł|39.99",
                "PLN 1,234.5|1234.50",
                "1 234 567,89|1234567.89",
                "0|0.00",
                "369.|369.00"
            })
    void parsesShopPrices(String text, String expected) {
        assertThat(PriceParser.parse(text)).contains(new BigDecimal(expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "brak", "zł", "9999999999,00"})
    void rejectsWhatIsNotAPrice(String text) {
        assertThat(PriceParser.parse(text)).isEmpty();
    }

    @Test
    void recognisesCurrencies() {
        assertThat(PriceParser.currencyIn("819,00zł")).isEqualTo("PLN");
        assertThat(PriceParser.currencyIn("19,99 €")).isEqualTo("EUR");
        assertThat(PriceParser.currencyIn("$5")).isEqualTo("USD");
        assertThat(PriceParser.currencyIn("123")).isNull();
    }
}
