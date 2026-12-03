package com.vocamoney.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Builds a real v1 database from the committed schema 1.json, then opens it with the current
 * Room database. Room checks the migrated tables against the entities, so a migration that
 * does not match fails here (and data must survive).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun v1DataSurvivesMigrationToLatest() {
        val name = "migration-test.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).also { it.parentFile?.mkdirs() }

        val v1 = JSONObject(File(SCHEMA_DIR, "1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = v1.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices")
                if (indices != null) {
                    for (j in 0 until indices.length()) {
                        db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                    }
                }
            }
            val setup = v1.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO categories VALUES ('FOOD_COFFEE', NULL, 'Ăn uống', 'Cà phê', 'EXPENSE', 1, 20)")
            db.execSQL(
                "INSERT INTO ledger_entries VALUES ('e1', NULL, NULL, 'EXPENSE', 35000, 'FOOD_COFFEE', 'Cà phê', NULL, " +
                    "'UNKNOWN', 1000, 'CONFIRMED', 'VOICE', 1000, 1000)",
            )
            db.version = 1
        }

        val migrated = Room.databaseBuilder(context, VocaMoneyDatabase::class.java, name)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
                assertEquals(35_000L, migrated.ledgerDao().getById("e1")!!.amountVnd)
                assertTrue(migrated.auditDao().getForEntity("e1").isEmpty())
            }
            assertEquals(LATEST_VERSION, migrated.openHelper.readableDatabase.version)
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun v2DataSurvivesMigrationToLatest() {
        val name = "migration-test-v2.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).also { it.parentFile?.mkdirs() }

        val v2 = JSONObject(File(SCHEMA_DIR, "2.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = v2.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices")
                if (indices != null) {
                    for (j in 0 until indices.length()) {
                        db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                    }
                }
            }
            val setup = v2.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO categories VALUES ('FOOD_COFFEE', NULL, 'Ăn uống', 'Cà phê', 'EXPENSE', 1, 20)")
            db.execSQL(
                "INSERT INTO ledger_entries VALUES ('e1', NULL, NULL, 'EXPENSE', 35000, 'FOOD_COFFEE', 'Cà phê', NULL, " +
                    "'UNKNOWN', 1000, 'CONFIRMED', 'VOICE', 1000, 1000)",
            )
            db.execSQL("INSERT INTO audit_events VALUES ('a1', 'LEDGER_ENTRY', 'e1', 'CREATE', 'Tạo', NULL, NULL, 1000)")
            db.version = 2
        }

        val migrated = Room.databaseBuilder(context, VocaMoneyDatabase::class.java, name)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
                assertEquals(35_000L, migrated.ledgerDao().getById("e1")!!.amountVnd)
                assertEquals(1, migrated.auditDao().getForEntity("e1").size)
                // The new tables exist and start empty; no category is re-seeded.
                assertTrue(migrated.savingDao().allEntries().isEmpty())
                assertEquals(1, migrated.categoryDao().getAll().size)
            }
            assertEquals(LATEST_VERSION, migrated.openHelper.readableDatabase.version)
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun v3DataSurvivesMigrationToLatest() {
        val name = "migration-test-v3.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).also { it.parentFile?.mkdirs() }

        val v3 = JSONObject(File(SCHEMA_DIR, "3.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = v3.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices")
                if (indices != null) {
                    for (j in 0 until indices.length()) {
                        db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                    }
                }
            }
            val setup = v3.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO categories VALUES ('FOOD_COFFEE', NULL, 'Ăn uống', 'Cà phê', 'EXPENSE', 1, 20)")
            db.execSQL("INSERT INTO saving_goals VALUES ('g1', 'Du lịch', 1000000, NULL, 'NORMAL', 'WALLET', 'ACTIVE', 1000, 1000)")
            db.execSQL(
                "INSERT INTO saving_entries VALUES ('s1', 'g1', 'ALLOCATE', 100000, '2026-12-03', 'Asia/Ho_Chi_Minh', NULL, " +
                    "'MANUAL', NULL, 'k1', NULL, 1000)",
            )
            db.version = 3
        }

        val migrated = Room.databaseBuilder(context, VocaMoneyDatabase::class.java, name)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
                assertEquals(100_000L, migrated.savingDao().net("g1"))
                assertTrue(migrated.challengeDao().allEnrollments().isEmpty())
            }
            assertEquals(LATEST_VERSION, migrated.openHelper.readableDatabase.version)
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun v4DataSurvivesMigrationToLatest() {
        val name = "migration-test-v4.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).also { it.parentFile?.mkdirs() }

        val v4 = JSONObject(File(SCHEMA_DIR, "4.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = v4.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices")
                if (indices != null) {
                    for (j in 0 until indices.length()) {
                        db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                    }
                }
            }
            val setup = v4.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO categories VALUES ('FOOD_COFFEE', NULL, 'Ăn uống', 'Cà phê', 'EXPENSE', 1, 20)")
            db.execSQL("INSERT INTO saving_goals VALUES ('g1', 'Du lịch', 1000000, NULL, 'NORMAL', 'WALLET', 'ACTIVE', 1000, 1000)")
            db.execSQL(
                "INSERT INTO saving_entries VALUES ('s1', 'g1', 'ALLOCATE', 100000, '2026-12-03', 'Asia/Ho_Chi_Minh', NULL, " +
                    "'MANUAL', NULL, 'k1', NULL, 1000)",
            )
            db.version = 4
        }

        val migrated = Room.databaseBuilder(context, VocaMoneyDatabase::class.java, name)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
                assertEquals(100_000L, migrated.savingDao().net("g1"))
                assertTrue(migrated.challengeDao().allEnrollments().isEmpty())
                assertTrue(migrated.bankDao().pending().isEmpty())
            }
            assertEquals(LATEST_VERSION, migrated.openHelper.readableDatabase.version)
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun everyVersionHasACommittedSchema() {
        (1..LATEST_VERSION).forEach { version ->
            assertTrue("missing schema $version.json", File(SCHEMA_DIR, "$version.json").exists())
        }
    }

    private companion object {
        const val LATEST_VERSION = 5

        /** Unit tests run with the module directory as working directory. */
        val SCHEMA_DIR = File("schemas/com.vocamoney.data.local.VocaMoneyDatabase")
    }
}
