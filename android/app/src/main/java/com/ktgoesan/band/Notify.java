package com.ktgoesan.band;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** 폰 상단 알림 — 앱이 열려 있을 때의 알림과, 사전예약 시각에 울리는 알람이 같은 채널을 쓴다. */
final class Notify {

    static final String CHANNEL_NOW = "band_now";
    static final String CHANNEL_ALARM = "band_alarm";

    private Notify() {
    }

    static void createChannels(Context c) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel now = new NotificationChannel(
                CHANNEL_NOW, "새 소식 · 알림", NotificationManager.IMPORTANCE_HIGH);
        now.setDescription("직원 활동 소식");
        NotificationChannel alarm = new NotificationChannel(
                CHANNEL_ALARM, "사전예약 알람", NotificationManager.IMPORTANCE_MAX);
        alarm.setDescription("사전예약 시각 알람");
        alarm.enableVibration(true);
        nm.createNotificationChannel(now);
        nm.createNotificationChannel(alarm);
    }

    static void show(Context c, String channel, int id, String title, String body) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        createChannels(c);
        Intent open = new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(c, id, open, flags);

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            b = new Notification.Builder(c, channel);
        } else {
            b = new Notification.Builder(c);
            b.setPriority(Notification.PRIORITY_HIGH);
        }
        b.setSmallIcon(R.drawable.ic_stat_band)
                .setContentTitle(title == null || title.trim().isEmpty() ? "괴산점 가망고객" : title)
                .setContentText(body == null ? "" : body)
                .setStyle(new Notification.BigTextStyle().bigText(body == null ? "" : body))
                .setAutoCancel(true)
                .setContentIntent(pi);
        nm.notify(id, b.build());
    }
}
