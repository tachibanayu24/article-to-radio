package com.tachibanayu24.articletoradio.data

import androidx.room.Database
import androidx.room.RoomDatabase
import com.tachibanayu24.articletoradio.data.dao.ArticleDao
import com.tachibanayu24.articletoradio.data.entity.Article

@Database(
    entities = [Article::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun articleDao(): ArticleDao
}
