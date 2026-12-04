package com.example.menutienich

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("cfg", Context.MODE_PRIVATE)

    var messages: String
        get() = sp.getString("messages", "") ?: ""
        set(v) = sp.edit().putString("messages", v).apply()

    var minSec: Int
        get() = sp.getInt("minSec", 9)
        set(v) = sp.edit().putInt("minSec", v).apply()

    var maxSec: Int
        get() = sp.getInt("maxSec", 15)
        set(v) = sp.edit().putInt("maxSec", v).apply()

    var banned: String
        get() = sp.getString("banned", "") ?: ""
        set(v) = sp.edit().putString("banned", v).apply()

    var reminderMin: Int
        get() = sp.getInt("reminderMin", 3)
        set(v) = sp.edit().putInt("reminderMin", v).apply()
}
