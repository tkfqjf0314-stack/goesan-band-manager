package com.ktgoesan.band;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 사전예약 시각이 되면 폰 상단 알람을 띄운다(앱이 꺼져 있어도 울린다). */
public class AlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String title = intent == null ? "" : intent.getStringExtra("title");
        String body = intent == null ? "" : intent.getStringExtra("body");
        if (title == null || title.trim().isEmpty()) title = "⏰ 사전예약 알람";
        int id = (int) (System.currentTimeMillis() % 100000);
        try {
            Notify.show(context, Notify.CHANNEL_ALARM, id, title, body);
        } catch (Exception ignored) {
        }
        try {
            AlarmStore.prune(context);
        } catch (Exception ignored) {
        }
    }
}
