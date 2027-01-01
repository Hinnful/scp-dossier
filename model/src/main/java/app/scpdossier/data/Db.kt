package app.scpdossier.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** One catalog entry. Lists are joined with '|'. */
@Entity(tableName = "article")
data class ArticleRow(
    @PrimaryKey val id: String,
    val title: String,
    val tale: Boolean,
    val tags: String,
    val created: String,
    val updated: String,
    val stars: Double,
    val votes: Int,
    val hidden: Boolean,
)

/** What the reader did with an article. Survives catalog updates. */
@Entity(tableName = "state")
data class StateRow(
    @PrimaryKey val id: String,
    val read: Boolean = false,
    val bookmarkedAt: Long? = null,
    val position: String? = null,
    val siteStyle: Boolean = false,
    /** Title for bookmarked pages that are not in the catalog. */
    val title: String? = null,
    /** Last time the place in the text was saved; null when never started or removed from the unfinished list. */
    val openedAt: Long? = null,
    /** How far the article is read, 0..100. */
    val percent: Int? = null,
    /** Set for articles saved by "Скачать в дорогу". */
    val downloadedAt: Long? = null,
    /** Last time the article was opened, for the history. */
    val seenAt: Long? = null,
)

/** A downloaded file: page source, picture, stylesheet or script. */
@Entity(tableName = "blob")
data class BlobRow(@PrimaryKey val key: String, val mime: String, val savedAt: Long, val stamp: String?)

/** Which downloaded files a page needs, so that clearing the cache keeps bookmarks and downloads whole. */
@Entity(tableName = "page_blob", primaryKeys = ["page", "key"])
data class PageBlobRow(val page: String, val key: String)

@androidx.room.Dao
interface Dao {
    @Query("SELECT * FROM article") suspend fun articles(): List<ArticleRow>
    @Query("DELETE FROM article") suspend fun clearArticles()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(rows: List<ArticleRow>)
    @Transaction suspend fun replaceCatalog(rows: List<ArticleRow>) {
        clearArticles(); rows.chunked(500).forEach { insert(it) }
    }

    @Query("SELECT * FROM state") fun states(): Flow<List<StateRow>>
    @Query("SELECT * FROM state WHERE id = :id") suspend fun state(id: String): StateRow?
    @Query("SELECT * FROM state") suspend fun allStates(): List<StateRow>
    @Transaction suspend fun merge(rows: List<StateRow>) { for (r in rows) put(Backup.merge(state(r.id), r)) }
    @Query("SELECT id FROM state WHERE bookmarkedAt IS NOT NULL") suspend fun bookmarks(): List<String>
    @Upsert suspend fun put(s: StateRow)
    @Transaction suspend fun edit(id: String, f: (StateRow) -> StateRow) { put(f(state(id) ?: StateRow(id))) }

    @Query("SELECT * FROM blob WHERE `key` = :key") suspend fun blob(key: String): BlobRow?
    @Upsert suspend fun put(b: BlobRow)
    @Upsert suspend fun put(p: PageBlobRow)
    @Query("SELECT DISTINCT page FROM page_blob WHERE `key` = 'ready:' || page") suspend fun readyPages(): List<String>
    @Query("DELETE FROM page_blob WHERE page = :page") suspend fun forgetPage(page: String)
    @Query("SELECT `key` FROM page_blob JOIN state ON state.id = page WHERE bookmarkedAt IS NOT NULL OR downloadedAt IS NOT NULL")
    suspend fun keptKeys(): List<String>
    @Query("DELETE FROM page_blob WHERE page NOT IN (SELECT id FROM state WHERE bookmarkedAt IS NOT NULL OR downloadedAt IS NOT NULL)")
    suspend fun forgetPages()
    @Query("SELECT `key` FROM blob") suspend fun blobKeys(): List<String>
    @Query("DELETE FROM blob WHERE `key` = :key") suspend fun deleteBlob(key: String)
}

@Database(entities = [ArticleRow::class, StateRow::class, BlobRow::class, PageBlobRow::class], version = 3, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun dao(): Dao
    companion object {
        fun open(c: Context) = Room.databaseBuilder(c, Db::class.java, "scp.db").addMigrations(ToV2, ToV3).build()

        private object ToV3 : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE state ADD COLUMN seenAt INTEGER")
                db.execSQL("UPDATE state SET seenAt = openedAt")
            }
        }

        private object ToV2 : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (c in listOf("openedAt", "percent", "downloadedAt")) db.execSQL("ALTER TABLE state ADD COLUMN $c INTEGER")
                // Started articles of 1.0 go to the unfinished list; {"y":0 is the top of the page.
                db.execSQL("UPDATE state SET openedAt = ${System.currentTimeMillis()} WHERE read = 0 AND position IS NOT NULL AND position NOT LIKE '{\"y\":0,%'")
            }
        }
    }
}
