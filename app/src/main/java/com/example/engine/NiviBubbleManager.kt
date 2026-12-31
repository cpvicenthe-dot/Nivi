package com.example.engine

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.BubbleActivity
import com.example.R

object NiviBubbleManager {
  const val BUBBLE_CHANNEL_ID = "nivi_bubble_evaluator"
  const val BUBBLE_NOTIFICATION_ID = 2026
  const val BUBBLE_SHORTCUT_ID = "nivi_quick_evaluator_bubble"
  private const val BUBBLE_CATEGORY = "com.aistudio.nivicopiloto.xkmzqr.category.BUBBLE_EVALUATOR"

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun canSystemShowBubbles(context: Context): Boolean {
    val nm = context.getSystemService(NotificationManager::class.java) ?: return false
    return when {
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        nm.bubblePreference != NotificationManager.BUBBLE_PREFERENCE_NONE
      }
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
        @Suppress("DEPRECATION")
        nm.areBubblesAllowed()
      }
      else -> false
    }
  }

  fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val nm = context.getSystemService(NotificationManager::class.java) ?: return
    val existing = nm.getNotificationChannel(BUBBLE_CHANNEL_ID)
    if (existing != null) return

    val channel = NotificationChannel(
      BUBBLE_CHANNEL_ID,
      context.getString(R.string.bubble_channel_name),
      NotificationManager.IMPORTANCE_HIGH,
    ).apply {
      description = context.getString(R.string.bubble_channel_desc)
      setShowBadge(false)
      enableVibration(false)
      setSound(null, null)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        setAllowBubbles(true)
      }
    }
    nm.createNotificationChannel(channel)
  }

  fun showOrUpdateBubble(
    context: Context,
    statusSummary: String,
    autoExpand: Boolean = false,
  ): Boolean {
    if (!hasNotificationPermission(context)) return false
    val nm = context.getSystemService(NotificationManager::class.java) ?: return false
    ensureChannel(context)

    val bubbleIcon = IconCompat.createWithResource(context, R.drawable.ic_nivi_bubble)
    val niviPerson = Person.Builder()
      .setName(context.getString(R.string.bubble_evaluator_title))
      .setKey("nivi_copilot_evaluator")
      .setIcon(bubbleIcon)
      .setImportant(true)
      .build()

    val targetIntent = Intent(context, BubbleActivity::class.java).apply {
      action = Intent.ACTION_VIEW
      setPackage(context.packageName)
    }

    val shortcut = ShortcutInfoCompat.Builder(context, BUBBLE_SHORTCUT_ID)
      .setLongLived(true)
      .setShortLabel(context.getString(R.string.bubble_evaluator_title))
      .setLongLabel(context.getString(R.string.bubble_evaluator_subtitle))
      .setIcon(bubbleIcon)
      .setCategories(setOf(BUBBLE_CATEGORY))
      .setPerson(niviPerson)
      .setIntent(targetIntent)
      .build()
    runCatching {
      ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
    }

    val mutablePendingIntent = buildBubblePendingIntent(context, targetIntent, preferMutable = true)
    val immutablePendingIntent = buildBubblePendingIntent(context, targetIntent, preferMutable = false)

    val posted = tryNotifyBubble(
      context = context,
      nm = nm,
      niviPerson = niviPerson,
      bubbleIcon = bubbleIcon,
      bubblePendingIntent = mutablePendingIntent,
      contentPendingIntent = immutablePendingIntent,
      statusSummary = statusSummary,
      autoExpand = autoExpand,
    )
    if (posted) return true

    return tryNotifyBubble(
      context = context,
      nm = nm,
      niviPerson = niviPerson,
      bubbleIcon = bubbleIcon,
      bubblePendingIntent = immutablePendingIntent,
      contentPendingIntent = immutablePendingIntent,
      statusSummary = statusSummary,
      autoExpand = autoExpand,
    )
  }

  private fun buildBubblePendingIntent(
    context: Context,
    intent: Intent,
    preferMutable: Boolean,
  ): PendingIntent {
    val flags = when {
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        PendingIntent.FLAG_UPDATE_CURRENT or if (preferMutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
      }
      else -> PendingIntent.FLAG_UPDATE_CURRENT
    }
    val reqCode = if (preferMutable) 101 else 102
    return PendingIntent.getActivity(context, reqCode, intent, flags)
  }

  private fun tryNotifyBubble(
    context: Context,
    nm: NotificationManager,
    niviPerson: Person,
    bubbleIcon: IconCompat,
    bubblePendingIntent: PendingIntent,
    contentPendingIntent: PendingIntent,
    statusSummary: String,
    autoExpand: Boolean,
  ): Boolean {
    return runCatching {
      val bubbleMetadata = NotificationCompat.BubbleMetadata.Builder(bubblePendingIntent, bubbleIcon)
        .setDesiredHeight(640)
        .setAutoExpandBubble(autoExpand)
        .setSuppressNotification(autoExpand)
        .build()

      val messagingStyle = NotificationCompat.MessagingStyle(niviPerson)
        .setConversationTitle(context.getString(R.string.bubble_evaluator_title))
        .setGroupConversation(false)
        .addMessage(statusSummary, System.currentTimeMillis(), niviPerson)

      val notification = NotificationCompat.Builder(context, BUBBLE_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_nivi_bubble)
        .setContentTitle(context.getString(R.string.bubble_evaluator_title))
        .setContentText(statusSummary)
        .setContentIntent(contentPendingIntent)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setShortcutId(BUBBLE_SHORTCUT_ID)
        .addPerson(niviPerson)
        .setStyle(messagingStyle)
        .setBubbleMetadata(bubbleMetadata)
        .setOnlyAlertOnce(true)
        .setOngoing(true)
        .setSilent(true)
        .addAction(
          R.drawable.ic_nivi_bubble,
          "Evaluar 4 Núm.",
          contentPendingIntent,
        )
        .build()

      nm.notify(BUBBLE_NOTIFICATION_ID, notification)
      true
    }.getOrDefault(false)
  }

  fun dismissBubble(context: Context) {
    val nm = context.getSystemService(NotificationManager::class.java) ?: return
    nm.cancel(BUBBLE_NOTIFICATION_ID)
  }

  fun openBubbleSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      Intent(Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    } else {
      Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }
    runCatching {
      context.startActivity(intent)
    }.onFailure {
      val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      runCatching { context.startActivity(fallback) }
    }
  }
}
