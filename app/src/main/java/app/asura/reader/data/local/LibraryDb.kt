package app.asura.reader.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class LibraryDb(context: Context) : SQLiteOpenHelper(context, NAME, null, VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        // WAL mode lets background downloads/progress writes run concurrently with UI queries
        // without blocking the main thread or stalling scroll reads.
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE series (
                id INTEGER PRIMARY KEY,
                slug TEXT NOT NULL,
                title TEXT NOT NULL,
                cover TEXT NOT NULL DEFAULT '',
                description TEXT NOT NULL DEFAULT '',
                status TEXT NOT NULL DEFAULT '',
                type TEXT NOT NULL DEFAULT '',
                author TEXT NOT NULL DEFAULT '',
                artist TEXT NOT NULL DEFAULT '',
                genres TEXT NOT NULL DEFAULT '',
                rating REAL NOT NULL DEFAULT 0,
                chapter_count INTEGER NOT NULL DEFAULT 0,
                followed INTEGER NOT NULL DEFAULT 0,
                added_at INTEGER NOT NULL DEFAULT 0,
                refreshed_at INTEGER NOT NULL DEFAULT 0,
                alt_titles TEXT NOT NULL DEFAULT '',
                popularity_rank INTEGER NOT NULL DEFAULT 0,
                bookmark_count INTEGER NOT NULL DEFAULT 0,
                banner TEXT NOT NULL DEFAULT '',
                auto_download INTEGER NOT NULL DEFAULT 0,
                reading_status TEXT NOT NULL DEFAULT 'reading'
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE chapters (
                series_id INTEGER NOT NULL,
                number REAL NOT NULL,
                chapter_id INTEGER NOT NULL DEFAULT 0,
                title TEXT,
                published_at TEXT,
                page_count INTEGER NOT NULL DEFAULT 0,
                is_premium INTEGER NOT NULL DEFAULT 0,
                state INTEGER NOT NULL DEFAULT 0,
                progress INTEGER NOT NULL DEFAULT 0,
                local_dir TEXT,
                pages_json TEXT,
                downloaded_at INTEGER,
                early_access_until TEXT,
                is_read INTEGER NOT NULL DEFAULT 0,
                read_at INTEGER,
                read_percent INTEGER NOT NULL DEFAULT 0,
                scroll_offset INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (series_id, number)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_chapters_state ON chapters(state)")
        db.execSQL("CREATE INDEX idx_chapters_series_read ON chapters(series_id, is_read, is_premium)")
        db.execSQL("CREATE INDEX idx_series_slug ON series(slug)")
        db.execSQL(
            """
            CREATE TABLE progress (
                series_id INTEGER PRIMARY KEY,
                chapter REAL NOT NULL,
                page INTEGER NOT NULL DEFAULT 0,
                percent INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        createV5Tables(db)
    }

    private fun createV5Tables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS notifications (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                kind TEXT NOT NULL,
                title TEXT NOT NULL,
                body TEXT NOT NULL,
                series_id INTEGER NOT NULL DEFAULT 0,
                series_slug TEXT NOT NULL DEFAULT '',
                chapter_number REAL,
                username TEXT NOT NULL DEFAULT '',
                is_read INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_notifications_created ON notifications(created_at DESC)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS search_history (
                query TEXT PRIMARY KEY,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE series ADD COLUMN alt_titles TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE series ADD COLUMN popularity_rank INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE series ADD COLUMN bookmark_count INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE chapters ADD COLUMN early_access_until TEXT")
            db.execSQL("ALTER TABLE chapters ADD COLUMN is_read INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE chapters ADD COLUMN read_at INTEGER")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE series ADD COLUMN banner TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE series ADD COLUMN auto_download INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE series ADD COLUMN reading_status TEXT NOT NULL DEFAULT 'reading'")
            db.execSQL("ALTER TABLE chapters ADD COLUMN read_percent INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE chapters ADD COLUMN scroll_offset INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE progress ADD COLUMN percent INTEGER NOT NULL DEFAULT 0")
            createV5Tables(db)
        }
        if (oldVersion < 6) {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_chapters_series_read ON chapters(series_id, is_read, is_premium)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_series_slug ON series(slug)")
        }
    }

    companion object {
        private const val NAME = "asura-library.db"
        private const val VERSION = 6
    }
}
