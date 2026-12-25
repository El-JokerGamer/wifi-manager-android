package com.abozein.wifimanager

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * حفظ بيانات دخول الراوتر مشفرة على الجهاز فقط.
 * ملحوظة: EncryptedSharedPreferences هي الطريقة الرسمية من جوجل،
 * ولو فشلت على جهاز قديم بنرجع لـ SharedPreferences عادية داخل
 * مساحة التطبيق الخاصة (لا تصل إليها التطبيقات الأخرى بدون روت).
 */
object SecurePrefs {
    private const val FILE = "secure_router_prefs"

    fun get(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            context.getSharedPreferences(FILE + "_fallback", Context.MODE_PRIVATE)
        }
    }
}
