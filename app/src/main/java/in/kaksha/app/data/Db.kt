package `in`.kaksha.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Everything stays in this on-device database. Nothing here is ever sent to the cloud. */
class Db(context: Context) : SQLiteOpenHelper(context, "kaksha.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE topics(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, source TEXT,
               lang TEXT, pack TEXT, created INTEGER, engine TEXT, best_score INTEGER)"""
        )
        db.execSQL(
            """CREATE TABLE cards(id INTEGER PRIMARY KEY AUTOINCREMENT, topic_id INTEGER, front TEXT,
               back TEXT, ease REAL, interval INTEGER, reps INTEGER, due INTEGER)"""
        )
        db.execSQL(
            """CREATE TABLE quiz_results(id INTEGER PRIMARY KEY AUTOINCREMENT, topic_id INTEGER,
               score INTEGER, total INTEGER, ts INTEGER)"""
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun saveTopic(source: String, lang: Lang, pack: StudyPack, engine: String): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            val id = db.insert("topics", null, ContentValues().apply {
                put("title", pack.title); put("source", source); put("lang", lang.code)
                put("pack", pack.toJson()); put("created", now); put("engine", engine)
            })
            pack.flashcards.forEach { c ->
                db.insert("cards", null, ContentValues().apply {
                    put("topic_id", id); put("front", c.front); put("back", c.back)
                    put("ease", 2.5); put("interval", 0); put("reps", 0); put("due", now)
                })
            }
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }

    fun topics(): List<Topic> = readableDatabase.rawQuery(
        "SELECT id,title,source,lang,pack,created,engine,best_score FROM topics ORDER BY created DESC", null
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                val pack = StudyPack.parse(c.getString(4)) ?: continue
                add(
                    Topic(
                        c.getLong(0), c.getString(1), c.getString(2), Lang.of(c.getString(3)), pack,
                        c.getLong(5), c.getString(6) ?: "", if (c.isNull(7)) null else c.getInt(7)
                    )
                )
            }
        }
    }

    fun topic(id: Long): Topic? = topics().firstOrNull { it.id == id }

    fun deleteTopic(id: Long) {
        writableDatabase.delete("cards", "topic_id=?", arrayOf(id.toString()))
        writableDatabase.delete("quiz_results", "topic_id=?", arrayOf(id.toString()))
        writableDatabase.delete("topics", "id=?", arrayOf(id.toString()))
    }

    fun dueCards(now: Long = System.currentTimeMillis(), limit: Int = 30): List<Card> = readableDatabase.rawQuery(
        """SELECT c.id,c.topic_id,t.title,c.front,c.back,c.ease,c.interval,c.reps,c.due
           FROM cards c JOIN topics t ON t.id=c.topic_id WHERE c.due<=? ORDER BY c.due LIMIT ?""",
        arrayOf(now.toString(), limit.toString())
    ).use { c ->
        buildList {
            while (c.moveToNext()) add(
                Card(
                    c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getString(4),
                    c.getDouble(5), c.getInt(6), c.getInt(7), c.getLong(8)
                )
            )
        }
    }

    fun cardCount(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM cards", null)
        .use { it.moveToFirst(); it.getInt(0) }

    fun updateCard(id: Long, n: Srs.Next) {
        writableDatabase.update("cards", ContentValues().apply {
            put("ease", n.ease); put("interval", n.intervalDays); put("reps", n.reps); put("due", n.dueAt)
        }, "id=?", arrayOf(id.toString()))
    }

    fun recordQuiz(topicId: Long, score: Int, total: Int) {
        val db = writableDatabase
        db.insert("quiz_results", null, ContentValues().apply {
            put("topic_id", topicId); put("score", score); put("total", total); put("ts", System.currentTimeMillis())
        })
        val pct = if (total == 0) 0 else score * 100 / total
        db.execSQL(
            "UPDATE topics SET best_score=MAX(COALESCE(best_score,0),?) WHERE id=?",
            arrayOf<Any>(pct, topicId)
        )
        if (Srs.weakenForQuiz(pct)) {
            // Weak topic: bring all its cards back into today's revision.
            db.execSQL("UPDATE cards SET due=?, reps=0, interval=0 WHERE topic_id=?", arrayOf<Any>(System.currentTimeMillis(), topicId))
        }
    }
}
