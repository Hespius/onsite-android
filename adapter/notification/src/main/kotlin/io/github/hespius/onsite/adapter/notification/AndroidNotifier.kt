package io.github.hespius.onsite.adapter.notification

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.PluralsRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.DetectionItem
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.port.output.DetectionAlerter
import io.github.hespius.onsite.domain.port.output.Notifier
import java.time.LocalDate
import javax.inject.Inject

/** Driven adapter: Android notifications. Silently does nothing when notifications are not allowed. */
class AndroidNotifier
    @Inject
    constructor(
        private val context: Context,
    ) : Notifier,
        DetectionAlerter {
        private val manager = NotificationManagerCompat.from(context)

        override suspend fun presenceRegistered(
            date: LocalDate,
            snapshot: ProgressSnapshot,
        ) {
            val progress = snapshot.current
            val target = progress.target
            val text =
                when {
                    target == null -> quantityText(R.plurals.presence_text_no_goal, snapshot.attendedThisMonth)
                    progress.isGoalMet -> context.getString(R.string.presence_text_goal_met, progress.attendedDays, target)
                    else -> context.getString(R.string.presence_text_goal, progress.attendedDays, target)
                }
            notify(CHANNEL_PRESENCE, ID_PRESENCE, context.getString(R.string.presence_title), text)
        }

        override suspend fun behindSchedule(
            snapshot: ProgressSnapshot,
            remainingWorkdays: Int,
        ) {
            val needed = snapshot.current.remaining ?: return
            val workdays =
                if (remainingWorkdays == 0) {
                    context.getString(R.string.behind_no_workdays_left)
                } else {
                    quantityText(R.plurals.behind_workdays_left, remainingWorkdays)
                }
            val text = context.getString(R.string.behind_text, quantityText(R.plurals.behind_visits_needed, needed), workdays)
            notify(CHANNEL_SCHEDULE, ID_SCHEDULE, context.getString(R.string.behind_title), text)
        }

        override suspend fun detectionStopped(health: DetectionHealth) {
            val location = DetectionItem.LOCATION in health.failing
            val background = DetectionItem.BACKGROUND_LOCATION in health.failing
            val text =
                when {
                    location && background -> R.string.detection_text_both
                    location -> R.string.detection_text_location
                    else -> R.string.detection_text_background
                }
            val link =
                Intent(Intent.ACTION_VIEW, Uri.parse(DETECTION_LINK)).setPackage(context.packageName)
            val tap = PendingIntent.getActivity(context, 1, link, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            notify(CHANNEL_DETECTION, ID_DETECTION, context.getString(R.string.detection_title), context.getString(text), tap)
        }

        /** [count] in the form of [id] that agrees with it. Portuguese puts 0 with the singular: it is written in the plural. */
        private fun quantityText(
            @PluralsRes id: Int,
            count: Int,
        ): String = context.resources.getQuantityString(id, if (count == 0) PLURAL_OTHER else count, count)

        @SuppressLint("MissingPermission") // checked through areNotificationsEnabled()
        private fun notify(
            channel: String,
            id: Int,
            title: String,
            text: String,
            tap: PendingIntent? = openApp(),
        ) {
            if (!manager.areNotificationsEnabled()) return
            ensureChannels()
            val notification =
                NotificationCompat
                    .Builder(context, channel)
                    .setSmallIcon(R.drawable.ic_stat_onsite)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setAutoCancel(true)
                    .setContentIntent(tap)
                    .build()
            manager.notify(id, notification)
        }

        private fun ensureChannels() {
            manager.createNotificationChannelsCompat(
                listOf(
                    NotificationChannelCompat
                        .Builder(CHANNEL_PRESENCE, NotificationManagerCompat.IMPORTANCE_LOW)
                        .setName(context.getString(R.string.channel_presence))
                        .setDescription(context.getString(R.string.channel_presence_description))
                        .build(),
                    NotificationChannelCompat
                        .Builder(CHANNEL_SCHEDULE, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                        .setName(context.getString(R.string.channel_schedule))
                        .setDescription(context.getString(R.string.channel_schedule_description))
                        .build(),
                    NotificationChannelCompat
                        .Builder(CHANNEL_DETECTION, NotificationManagerCompat.IMPORTANCE_HIGH)
                        .setName(context.getString(R.string.channel_detection))
                        .setDescription(context.getString(R.string.channel_detection_description))
                        .build(),
                ),
            )
        }

        private fun openApp(): PendingIntent? =
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            }

        private companion object {
            const val CHANNEL_PRESENCE = "presence"
            const val CHANNEL_SCHEDULE = "schedule"
            const val CHANNEL_DETECTION = "detection"
            const val DETECTION_LINK = "onsite://settings/detection"
            const val ID_DETECTION = 3
            const val ID_PRESENCE = 1
            const val ID_SCHEDULE = 2
            const val PLURAL_OTHER = 2
        }
    }
