package com.fitaa.seal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.fitaa.seal.data.AllocationSummary
import com.fitaa.seal.data.AllocationUi
import com.fitaa.seal.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import java.time.ZoneId

/** Live allocation numbers. Re-computed off the main thread whenever a row, set-aside or rule changes. */
@Composable
fun rememberAllocationUi(database: AppDatabase?): AllocationUi {
    val flow = remember(database) {
        if (database == null) flowOf(AllocationUi()) else allocationFlow(database)
    }
    val ui by flow.collectAsState(initial = AllocationUi())
    return ui
}

private fun allocationFlow(db: AppDatabase): Flow<AllocationUi> {
    val report = db.reportDao()
    val alloc = db.allocationDao()
    return combine(
        db.profileDao().observeAll(),
        report.observeAllBetween(0L, Long.MAX_VALUE),
        report.observeTransferCodes(),
        alloc.observeSetAsides(),
        alloc.observePending()
    ) { profiles, rows, codes, setAsides, pending ->
        AllocationSummary.build(
            profiles = profiles,
            rows = rows,
            transferCodes = codes.toSet(),
            setAsides = setAsides,
            pending = pending,
            now = System.currentTimeMillis(),
            zone = ZoneId.systemDefault()
        )
    }.flowOn(Dispatchers.Default)
}
