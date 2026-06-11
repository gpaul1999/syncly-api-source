package com.syncly.synclyapisource.shop.service;

import com.syncly.synclyapisource.shop.service.impl.TokenEncryptionServiceImpl;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class TokenEncryptionServiceImplTest {

    private static final String VALID_KEY = "12345678901234567890123456789012"; // 32 chars

    private final TokenEncryptionService service = new TokenEncryptionServiceImpl(VALID_KEY);

    // ── encrypt / decrypt roundtrip ───────────────────────────────────────────

    @Test
    void encryptThenDecrypt_returnsOriginalPlaintext() {
        String original = "shopee-access-token-abc123";
        String ciphertext = service.encrypt(original);
        assertThat(service.decrypt(ciphertext)).isEqualTo(original);
    }

    @Test
    void encryptThenDecrypt_withEmptyString_roundtrips() {
        String ciphertext = service.encrypt("");
        assertThat(service.decrypt(ciphertext)).isEmpty();
    }

    @Test
    void encryptThenDecrypt_withUnicodeContent_roundtrips() {
        String original = "tên sản phẩm 日本語 emoji 🎉";
        assertThat(service.decrypt(service.encrypt(original))).isEqualTo(original);
    }

    // ── ciphertext uniqueness ─────────────────────────────────────────────────

    @Test
    void encrypt_calledTwice_producesDifferentCiphertexts() {
        // Each call uses a fresh random IV — ciphertexts must differ
        String plaintext = "same-token";
        String ct1 = service.encrypt(plaintext);
        String ct2 = service.encrypt(plaintext);
        assertThat(ct1).isNotEqualTo(ct2);
    }

    // ── constructor validation ────────────────────────────────────────────────

    @Test
    void constructor_withKeyTooShort_throwsIllegalArgument() {
        assertThatThrownBy(() -> new TokenEncryptionServiceImpl("short"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("32");
    }

    @Test
    void constructor_withKeyTooLong_throwsIllegalArgument() {
        String longKey = "a".repeat(33);
        assertThatThrownBy(() -> new TokenEncryptionServiceImpl(longKey))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ── tampered ciphertext ───────────────────────────────────────────────────

    @Test
    void decrypt_withTamperedCiphertext_throwsRuntimeException() {
        String ciphertext = service.encrypt("real-token");
        // Flip a character in the encrypted part (after the ':')
        int colon = ciphertext.indexOf(':');
        String tampered = ciphertext.substring(0, colon + 1) + "X" + ciphertext.substring(colon + 2);

        assertThatThrownBy(() -> service.decrypt(tampered))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void decrypt_withMissingIv_throwsRuntimeException() {
        assertThatThrownBy(() -> service.decrypt("not-valid-ciphertext"))
                .isInstanceOf(RuntimeException.class);
    }
}
