package com.ahmed.masrofy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** One notification per detected spend, with a one-tap yes / no. */
final class Notifier {
    static final String CHANNEL = "sms_spend";

    static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null || nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "رسائل المصاريف", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("مصاريفي بيسألك لو الرسالة دي مصروف قبل ما يسجله");
        nm.createNotificationChannel(ch);
    }

    static void show(Context c, SmsParser.Draft d) {
        ensureChannel(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        Intent open = new Intent(c, MainActivity.class);
        open.putExtra("smsId", d.id);
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent openPi = PendingIntent.getActivity(c, d.id.hashCode(), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent yes = new Intent(c, MainActivity.class);
        yes.putExtra("smsYes", d.id);
        yes.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent yesPi = PendingIntent.getActivity(c, d.id.hashCode() + 1, yes,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent no = new Intent(c, SmsReceiver.class);
        no.setAction(SmsReceiver.ACTION_DISMISS);
        no.putExtra("id", d.id);
        PendingIntent noPi = PendingIntent.getBroadcast(c, d.id.hashCode() + 2, no,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CHANNEL)
                : new Notification.Builder(c);
        boolean income = "income".equals(d.kind);
        b.setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle((income ? "وصلك " : "صرفت ") + SmsParser.trim(d.amount) + " ج.م؟")
                .setContentText(d.summary())
                .setStyle(new Notification.BigTextStyle().bigText(d.summary()))
                .setContentIntent(openPi)
                .setAutoCancel(true)
                .setDefaults(Notification.DEFAULT_ALL)
                .addAction(new Notification.Action.Builder(null, income ? "أيوه، سجّله دخل" : "أيوه، سجّله", yesPi).build())
                .addAction(new Notification.Action.Builder(null, "لأ", noPi).build());
        try {
            nm.notify(d.id.hashCode(), b.build());
        } catch (SecurityException ignored) {
            // notification permission not granted yet
        }
    }

    private Notifier() {
    }
}
