package com.passion.knownow.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        KnowNowDatabase::class.java,
    )

    @Test
    fun migrate9To10() {
        helper.createDatabase(TEST_DB, 9).close()
        val migrated = helper.runMigrationsAndValidate(
            TEST_DB,
            10,
            true,
            KnowNowDatabase.MIGRATION_9_10,
        )
        assertTrue(migrated.isOpen)
        migrated.close()
    }

    @Test
    fun migrate10To11() {
        helper.createDatabase(TEST_DB, 10).close()
        val migrated = helper.runMigrationsAndValidate(
            TEST_DB,
            11,
            true,
            KnowNowDatabase.MIGRATION_10_11,
        )
        assertTrue(migrated.isOpen)
        migrated.close()
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
