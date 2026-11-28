package com.yieldzero.prototype

import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import com.yieldzero.prototype.model.Quadrant
import com.yieldzero.prototype.sync.engine.SyncChangeItem
import com.yieldzero.prototype.sync.engine.SyncEngine
import java.io.File
import java.time.LocalDate
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Isolated before/after DB and Sync throughput microbenchmark.
 * Uses a temporary user.home directory so ~/.yieldzero/yieldzero.db is untouched.
 */
class PerfDbSyncBenchmarkTest {

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        return if (sorted.size % 2 == 1) {
            sorted[sorted.size / 2]
        } else {
            (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
        }
    }

    @Test
    fun benchmarkRealisticDatabaseAndSyncWorkload() {
        val prevUserHome = System.getProperty("user.home")
        val tempHome = File("/tmp/yz_db_perf_${System.currentTimeMillis()}").apply { mkdirs() }
        System.setProperty("user.home", tempHome.absolutePath)

        try {
            val driverFactory = DriverFactory()

            // 1. Measure Empty DB Cold Init (5 runs)
            val emptyInitMs = mutableListOf<Double>()
            for (i in 0 until 5) {
                val dbName = "empty_$i.db"
                val t0 = System.nanoTime()
                val driver = driverFactory.createDriver(dbName)
                val db = AppDatabase(driver)
                val service = DatabaseService(db, driverFactory, driver)
                val elapsed = (System.nanoTime() - t0) / 1_000_000.0
                emptyInitMs.add(elapsed)
                service.closeConnection()
                File(driverFactory.getDatabasePath(dbName)).delete()
            }

            // 2. Build realistic populated DB:
            //    500 tasks, 1,000 subtasks, 15 habits x 365 days = 5,475 habit completions
            val popDbName = "realistic_workload.db"
            val seedDriver = driverFactory.createDriver(popDbName)
            val seedDb = AppDatabase(seedDriver)
            val seedService = DatabaseService(seedDb, driverFactory, seedDriver)

            val baseTime = 1_760_000_000_000L
            val today = LocalDate.of(2026, 11, 27)
            val queries = seedDb.appDatabaseQueries
            queries.transaction {
                for (i in 0 until 500) {
                    val q = when (i % 4) {
                        0 -> "Q1"
                        1 -> "Q2"
                        2 -> "Q3"
                        else -> "Q4"
                    }
                    val tid = "task-bench-$i"
                    val isDone = if (i % 5 == 0) 1L else 0L
                    queries.insertTask(
                        id = tid,
                        title = "Benchmark Task #$i",
                        description = "Realistic task payload description $i",
                        quadrant = q,
                        deadlineDate = if (i % 3 == 0) today.plusDays((i % 30).toLong()).toString() else null,
                        deadlineTime = null,
                        isCompleted = isDone,
                        completedAt = if (isDone == 1L) baseTime + i else null,
                        createdAt = baseTime + i,
                        updatedAt = baseTime + i,
                        recurrenceId = null,
                        occurrenceDate = null,
                        isDeleted = 0L,
                        deletedAt = null
                    )
                    for (s in 0 until 2) {
                        queries.insertSubtask(
                            id = "sub-bench-$i-$s",
                            taskId = tid,
                            title = "Subtask $s for $i",
                            isCompleted = if (s == 0 && i % 2 == 0) 1L else 0L,
                            completedAt = null,
                            sortOrder = s.toLong(),
                            createdAt = baseTime + i,
                            updatedAt = baseTime + i,
                            isDeleted = 0L,
                            deletedAt = null
                        )
                    }
                }

                for (h in 0 until 15) {
                    val hid = "habit-bench-$h"
                    queries.insertHabit(
                        id = hid,
                        title = "Habit #$h",
                        scheduleMask = 127L,
                        reminderTime = null,
                        reminderEnabled = 0L,
                        createdAt = baseTime + h,
                        updatedAt = baseTime + h,
                        isDeleted = 0L,
                        deletedAt = null
                    )
                    for (d in 0 until 365) {
                        val dateStr = today.minusDays(d.toLong()).toString()
                        queries.upsertHabitCompletion(
                            id = "hc-$h-$d",
                            habitId = hid,
                            completionDate = dateStr,
                            completedAt = baseTime + d,
                            createdAt = baseTime + d,
                            updatedAt = baseTime + d,
                            isDeleted = 0L,
                            deletedAt = null
                        )
                    }
                }
            }
            seedService.closeConnection()

            // 3. Measure Realistic Cold Reopen (5 runs)
            // Note: reopen runs ensureDefensiveTables + backfill + reloadAll
            val reopenMs = mutableListOf<Double>()
            for (i in 0 until 5) {
                val t0 = System.nanoTime()
                val drv = driverFactory.createDriver(popDbName)
                val appDb = AppDatabase(drv)
                val svc = DatabaseService(appDb, driverFactory, drv)
                val elapsed = (System.nanoTime() - t0) / 1_000_000.0
                reopenMs.add(elapsed)
                if (i == 0) {
                    assertEquals(500, svc.tasks.value.size)
                    assertEquals(15, svc.habits.value.size)
                }
                svc.closeConnection()
            }

            // 4. Measure Read Hotpaths + CreateTask + ApplyInboundDeltas on populated DB
            val drv = driverFactory.createDriver(popDbName)
            val appDb = AppDatabase(drv)
            val svc = DatabaseService(appDb, driverFactory, drv)

            // 4. Verify WAL mode, FULL synchronous durability & indexed query plan
            val jm = drv.executeQuery(
                identifier = null,
                sql = "PRAGMA journal_mode;",
                mapper = { c ->
                    app.cash.sqldelight.db.QueryResult.Value(
                        if (c.next().value) c.getString(0) ?: "" else ""
                    )
                },
                parameters = 0
            ).value
            assertEquals("wal", jm.lowercase(), "SQLite must use WAL mode")
            val syncMode = drv.executeQuery(
                identifier = null,
                sql = "PRAGMA synchronous;",
                mapper = { c ->
                    app.cash.sqldelight.db.QueryResult.Value(
                        if (c.next().value) c.getLong(0) ?: -1L else -1L
                    )
                },
                parameters = 0
            ).value
            assertEquals(2L, syncMode, "SQLite must preserve synchronous=FULL (2) durability")
            val eqp = drv.executeQuery(
                identifier = null,
                sql = "EXPLAIN QUERY PLAN SELECT * FROM tasks WHERE is_deleted = 0 ORDER BY created_at DESC;",
                mapper = { c ->
                    val rows = StringBuilder()
                    while (c.next().value) {
                        rows.append(c.getString(3) ?: "").append(';')
                    }
                    app.cash.sqldelight.db.QueryResult.Value(rows.toString())
                },
                parameters = 0
            ).value
            assertTrue(!eqp.contains("TEMP B-TREE"), "Active tasks query must avoid TEMP B-TREE sort: $eqp")

            // Warmup 1 iteration
            svc.reloadAll()
            svc.loadHabitsFromDb()
            svc.getAllHabitCompletions()

            val reloadMs = mutableListOf<Double>()
            val loadHabitsMs = mutableListOf<Double>()
            val allCompletionsMs = mutableListOf<Double>()
            for (i in 0 until 5) {
                val t1 = System.nanoTime()
                svc.reloadAll()
                reloadMs.add((System.nanoTime() - t1) / 1_000_000.0)

                val t2 = System.nanoTime()
                val habits = svc.loadHabitsFromDb()
                loadHabitsMs.add((System.nanoTime() - t2) / 1_000_000.0)
                assertEquals(15, habits.size)

                val t3 = System.nanoTime()
                val comp = svc.getAllHabitCompletions()
                allCompletionsMs.add((System.nanoTime() - t3) / 1_000_000.0)
                assertEquals(15, comp.size)
            }

            // 5. Measure 50 sequential createTask() calls (realistic single-write commit)
            val tCreateStart = System.nanoTime()
            for (i in 0 until 50) {
                svc.createTask(
                    title = "Sequential Write #$i",
                    description = "Perf bench",
                    quadrant = Quadrant.Q2
                )
            }
            val create50Ms = (System.nanoTime() - tCreateStart) / 1_000_000.0

            // 6. Measure SyncEngine.applyInboundDeltas(200 changes)
            val syncEngine = SyncEngine(svc)
            val remoteEpoch = svc.localIdentity.current_epoch
            val baseHlcMs = System.currentTimeMillis() + 5_000L
            val inboundChanges = (0 until 200).map { idx ->
                val hlcStr = "%012x:%04x:%s".format(baseHlcMs + (idx / 10), idx % 10, "remote-peer-bench")
                SyncChangeItem(
                    changeId = idx.toLong() + 1L,
                    hlc = hlcStr,
                    epoch = remoteEpoch,
                    entityType = "TASK",
                    entityId = "task-bench-$idx",
                    operation = "FIELD_UPDATE",
                    fieldName = "title",
                    payloadJson = "Inbound Merged Title #$idx"
                )
            }
            val tSyncStart = System.nanoTime()
            syncEngine.applyInboundDeltas(
                peerId = "remote-peer-bench",
                peerEpoch = remoteEpoch,
                peerEpochCounter = 1L,
                changes = inboundChanges
            )
            val apply200DeltasMs = (System.nanoTime() - tSyncStart) / 1_000_000.0

            val updatedSample = svc.loadTasksFromDb().find { it.id == "task-bench-0" }
            assertTrue(updatedSample != null && updatedSample.title.contains("Inbound Merged Title"))

            // 7. Measure first-time HashSet backfill & repeat O(1) skip
            val tBf1 = System.nanoTime()
            svc.backfillInitialSyncJournalIfNeeded()
            val backfillFirstMs = (System.nanoTime() - tBf1) / 1_000_000.0

            val tBf2 = System.nanoTime()
            svc.backfillInitialSyncJournalIfNeeded()
            val backfillRepeatSkipMs = (System.nanoTime() - tBf2) / 1_000_000.0

            println(
                "PERF_DB_BENCH " +
                    "empty_init_med_ms=%.2f empty_init_max_ms=%.2f ".format(median(emptyInitMs), emptyInitMs.max()) +
                    "reopen_500t_5475hc_med_ms=%.2f reopen_max_ms=%.2f ".format(median(reopenMs), reopenMs.max()) +
                    "reload_all_med_ms=%.2f reload_max_ms=%.2f ".format(median(reloadMs), reloadMs.max()) +
                    "load_habits_med_ms=%.2f all_completions_med_ms=%.2f ".format(median(loadHabitsMs), median(allCompletionsMs)) +
                    "create_50_tasks_ms=%.2f apply_200_deltas_ms=%.2f ".format(create50Ms, apply200DeltasMs) +
                    "backfill_first_ms=%.2f backfill_repeat_skip_ms=%.2f".format(backfillFirstMs, backfillRepeatSkipMs)
            )
            svc.closeConnection()
        } finally {
            System.setProperty("user.home", prevUserHome)
            tempHome.deleteRecursively()
        }
    }
}
