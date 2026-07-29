package com.texasdex.wtmdappthatdoesntsuck.util

import android.util.Base64
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object CryptoUtils {
    private const val ALGORITHM = "AES/CBC/PKCS5Padding"

    private fun generateKey(password: String): SecretKeySpec {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = password.toByteArray(Charsets.UTF_8)
        val key = digest.digest(bytes)
        return SecretKeySpec(key, "AES")
    }

    fun encrypt(data: String, password: String): String {
        val keySpec = generateKey(password)
        val cipher = Cipher.getInstance(ALGORITHM)
        // For simplicity and since it's a backup of liked songs, we use a fixed IV derived from the key
        // In a more secure scenario, we'd use a random IV and prepend it to the ciphertext.
        val iv = keySpec.encoded.sliceArray(0 until 16)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, IvParameterSpec(iv))
        val encrypted = cipher.doFinal(data.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(encrypted, Base64.DEFAULT)
    }

    fun decrypt(encryptedData: String, password: String): String {
        val keySpec = generateKey(password)
        val cipher = Cipher.getInstance(ALGORITHM)
        val iv = keySpec.encoded.sliceArray(0 until 16)
        cipher.init(Cipher.DECRYPT_MODE, keySpec, IvParameterSpec(iv))
        val decoded = Base64.decode(encryptedData, Base64.DEFAULT)
        val decrypted = cipher.doFinal(decoded)
        return String(decrypted, Charsets.UTF_8)
    }
}
