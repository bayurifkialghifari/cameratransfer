package com.karuhundeveloper.cameratransfer.core

import android.content.Context
import com.karuhundeveloper.cameratransfer.codec.TransferProfile

/** Minimal SharedPreferences wrapper persisting only the selected optical profile. */
object Prefs {
    private const val FILE = "airgap_prefs"
    private const val KEY_PROFILE = "profile_id"

    fun loadProfile(context: Context): TransferProfile {
        val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val id = sp.getInt(KEY_PROFILE, TransferProfile.BALANCED.id)
        return TransferProfile.fromId(id)
    }

    fun saveProfile(context: Context, profile: TransferProfile) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_PROFILE, profile.id)
            .apply()
    }
}
