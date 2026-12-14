package com.stature.app.data.session

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Mengelola AES/GCM encryption key di Android Keystore.
 *
 * Key bersifat non-exportable: Android Keystore tidak pernah mengeluarkan
 * raw key material ke proses aplikasi. Enkripsi dan dekripsi dilakukan
 * di dalam hardware security module (atau TEE) jika tersedia.
 *
 * Spesifikasi:
 * - Algoritma : AES/GCM/NoPadding
 * - Key size  : 256 bit
 * - IV        : 12 byte, dibuat baru untuk setiap enkripsi (GCM standard)
 * - Auth tag  : 128 bit (default GCM)
 *
 * IV yang unik per operasi enkripsi memastikan semantic security: dua enkripsi
 * plaintext yang sama menghasilkan ciphertext yang berbeda.
 */
internal object KeystoreTokenEncryption {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "stature_token_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH = 128

    /** Mendapatkan key yang sudah ada atau membuat key baru jika belum ada. */
    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        keyStore.getKey(KEY_ALIAS, null)?.let { return it as SecretKey }

        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            .apply { init(spec) }
            .generateKey()
    }

    /**
     * Mengenkripsi [plaintext] dan mengembalikan pasangan (IV, ciphertext).
     * IV harus disimpan berdampingan dengan ciphertext untuk dekripsi.
     *
     * @throws Exception jika operasi Keystore gagal
     */
    fun encrypt(plaintext: ByteArray): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        }
        val ciphertext = cipher.doFinal(plaintext)
        return cipher.iv to ciphertext
    }

    /**
     * Mendekripsi [ciphertext] menggunakan [iv] yang disimpan saat enkripsi.
     *
     * Mengembalikan null jika key tidak ada di Keystore (misalnya setelah
     * factory reset atau key invalidation) atau jika GCM authentication tag
     * gagal diverifikasi (data korup atau dimodifikasi).
     */
    fun decrypt(iv: ByteArray, ciphertext: ByteArray): ByteArray? {
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val key = keyStore.getKey(KEY_ALIAS, null) as? SecretKey ?: return null

            Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH, iv))
            }.doFinal(ciphertext)
        } catch (_: Exception) {
            // Key invalidation, auth tag mismatch, atau data korup —
            // kembalikan null agar caller dapat menghapus token yang tidak dapat didekripsi.
            null
        }
    }

    /**
     * Menghapus key dari Keystore. Setelah dipanggil, semua data yang dienkripsi
     * dengan key ini tidak dapat didekripsi lagi.
     */
    fun deleteKey() {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) {
            keyStore.deleteEntry(KEY_ALIAS)
        }
    }
}
