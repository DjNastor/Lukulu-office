package com.example

import android.app.Application
import com.example.data.LukuluDatabase
import com.example.data.LukuluRepository

class LukuluApplication : Application() {
    val database: LukuluDatabase by lazy { LukuluDatabase.getInstance(this) }
    val repository: LukuluRepository by lazy { LukuluRepository(this, database) }
}
