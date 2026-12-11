package com.Brandon.ledger_service.plaid;

import com.Brandon.ledger_service.account.AccountSubtype;
import com.Brandon.ledger_service.account.AccountType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class PlaidAccountMapperTest {

    @Test
    void mapsPlaidTypes() {
        assertThat(PlaidAccountMapper.subtype("depository", "checking")).isEqualTo(AccountSubtype.CHECKING);
        assertThat(PlaidAccountMapper.subtype("depository", "money market")).isEqualTo(AccountSubtype.SAVINGS);
        assertThat(PlaidAccountMapper.subtype("credit", "credit card")).isEqualTo(AccountSubtype.CREDIT_CARD);
        assertThat(PlaidAccountMapper.subtype("loan", "mortgage")).isEqualTo(AccountSubtype.MORTGAGE);
        assertThat(PlaidAccountMapper.subtype("loan", "student")).isEqualTo(AccountSubtype.LOAN);
        assertThat(PlaidAccountMapper.subtype("investment", "401k")).isEqualTo(AccountSubtype.RETIREMENT);
        assertThat(PlaidAccountMapper.subtype("investment", "brokerage")).isEqualTo(AccountSubtype.INVESTMENT);
        assertThat(PlaidAccountMapper.subtype(null, null)).isEqualTo(AccountSubtype.OTHER);
    }

    @Test
    void liabilitiesOwedBecomeNegativeBalances() {
        assertThat(PlaidAccountMapper.ledgerBalance(AccountType.LIABILITY, new BigDecimal("410.00")))
                .isEqualByComparingTo("-410.00");
        assertThat(PlaidAccountMapper.ledgerBalance(AccountType.ASSET, new BigDecimal("1250.55")))
                .isEqualByComparingTo("1250.55");
    }
}
