package m.co.rh.id.a_personal_stuff.app.provider.component;

import android.annotation.SuppressLint;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutManager;
import android.os.Build;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.locks.ReentrantLock;

import co.rh.id.lib.rx3_utils.subject.QueueSubject;
import io.reactivex.rxjava3.core.BackpressureStrategy;
import io.reactivex.rxjava3.core.Flowable;
import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.MainActivity;
import m.co.rh.id.a_personal_stuff.app.receiver.NotificationDeleteReceiver;
import m.co.rh.id.a_personal_stuff.base.dao.ItemDao;
import m.co.rh.id.a_personal_stuff.base.entity.AndroidNotification;
import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.repository.AndroidNotificationRepo;
import m.co.rh.id.a_personal_stuff.base.util.NotificationPermissionHelper;
import m.co.rh.id.a_personal_stuff.item_lending.dao.ItemLendingDao;
import m.co.rh.id.a_personal_stuff.item_lending.entity.ItemLending;
import m.co.rh.id.a_personal_stuff.item_lending.provider.component.ILendingNotificationHandler;
import m.co.rh.id.a_personal_stuff.item_reminder.dao.ItemReminderDao;
import m.co.rh.id.a_personal_stuff.item_reminder.entity.ItemReminder;
import m.co.rh.id.a_personal_stuff.item_reminder.provider.component.IItemReminderNotificationHandler;
import m.co.rh.id.a_personal_stuff.settings.provider.component.AppLockManager;
import m.co.rh.id.a_personal_stuff.settings.provider.component.SettingsSharedPreferences;
import m.co.rh.id.aprovider.Provider;

public class AppNotificationHandler implements IItemReminderNotificationHandler, ILendingNotificationHandler, AppLockManager.PendingIntentProcessor {
    static final String KEY_INT_REQUEST_ID = "KEY_INT_REQUEST_ID";
    /**
     * Widget tap-through extra (issue #27): the tapped alert row as the name
     * of an {@link InventoryStatsCalculator.AlertType}
     * ("EXPIRED"/"EXPIRING_SOON"/"LOW_STOCK"). Present on the PendingIntent
     * built by InventoryWidgetProvider.
     */
    public static final String KEY_STRING_WIDGET_ALERT_TYPE = "KEY_STRING_WIDGET_ALERT_TYPE";
    /**
     * Launcher-shortcut extra (issue #27): one of
     * {@link #WIDGET_SHORTCUT_NEW_ITEM} / {@link #WIDGET_SHORTCUT_SCAN_BARCODE}.
     * Present on the static shortcut intents declared in res/xml/shortcuts.xml.
     */
    public static final String KEY_STRING_WIDGET_SHORTCUT = "KEY_STRING_WIDGET_SHORTCUT";
    public static final String WIDGET_SHORTCUT_NEW_ITEM = "new_item";
    public static final String WIDGET_SHORTCUT_SCAN_BARCODE = "scan_barcode";
    /** Static shortcut ids in res/xml/shortcuts.xml (for reportShortcutUsed). */
    public static final String SHORTCUT_ID_ADD_ITEM = "add_item";
    public static final String SHORTCUT_ID_SCAN_BARCODE = "scan_barcode";
    public static final String CHANNEL_ID_INVENTORY_ALERT = "CHANNEL_ID_INVENTORY_ALERT";
    public static final String GROUP_KEY_INVENTORY_ALERT = "GROUP_KEY_INVENTORY_ALERT";

    private static final long DIGEST_REF_ID = 0;
    private static final int FIXED_DIGEST_NOTIFICATION_ID = (int) DIGEST_REF_ID;

    private final Context mAppContext;
    private final ExecutorService mExecutorService;
    private final AndroidNotificationRepo mAndroidNotificationRepo;
    private final ItemDao mItemDao;
    private final ItemReminderDao mItemReminderDao;
    private final ItemLendingDao mItemLendingDao;
    private ReentrantLock mLock;
    private QueueSubject<ItemReminder> mItemReminderSubject;
    private QueueSubject<ItemLending> mItemLendingSubject;
    private QueueSubject<Long> mInventoryAlertSubject;
    private QueueSubject<WidgetNav> mWidgetNavSubject;

    public AppNotificationHandler(Provider provider) {
        mAppContext = provider.getContext().getApplicationContext();
        mExecutorService = provider.get(ExecutorService.class);
        mAndroidNotificationRepo = provider.get(AndroidNotificationRepo.class);
        mItemDao = provider.get(ItemDao.class);
        mItemReminderDao = provider.get(ItemReminderDao.class);
        mItemLendingDao = provider.get(ItemLendingDao.class);
        mLock = new ReentrantLock();
        mItemReminderSubject = new QueueSubject<>();
        mItemLendingSubject = new QueueSubject<>();
        mInventoryAlertSubject = new QueueSubject<>();
        mWidgetNavSubject = new QueueSubject<>();
    }

    public void removeNotification(Intent intent) {
        Integer requestId = getRequestId(intent);
        if (requestId != null) {
            mExecutorService.execute(() ->
            {
                mLock.lock();
                mAndroidNotificationRepo.deleteNotificationByRequestId(requestId);
                mLock.unlock();
            });
        }
    }

    public void processNotification(@NonNull Intent intent) {
        // widget tap-through / launcher-shortcut branch (issue #27): keyed on
        // the dedicated extras, checked BEFORE the notification requestId
        // branch so a plain "open app" widget tap without extras falls
        // through harmlessly (no requestId, no widget extras → no-op)
        String shortcut = intent.getStringExtra(KEY_STRING_WIDGET_SHORTCUT);
        if (shortcut != null) {
            reportShortcutUsed(shortcut);
            mWidgetNavSubject.onNext(new WidgetNav(null, shortcut));
            return;
        }
        InventoryStatsCalculator.AlertType widgetAlertType =
                parseWidgetAlertType(intent.getStringExtra(KEY_STRING_WIDGET_ALERT_TYPE));
        if (widgetAlertType != null) {
            mWidgetNavSubject.onNext(new WidgetNav(widgetAlertType, null));
            return;
        }
        Integer requestId = getRequestId(intent);
        if (requestId != null) {
            mExecutorService.execute(() -> {
                mLock.lock();
                AndroidNotification androidNotification =
                        mAndroidNotificationRepo.findByRequestId(requestId);
                if (androidNotification != null) {
                    if (androidNotification.groupKey.equals(GROUP_KEY_ITEM_REMINDER)) {
                        ItemReminder itemReminder = mItemReminderDao.findItemReminderById(androidNotification.refId);
                        if (itemReminder != null) {
                            mItemReminderSubject.onNext(itemReminder);
                        }
                    } else if (androidNotification.groupKey.equals(GROUP_KEY_ITEM_LENDING_RETURN)) {
                        ItemLending itemLending = mItemLendingDao.findItemLendingById(androidNotification.refId);
                        if (itemLending != null) {
                            mItemLendingSubject.onNext(itemLending);
                        }
                    } else if (androidNotification.groupKey.equals(GROUP_KEY_INVENTORY_ALERT)) {
                        mInventoryAlertSubject.onNext((long) androidNotification.requestId);
                    }
                    // delete after process notification
                    mAndroidNotificationRepo.deleteNotification(androidNotification);
                }
                mLock.unlock();
            });
        }
    }

    private Integer getRequestId(Intent intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return intent.getSerializableExtra(KEY_INT_REQUEST_ID, Integer.class);
        }
        Serializable serializable = intent.getSerializableExtra(KEY_INT_REQUEST_ID);
        if (serializable instanceof Integer) {
            return (Integer) serializable;
        }
        return null;
    }

    @SuppressLint("MissingPermission") // NotificationPermissionHelper.canPostNotifications is the permission check
    @Override
    public void postItemReminderNotification(ItemReminder itemReminder) {
        if (!NotificationPermissionHelper.canPostNotifications(mAppContext)) {
            return;
        }
        mLock.lock();
        Future<Item> itemFuture = mExecutorService.submit(() -> mItemDao.findItemById(itemReminder.itemId));
        createItemReminderNotificationChannel(mAppContext);
        AndroidNotification androidNotification = new AndroidNotification();
        androidNotification.groupKey = GROUP_KEY_ITEM_REMINDER;
        androidNotification.refId = itemReminder.id;
        mAndroidNotificationRepo.insertNotification(androidNotification);
        Intent receiverIntent = new Intent(mAppContext, MainActivity.class);
        receiverIntent.putExtra(KEY_INT_REQUEST_ID, (Integer) androidNotification.requestId);
        int intentFlag = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            intentFlag = PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pendingIntent = PendingIntent.getActivity(mAppContext, androidNotification.requestId, receiverIntent,
                intentFlag);
        Intent deleteIntent = new Intent(mAppContext, NotificationDeleteReceiver.class);
        deleteIntent.putExtra(KEY_INT_REQUEST_ID, (Integer) androidNotification.requestId);
        PendingIntent deletePendingIntent = PendingIntent.getBroadcast(mAppContext, androidNotification.requestId, deleteIntent,
                intentFlag);
        Item item;
        try {
            item = itemFuture.get();
        } catch (Throwable t) {
            mAndroidNotificationRepo.deleteNotification(androidNotification);
            mLock.unlock();
            return;
        }

        String title = mAppContext.getString(R.string.notification_title_item_reminder_, item.name);
        String content = itemReminder.message;
        NotificationCompat.Builder builder = new NotificationCompat.Builder(mAppContext, CHANNEL_ID_ITEM_REMINDER)
                // VISIBILITY_SECRET: the notification is omitted from the
                // secure lockscreen entirely (only the system's collapsed
                // count shows), regardless of the device-wide
                // Show-all/Hide-sensitive setting — that setting governs
                // PRIVATE-level content only. Notification.visibility
                // already defaults to PRIVATE, so SECRET is what makes the
                // redaction guaranteed. Applies on every supported API
                // level (NotificationCompat maps it to
                // Notification.visibility; pre-26 has no channels).
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setSmallIcon(m.co.rh.id.a_personal_stuff.base.R.drawable.ic_notification_launcher)
                .setColorized(true)
                .setColor(ContextCompat.getColor(mAppContext, m.co.rh.id.a_personal_stuff.base.R.color.daynight_light_green_600_green_600))
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(new NotificationCompat.BigTextStyle()
                        .bigText(content))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setDeleteIntent(deletePendingIntent)
                .setGroup(GROUP_KEY_ITEM_REMINDER)
                .setAutoCancel(true);
        NotificationManagerCompat notificationManagerCompat = NotificationManagerCompat.from(mAppContext);
        notificationManagerCompat.notify(GROUP_KEY_ITEM_REMINDER,
                androidNotification.requestId,
                builder.build());
        mLock.unlock();
    }

    public Flowable<ItemReminder> getItemReminderFlow() {
        return Flowable.fromObservable(mItemReminderSubject, BackpressureStrategy.BUFFER);
    }

    @SuppressLint("MissingPermission") // NotificationPermissionHelper.canPostNotifications is the permission check
    @Override
    public void postItemLendingReturnNotification(ItemLending itemLending, ItemState itemState) {
        if (!NotificationPermissionHelper.canPostNotifications(mAppContext)) {
            return;
        }
        mLock.lock();
        createLendingReturnNotificationChannel(mAppContext);
        AndroidNotification androidNotification = new AndroidNotification();
        androidNotification.groupKey = GROUP_KEY_ITEM_LENDING_RETURN;
        androidNotification.refId = itemLending.id;
        mAndroidNotificationRepo.insertNotification(androidNotification);
        Intent receiverIntent = new Intent(mAppContext, MainActivity.class);
        receiverIntent.putExtra(KEY_INT_REQUEST_ID, (Integer) androidNotification.requestId);
        int intentFlag = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            intentFlag = PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pendingIntent = PendingIntent.getActivity(mAppContext, androidNotification.requestId, receiverIntent,
                intentFlag);
        Intent deleteIntent = new Intent(mAppContext, NotificationDeleteReceiver.class);
        deleteIntent.putExtra(KEY_INT_REQUEST_ID, (Integer) androidNotification.requestId);
        PendingIntent deletePendingIntent = PendingIntent.getBroadcast(mAppContext, androidNotification.requestId, deleteIntent,
                intentFlag);

        String title = mAppContext.getString(R.string.notification_title_item_lending_return_, itemState.getItemName());
        // the borrower identifies the open lending at a glance, mirroring how
        // the reminder notification surfaces its message
        String content = itemLending.borrowerName;
        NotificationCompat.Builder builder = new NotificationCompat.Builder(mAppContext, CHANNEL_ID_ITEM_LENDING_RETURN)
                // VISIBILITY_SECRET: the notification is omitted from the
                // secure lockscreen entirely (only the system's collapsed
                // count shows), regardless of the device-wide
                // Show-all/Hide-sensitive setting — that setting governs
                // PRIVATE-level content only. Notification.visibility
                // already defaults to PRIVATE, so SECRET is what makes the
                // redaction guaranteed. Applies on every supported API
                // level (NotificationCompat maps it to
                // Notification.visibility; pre-26 has no channels).
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setSmallIcon(m.co.rh.id.a_personal_stuff.base.R.drawable.ic_notification_launcher)
                .setColorized(true)
                .setColor(ContextCompat.getColor(mAppContext, m.co.rh.id.a_personal_stuff.base.R.color.daynight_light_green_600_green_600))
                .setContentTitle(title)
                .setContentText(content)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setDeleteIntent(deletePendingIntent)
                .setGroup(GROUP_KEY_ITEM_LENDING_RETURN)
                .setAutoCancel(true);
        NotificationManagerCompat notificationManagerCompat = NotificationManagerCompat.from(mAppContext);
        notificationManagerCompat.notify(GROUP_KEY_ITEM_LENDING_RETURN,
                androidNotification.requestId,
                builder.build());
        mLock.unlock();
    }

    public Flowable<ItemLending> getItemLendingFlow() {
        return Flowable.fromObservable(mItemLendingSubject, BackpressureStrategy.BUFFER);
    }

    public Flowable<Long> getInventoryAlertFlow() {
        return Flowable.fromObservable(mInventoryAlertSubject, BackpressureStrategy.BUFFER);
    }

    /**
     * Widget tap-through / launcher-shortcut navigation requests (issue #27),
     * published by {@link #processNotification(Intent)} when an intent carries
     * {@link #KEY_STRING_WIDGET_ALERT_TYPE} or {@link #KEY_STRING_WIDGET_SHORTCUT}.
     * HomePage subscribes and performs the navigation — like the other queue
     * flows here, processNotification has no navigator, and the QueueSubject
     * replay preserves cold-start ordering (MainActivity.onCreate runs before
     * HomePage exists to subscribe).
     */
    public Flowable<WidgetNav> getWidgetNavFlow() {
        return Flowable.fromObservable(mWidgetNavSubject, BackpressureStrategy.BUFFER);
    }

    private static InventoryStatsCalculator.AlertType parseWidgetAlertType(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return InventoryStatsCalculator.AlertType.valueOf(raw);
        } catch (IllegalArgumentException e) {
            // unknown extra value (stale intent from an older build): no-op
            return null;
        }
    }

    private void reportShortcutUsed(String shortcutExtra) {
        // optional usage signal for the launcher's shortcut ranking; a
        // telemetry failure must never break the navigation
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) {
            return;
        }
        String shortcutId;
        if (WIDGET_SHORTCUT_NEW_ITEM.equals(shortcutExtra)) {
            shortcutId = SHORTCUT_ID_ADD_ITEM;
        } else if (WIDGET_SHORTCUT_SCAN_BARCODE.equals(shortcutExtra)) {
            shortcutId = SHORTCUT_ID_SCAN_BARCODE;
        } else {
            return;
        }
        try {
            ShortcutManager shortcutManager =
                    mAppContext.getSystemService(ShortcutManager.class);
            if (shortcutManager != null) {
                shortcutManager.reportShortcutUsed(shortcutId);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Navigation request raised by a home-screen widget tap or a launcher
     * shortcut (issue #27). Exactly one of the two selectors is non-null.
     */
    public static class WidgetNav {
        /** Nullable — the tapped widget alert row. */
        public final InventoryStatsCalculator.AlertType alertType;
        /** Nullable — one of the WIDGET_SHORTCUT_* kinds. */
        public final String shortcut;

        WidgetNav(InventoryStatsCalculator.AlertType alertType, String shortcut) {
            this.alertType = alertType;
            this.shortcut = shortcut;
        }
    }

    @SuppressLint("MissingPermission") // NotificationPermissionHelper.canPostNotifications is the permission check
    public void postInventoryDigestNotification(boolean includeExpiry, boolean includeLowStock,
                                                InventoryStatsCalculator.AlertSummary alertSummary, Date now,
                                                int maxNames) {
        if (!NotificationPermissionHelper.canPostNotifications(mAppContext)) {
            return;
        }
        mLock.lock();
        createInventoryAlertNotificationChannel(mAppContext);
        // replace the previous digest so rows/notifications do not accumulate daily
        List<AndroidNotification> priorDigests = mAndroidNotificationRepo
                .findAllByGroupTagAndRefId(GROUP_KEY_INVENTORY_ALERT, DIGEST_REF_ID);
        if (!priorDigests.isEmpty()) {
            mAndroidNotificationRepo.deleteByGroupTagAndRefId(GROUP_KEY_INVENTORY_ALERT, DIGEST_REF_ID);
            NotificationManagerCompat.from(mAppContext).cancel(GROUP_KEY_INVENTORY_ALERT,
                    FIXED_DIGEST_NOTIFICATION_ID);
        }
        List<String> lines = buildDigestLines(includeExpiry, includeLowStock, alertSummary, now, maxNames);
        if (lines.isEmpty()) {
            mLock.unlock();
            return;
        }
        AndroidNotification androidNotification = new AndroidNotification();
        androidNotification.groupKey = GROUP_KEY_INVENTORY_ALERT;
        androidNotification.refId = DIGEST_REF_ID;
        mAndroidNotificationRepo.insertNotification(androidNotification);
        Intent receiverIntent = new Intent(mAppContext, MainActivity.class);
        receiverIntent.putExtra(KEY_INT_REQUEST_ID, (Integer) androidNotification.requestId);
        // the fixed request code reuses one PendingIntent across digests,
        // so UPDATE_CURRENT is required to refresh the requestId extra
        int intentFlag = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            intentFlag = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pendingIntent = PendingIntent.getActivity(mAppContext, FIXED_DIGEST_NOTIFICATION_ID, receiverIntent,
                intentFlag);
        Intent deleteIntent = new Intent(mAppContext, NotificationDeleteReceiver.class);
        deleteIntent.putExtra(KEY_INT_REQUEST_ID, (Integer) androidNotification.requestId);
        PendingIntent deletePendingIntent = PendingIntent.getBroadcast(mAppContext, FIXED_DIGEST_NOTIFICATION_ID, deleteIntent,
                intentFlag);
        // distinct affected items: expiringItems includes expired items and
        // may overlap with lowStockItems
        Set<Long> affectedItemIds = new LinkedHashSet<>();
        if (includeExpiry) {
            for (Item item : alertSummary.expiringItems) {
                affectedItemIds.add(item.id);
            }
        }
        if (includeLowStock) {
            for (Item item : alertSummary.lowStockItems) {
                affectedItemIds.add(item.id);
            }
        }
        int affectedCount = affectedItemIds.size();
        String title = mAppContext.getString(R.string.notification_title_inventory_alert_, affectedCount);
        String content = TextUtils.join("\n", lines);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(mAppContext, CHANNEL_ID_INVENTORY_ALERT)
                // VISIBILITY_SECRET: the notification is omitted from the
                // secure lockscreen entirely (only the system's collapsed
                // count shows), regardless of the device-wide
                // Show-all/Hide-sensitive setting — that setting governs
                // PRIVATE-level content only. Notification.visibility
                // already defaults to PRIVATE, so SECRET is what makes the
                // redaction guaranteed. Applies on every supported API
                // level (NotificationCompat maps it to
                // Notification.visibility; pre-26 has no channels).
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setSmallIcon(m.co.rh.id.a_personal_stuff.base.R.drawable.ic_notification_launcher)
                .setColorized(true)
                .setColor(ContextCompat.getColor(mAppContext, m.co.rh.id.a_personal_stuff.base.R.color.daynight_light_green_600_green_600))
                .setContentTitle(title)
                .setContentText(content)
                .setStyle(new NotificationCompat.BigTextStyle()
                        .bigText(content))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(pendingIntent)
                .setDeleteIntent(deletePendingIntent)
                .setGroup(GROUP_KEY_INVENTORY_ALERT)
                .setAutoCancel(true);
        NotificationManagerCompat notificationManagerCompat = NotificationManagerCompat.from(mAppContext);
        notificationManagerCompat.notify(GROUP_KEY_INVENTORY_ALERT,
                FIXED_DIGEST_NOTIFICATION_ID,
                builder.build());
        mLock.unlock();
    }

    /**
     * Builds the digest notification lines, capping the item names listed in
     * each section at {@code maxNames} (non-positive falls back to
     * {@link SettingsSharedPreferences#DEFAULT_DIGEST_MAX_NAMES}; the actual
     * cap comes from the {@code digestMaxNames} setting, read by the caller
     * {@code AlertDigestWorker} so the digest cap keeps flowing through the
     * existing caller-owned parameter).
     */
    private List<String> buildDigestLines(boolean includeExpiry, boolean includeLowStock,
                                          InventoryStatsCalculator.AlertSummary alertSummary, Date now,
                                          int maxNames) {
        int effectiveMaxNames = maxNames < 1 ? SettingsSharedPreferences.DEFAULT_DIGEST_MAX_NAMES : maxNames;
        List<String> lines = new ArrayList<>();
        if (includeExpiry) {
            List<String> expiredNames = new ArrayList<>();
            List<String> expiringNames = new ArrayList<>();
            for (Item item : alertSummary.expiringItems) {
                if (item.expiredDateTime == null) {
                    continue;
                }
                if (!item.expiredDateTime.after(now)) {
                    if (expiredNames.size() < effectiveMaxNames) {
                        expiredNames.add(item.name);
                    }
                } else {
                    if (expiringNames.size() < effectiveMaxNames) {
                        expiringNames.add(item.name);
                    }
                }
            }
            if (!expiredNames.isEmpty()) {
                lines.add(mAppContext.getString(R.string.notification_expired_,
                        TextUtils.join(", ", expiredNames)));
            }
            if (!expiringNames.isEmpty()) {
                lines.add(mAppContext.getString(R.string.notification_expiring_soon_,
                        TextUtils.join(", ", expiringNames)));
            }
        }
        if (includeLowStock) {
            List<String> lowStockNames = new ArrayList<>();
            for (Item item : alertSummary.lowStockItems) {
                if (lowStockNames.size() < effectiveMaxNames) {
                    lowStockNames.add(mAppContext.getString(R.string.notification_low_stock_item_,
                            item.name, item.minAmount));
                } else {
                    break;
                }
            }
            if (!lowStockNames.isEmpty()) {
                lines.add(mAppContext.getString(R.string.notification_low_stock_,
                        TextUtils.join(", ", lowStockNames)));
            }
        }
        return lines;
    }

    private void createInventoryAlertNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            CharSequence name = context.getString(R.string.notification_name_inventory_alert);
            String description = context.getString(R.string.notification_description_inventory_alert);
            int importance = NotificationManager.IMPORTANCE_DEFAULT;
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID_INVENTORY_ALERT,
                    name, importance);
            channel.setDescription(description);
            // NOTE: channel-level lockscreen visibility is ignored by stock
            // AOSP (lockscreenVisibility is stripped at creation and never
            // updated for existing channels) — the lockscreen policy is set
            // on the notification builders (VISIBILITY_SECRET) instead.

            NotificationManager notificationManager = context.getSystemService(NotificationManager.class);
            notificationManager.createNotificationChannel(channel);
        }
    }
}
