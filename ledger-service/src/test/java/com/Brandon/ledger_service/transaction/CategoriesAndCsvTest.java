package com.Brandon.ledger_service.transaction;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CategoriesAndCsvTest {

    @Test
    void normalizesCategories() {
        assertThat(Categories.normalize("food_and_drink")).isEqualTo("FOOD_AND_DRINK");
        assertThat(Categories.normalize("TRANSFER_OUT")).isEqualTo("TRANSFER");
        assertThat(Categories.normalize("something-else")).isEqualTo("OTHER");
        assertThat(Categories.normalize(null)).isEqualTo("OTHER");
    }

    @Test
    void csvCellsAreQuotedAndFormulaSafe() {
        assertThat(TransactionController.csvCell("plain")).isEqualTo("plain");
        assertThat(TransactionController.csvCell("a,b")).isEqualTo("\"a,b\"");
        assertThat(TransactionController.csvCell("say \"hi\", ok")).isEqualTo("\"say \"\"hi\"\", ok\"");
        assertThat(TransactionController.csvCell("=HYPERLINK(1)")).isEqualTo("'=HYPERLINK(1)");
        assertThat(TransactionController.csvCell(null)).isEmpty();
    }
}
