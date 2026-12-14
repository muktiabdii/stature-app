package com.stature.app.data.session

import android.content.Context
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Menyimpan dan membaca access token secara aman menggunakan Android Keystore.
 *
 * **Mekanisme penyimpanan:**
 * Token dienkripsi dengan AES/GCM/NoPadding sebelum disimpan. Ciphertext dan IV
 * disimpan sebagai Base64 di SharedPreferences. Plaintext token tidak pernah
 * menyentuh persistent storage.
 *
 * **Mengapa SharedPreferences (bukan DataStore):**
 * [com.stature.app.data.remote.interceptor.TokenProvider.getToken] dipanggil
 * secara synchronous oleh OkHttp interceptor. DataStore hanya menyediakan
 * suspend API sehingga tidak kompatibel tanpa runBlocking. SharedPreferences
 * memberikan synchronous read; keamanan token dijamin oleh enkripsi, bukan
 * oleh mekanisme akses.
 *
 * **Backup:**
 * File SharedPreferences ini dikecualikan dari backup (backup_rules.xml dan
 * data_extraction_rules.xml). Memulihkan ciphertext tanpa Keystore yang sesuai
 * akan menghasilkan dekripsi yang gagal dan token dianggap tidak ada.
 */
@Singleton
class SecureTokenStorage @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * Menyimpan [token] dalam bentuk terenkripsi.
     *
     * IV dan ciphertext ditulis dalam satu transaksi SharedPreferences Editor
     * (single `.apply()`) sehingga keduanya selalu konsisten di storage.
     * Penulisan ke disk bersifat asynchronous via `.apply()` — token tidak
     * terjamin flush ke disk sebelum fungsi kembali, tetapi keduanya
     * selalu hadir atau tidak hadir bersama-sama.
     *
     * @throws Exception jika operasi Keystore gagal (misalnya perangkat tidak
     *   mendukung AndroidKeyStore). Dalam kondisi ini tidak ada data yang
     *   ditulis ke storage karena exception terjadi sebelum Editor di-commit.
     */
    fun saveToken(token: String) {
        val (iv, ciphertext) = KeystoreTokenEncryption.encrypt(token.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .putString(KEY_CIPHERTEXT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .apply()
    }

    /**
     * Membaca dan mendekripsi token yang tersimpan.
     *
     * Mengembalikan null jika:
     * - Belum ada token yang disimpan.
     * - Encryption key tidak ada atau telah diinvalidasi (factory reset, dll).
     * - Data ciphertext korup atau GCM authentication tag tidak valid.
     *
     * Token tidak dilog dalam kondisi apapun.
     */
    fun readToken(): String? {
        val ivBase64 = prefs.getString(KEY_IV, null) ?: return null
        val ciphertextBase64 = prefs.getString(KEY_CIPHERTEXT, null) ?: return null

        return try {
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
            val plaintext = KeystoreTokenEncryption.decrypt(iv, ciphertext) ?: run {
                // Dekripsi gagal — token tidak dapat dipulihkan. Hapus data yang
                // tidak dapat digunakan agar tidak mencoba berulang kali.
                clearToken()
                return null
            }
            String(plaintext, Charsets.UTF_8)
        } catch (_: Exception) {
            clearToken()
            null
        }
    }

    /**
     * Menghapus token dari storage. Keystore key dipertahankan sehingga operasi
     * simpan berikutnya (setelah login ulang) tetap menggunakan key yang sama.
     */
    fun clearToken() {
        prefs.edit()
            .remove(KEY_IV)
            .remove(KEY_CIPHERTEXT)
            .apply()
    }

    /**
     * Menyimpan [expiresAt] (ISO 8601 UTC) dalam bentuk terenkripsi.
     *
     * Disimpan terpisah dari token agar dapat dibaca secara independen
     * untuk pemeriksaan validitas sesi (domain-rules.md §1).
     *
     * @throws Exception jika operasi Keystore gagal
     */
    fun saveExpiresAt(expiresAt: String) {
        val (iv, ciphertext) = KeystoreTokenEncryption.encrypt(expiresAt.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(KEY_EXPIRES_AT_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .putString(KEY_EXPIRES_AT_CT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .apply()
    }

    /**
     * Membaca dan mendekripsi expires_at yang tersimpan.
     * Mengembalikan null jika belum ada atau tidak dapat didekripsi.
     */
    fun readExpiresAt(): String? {
        val ivBase64 = prefs.getString(KEY_EXPIRES_AT_IV, null) ?: return null
        val ciphertextBase64 = prefs.getString(KEY_EXPIRES_AT_CT, null) ?: return null
        return try {
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
            val plaintext = KeystoreTokenEncryption.decrypt(iv, ciphertext) ?: run {
                clearExpiresAt()
                return null
            }
            String(plaintext, Charsets.UTF_8)
        } catch (_: Exception) {
            clearExpiresAt()
            null
        }
    }

    /** Menghapus expires_at dari storage. */
    fun clearExpiresAt() {
        prefs.edit()
            .remove(KEY_EXPIRES_AT_IV)
            .remove(KEY_EXPIRES_AT_CT)
            .apply()
    }

    /**
     * Menghapus semua data sesi (token dan expires_at) sekaligus.
     * Dipanggil saat logout atau saat sesi harus dihapus sepenuhnya.
     */
    fun clearAll() {
        prefs.edit()
            .remove(KEY_IV)
            .remove(KEY_CIPHERTEXT)
            .remove(KEY_EXPIRES_AT_IV)
            .remove(KEY_EXPIRES_AT_CT)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "stature_secure_token"
        private const val KEY_IV = "token_iv"
        private const val KEY_CIPHERTEXT = "token_ct"
        private const val KEY_EXPIRES_AT_IV = "expires_at_iv"
        private const val KEY_EXPIRES_AT_CT = "expires_at_ct"
    }
}
