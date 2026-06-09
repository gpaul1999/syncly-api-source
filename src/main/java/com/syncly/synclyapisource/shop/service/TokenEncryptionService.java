package com.syncly.synclyapisource.shop.service;

public interface TokenEncryptionService {

    String encrypt(String plaintext);

    String decrypt(String ciphertext);
}
