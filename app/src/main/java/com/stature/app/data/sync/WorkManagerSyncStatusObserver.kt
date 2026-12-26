package com.stature.app.data.sync

import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.stature.app.data.local.dao.SyncStateDao
import com.stature.app.domain.sync.SyncStatusObserver
import com.stature.app.domain.sync.SyncWorkState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

private const val SYNC_STATE_KEY_CHILDREN = "CHILDREN"

/**
 * Implementasi [SyncStatusObserver] berbasis WorkManager dan [SyncStateDao].
 *
 * Hanya membaca status pekerjaan yang sudah dijadwalkan oleh [SyncScheduler]
 * tanpa mengubah perilaku penjadwalan atau retry policy.
 */
@Singleton
class WorkManagerSyncStatusObserver @Inject constructor(
    private val workManager: WorkManager,
    private val syncStateDao: SyncStateDao,
) : SyncStatusObserver {

    override val syncWorkState: Flow<SyncWorkState> = combine(
        workManager.getWorkInfosForUniqueWorkFlow(UNIQUE_ONE_TIME_SYNC_WORK_NAME),
        workManager.getWorkInfosForUniqueWorkFlow(UNIQUE_PERIODIC_SYNC_WORK_NAME),
    ) { oneTimeInfos, periodicInfos ->
        val isOneTimeRunning = oneTimeInfos.any { it.state == WorkInfo.State.RUNNING }
        val isPeriodicRunning = periodicInfos.any { it.state == WorkInfo.State.RUNNING }
        val isOneTimeEnqueued = oneTimeInfos.any { it.state == WorkInfo.State.ENQUEUED }
        SyncWorkState(
            isRunning = isOneTimeRunning || isPeriodicRunning,
            isOneTimeEnqueued = isOneTimeEnqueued,
        )
    }.distinctUntilChanged()

    override suspend fun getLastChildrenPullSyncAt(): String? {
        return syncStateDao.getByKey(SYNC_STATE_KEY_CHILDREN)?.lastSuccessfulSyncAt
    }
}
