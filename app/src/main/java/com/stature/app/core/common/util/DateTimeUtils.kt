package com.stature.app.core.common.util

import com.stature.app.core.common.clock.AppClock
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Utilitas terpusat untuk pemformatan tanggal Indonesia dan kalkulasi usia anak.
 */
object DateTimeUtils {

    private val IndonesianLocale = Locale.forLanguageTag("id-ID")
    private val IndonesianDateFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", IndonesianLocale)

    /**
     * Memformat tanggal ISO (`YYYY-MM-DD`) menjadi format Indonesia baku (`d MMMM yyyy`).
     * Mengembalikan string kosong jika `isoDate` kosong/blank, atau mengembalikan `isoDate` mentah jika gagal diurai.
     */
    fun formatIndonesianDate(isoDate: String): String {
        if (isoDate.isBlank()) return ""
        return try {
            val date = LocalDate.parse(isoDate)
            date.format(IndonesianDateFormatter)
        } catch (_: Exception) {
            isoDate
        }
    }

    /**
     * Mengkalkulasi teks usia anak berbasis tanggal lahir (`dobString`) dan [LocalDate] acuan.
     * Mengembalikan teks baku Indonesia (mis. "1 tahun 6 bulan", "2 tahun", "8 bulan").
     * Mengembalikan `null` jika `dobString` kosong, berada di masa depan, atau gagal diurai.
     */
    fun calculateAgeText(dobString: String, todayDate: LocalDate): String? {
        if (dobString.isBlank()) return null
        return try {
            val dob = LocalDate.parse(dobString.trim())
            if (dob.isAfter(todayDate)) return null

            val period = Period.between(dob, todayDate)
            val years = period.years
            val months = period.months

            when {
                years > 0 && months > 0 -> "$years tahun $months bulan"
                years > 0 -> "$years tahun"
                else -> "$months bulan"
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Mengkalkulasi teks usia anak berbasis tanggal lahir (`dobString`) dan [AppClock].
     */
    fun calculateAgeText(dobString: String, clock: AppClock): String? {
        val today = clock.now().atZone(ZoneId.systemDefault()).toLocalDate()
        return calculateAgeText(dobString, today)
    }
}
