package com.android.snippets.logic

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.android.snippets.data.repository.GroupStore
import com.ln.android.snippets.R

object GroupNotificationHelper {
    const val GROUP_ID = "groups_channel_group"
    const val CHANNEL_NEW_PHOTO_IN_GROUP = "new_photo_in_group"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val channelGroup = NotificationChannelGroup(GROUP_ID, "Groups")
        manager.createNotificationChannelGroup(channelGroup)

        val channel = NotificationChannel(
            CHANNEL_NEW_PHOTO_IN_GROUP,
            "New photo in group",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            group = GROUP_ID
            description = "Notifications when a new photo is shared in a group"
        }
        manager.createNotificationChannel(channel)
    }

    fun showNewPhotoNotification(
        context: Context,
        groupId: String,
        groupName: String,
        photoName: String? = null
    ) {
        val group = GroupStore.getGroupById(context, groupId)
        if (group != null && !group.notificationsEnabled) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannels(context)
        val contentText = photoName?.trim()?.takeIf { it.isNotBlank() }
            ?: "A new photo was shared in $groupName"

        val notification = NotificationCompat.Builder(context, CHANNEL_NEW_PHOTO_IN_GROUP)
            .setSmallIcon(R.drawable.ic_group)
            .setContentTitle(groupName)
            .setContentText(contentText)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(groupId.hashCode(), notification)
    }
}
