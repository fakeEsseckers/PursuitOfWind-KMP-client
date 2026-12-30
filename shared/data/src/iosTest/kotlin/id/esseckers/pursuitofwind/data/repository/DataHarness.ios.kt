package id.esseckers.pursuitofwind.data.repository

import androidx.room3.Room
import androidx.room3.RoomDatabase
import id.esseckers.pursuitofwind.data.internal.local.PursuitOfWindDatabase
import platform.Foundation.NSTemporaryDirectory

internal actual fun inMemoryDatabaseBuilder(): RoomDatabase.Builder<PursuitOfWindDatabase> =
    Room.inMemoryDatabaseBuilder<PursuitOfWindDatabase>()

internal actual fun temporaryFilePath(name: String): String = NSTemporaryDirectory() + name
