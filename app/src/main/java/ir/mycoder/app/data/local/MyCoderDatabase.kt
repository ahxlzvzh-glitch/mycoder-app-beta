package ir.mycoder.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class, MessageEntity::class, FileEntity::class,
        MemoryEntity::class, PrefEntity::class, ArchiveEntity::class, DebugEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class MyCoderDatabase : RoomDatabase() {
    abstract fun projects(): ProjectDao
    abstract fun messages(): MessageDao
    abstract fun files(): FileDao
    abstract fun memories(): MemoryDao
    abstract fun prefs(): PrefDao
    abstract fun archives(): ArchiveDao
    abstract fun debug(): DebugDao

    companion object {
        fun open(context: Context): MyCoderDatabase =
            Room.databaseBuilder(context.applicationContext, MyCoderDatabase::class.java, "mycoder.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
