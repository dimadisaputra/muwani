package com.muwani.app.data

import android.content.Context

/** Minimal manual DI. */
class AppContainer(context: Context) {
    val db: AppDatabase = AppDatabase.build(context)
    val settings = SettingsRepository(context)
    val backup = BackupManager(context, db, settings)
    val txns get() = db.txnDao()
    val categories get() = db.categoryDao()
}
