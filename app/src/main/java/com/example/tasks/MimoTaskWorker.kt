package com.example.tasks

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.cloud.CloudSuiteKeysStore
import com.example.cloud.MimoAgentOrchestrator
import com.example.cloud.OrchestrationRequest
import com.example.cloud.ReasoningEffort
import com.example.data.model.AssistantMode
import com.example.data.repository.MimoScheduledTask
import com.example.data.repository.MimoWorkspaceStore
import java.util.concurrent.TimeUnit

const val MIMO_DOT_CHANNEL_ID = "mimo_dot_tasks"

/**
 * Android WorkManager worker powering ChatGPT-style Scheduled Tasks & Mimo Dot proactive runs.
 * Executes the scheduled prompt against Mimo's Cloud Suite (Gemini / NVIDIA NIM + Web/E2B tools),
 * stores the result in the Mimo Dot feed, and delivers a local Android notification.
 */
class MimoTaskWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val userId = inputData.getString(KEY_USER_ID).orEmpty().ifBlank { "local" }
        val taskId = inputData.getString(KEY_TASK_ID).orEmpty()
        val title = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "Mimo Dot" }
        val prompt = inputData.getString(KEY_PROMPT).orEmpty()
        if (prompt.isBlank()) return Result.failure()

        val store = MimoWorkspaceStore(applicationContext, userId)
        val cloudConfig = CloudSuiteKeysStore(applicationContext).load()
        if (!cloudConfig.hasAnyAiEngine()) {
            store.recordTaskRun(taskId, title, "Configure Gemini ou NVIDIA NIM em Cloud & APIs para executar tarefas.", "erro")
            return Result.success()
        }

        val orchestrator = MimoAgentOrchestrator()
        return try {
            val result = orchestrator.orchestrateReply(
                request = OrchestrationRequest(
                    config = cloudConfig,
                    history = emptyList(),
                    userPrompt = prompt,
                    mode = AssistantMode.CONCISE,
                    reasoningEffort = ReasoningEffort.MEDIUM,
                    memoryContext = store.buildMemoryPromptContext(null, false),
                    visualAnswersRich = false,
                    enableFollowUpSuggestions = false
                ),
                onUpdate = {}
            )
            val summary = result.fullText.ifBlank { "Tarefa concluída sem texto." }
            store.recordTaskRun(taskId, title, summary, "ok")
            postNotification(applicationContext, title, summary.take(220), taskId.hashCode())
            Result.success()
        } catch (e: Exception) {
            store.recordTaskRun(taskId, title, "Falha na execução: ${e.localizedMessage ?: "erro desconhecido"}", "erro")
            Result.retry()
        }
    }

    companion object {
        const val KEY_USER_ID = "user_id"
        const val KEY_TASK_ID = "task_id"
        const val KEY_TITLE = "title"
        const val KEY_PROMPT = "prompt"

        fun postNotification(context: Context, title: String, body: String, notificationId: Int) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) return
                }
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val channel = NotificationChannel(
                        MIMO_DOT_CHANNEL_ID,
                        "Mimo Dot & Tarefas Agendadas",
                        NotificationManager.IMPORTANCE_DEFAULT
                    )
                    nm.createNotificationChannel(channel)
                }
                val notif = NotificationCompat.Builder(context, MIMO_DOT_CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle("Mimo Dot · $title")
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setAutoCancel(true)
                    .build()
                nm.notify(notificationId, notif)
            }
        }
    }
}

object MimoTaskScheduler {
    private fun workName(taskId: String) = "mimo_dot_task_$taskId"

    fun schedule(context: Context, userId: String, task: MimoScheduledTask) {
        if (!task.enabled) {
            cancel(context, task.id)
            return
        }
        runCatching {
            val wm = WorkManager.getInstance(context.applicationContext)
            val data = Data.Builder()
                .putString(MimoTaskWorker.KEY_USER_ID, userId)
                .putString(MimoTaskWorker.KEY_TASK_ID, task.id)
                .putString(MimoTaskWorker.KEY_TITLE, task.title)
                .putString(MimoTaskWorker.KEY_PROMPT, task.prompt)
                .build()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            if (task.intervalMinutes <= 0) {
                val req = OneTimeWorkRequestBuilder<MimoTaskWorker>()
                    .setInputData(data)
                    .setConstraints(constraints)
                    .setInitialDelay(15, TimeUnit.MINUTES)
                    .build()
                wm.enqueueUniqueWork(workName(task.id), ExistingWorkPolicy.REPLACE, req)
            } else {
                val minutes = task.intervalMinutes.toLong().coerceAtLeast(15L)
                val req = PeriodicWorkRequestBuilder<MimoTaskWorker>(minutes, TimeUnit.MINUTES)
                    .setInputData(data)
                    .setConstraints(constraints)
                    .build()
                wm.enqueueUniquePeriodicWork(workName(task.id), ExistingPeriodicWorkPolicy.UPDATE, req)
            }
        }
    }

    fun cancel(context: Context, taskId: String) {
        runCatching {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(workName(taskId))
        }
    }
}
