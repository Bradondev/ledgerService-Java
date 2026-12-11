package com.Brandon.ledger_service.plaid;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenCipherTest {

    @Test
    void roundTripsAndUsesAFreshIvEachTime() {
        TokenCipher cipher = new TokenCipher("unit-test-key");

        String a = cipher.encrypt("access-sandbox-123");
        String b = cipher.encrypt("access-sandbox-123");

        assertThat(a).isNotEqualTo(b).doesNotContain("access-sandbox");
        assertThat(cipher.decrypt(a)).isEqualTo("access-sandbox-123");
    }

    @Test
    void wrongKeyCannotDecrypt() {
        String encrypted = new TokenCipher("key-one").encrypt("secret");

        assertThatThrownBy(() -> new TokenCipher("key-two").decrypt(encrypted))
                .isInstanceOf(IllegalStateException.class);
    }
}
