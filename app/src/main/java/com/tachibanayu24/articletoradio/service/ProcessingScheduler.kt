package com.tachibanayu24.articletoradio.service

import android.content.Context
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProcessingScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {

    /**
     * 記事の処理をスケジュール
     * 各記事ごとに個別のWorkerが起動し、WorkManagerが並列実行を管理
     */
    fun scheduleProcessing(articleId: Long) {
        Timber.d("Scheduling processing for article: $articleId")

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val workRequest = OneTimeWorkRequestBuilder<ArticleProcessingWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(ArticleProcessingWorker.KEY_ARTICLE_ID to articleId))
            .addTag("article_$articleId")
            .build()

        WorkManager.getInstance(context).enqueue(workRequest)
    }
}
