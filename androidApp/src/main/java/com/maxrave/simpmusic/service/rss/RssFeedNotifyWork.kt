package com.maxrave.simpmusic.service.rss

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** Lets requests scheduled by earlier installs finish without sending old blog notifications. */
class RssFeedNotifyWork(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = Result.success()
}
