package com.example.workers

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

object TransferScheduler {
    private val connectedConstraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun enqueueUpload(context: Context, jobId: String) {
        val req = OneTimeWorkRequestBuilder<ResumableUploadWorker>()
            .setInputData(workDataOf(ResumableUploadWorker.KEY_JOB_ID to jobId))
            .setConstraints(connectedConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag("upload_$jobId")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "upload_job_$jobId",
            ExistingWorkPolicy.REPLACE,
            req
        )
    }

    fun cancelUpload(context: Context, jobId: String) {
        WorkManager.getInstance(context).cancelUniqueWork("upload_job_$jobId")
    }

    fun enqueueDownload(context: Context, jobId: String) {
        val req = OneTimeWorkRequestBuilder<ResumableDownloadWorker>()
            .setInputData(workDataOf(ResumableDownloadWorker.KEY_JOB_ID to jobId))
            .setConstraints(connectedConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .addTag("download_$jobId")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "download_job_$jobId",
            ExistingWorkPolicy.REPLACE,
            req
        )
    }

    fun cancelDownload(context: Context, jobId: String) {
        WorkManager.getInstance(context).cancelUniqueWork("download_job_$jobId")
    }
}
