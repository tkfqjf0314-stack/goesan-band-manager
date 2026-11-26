package com.ktgoesan.band;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * 사전예약 알람 저장소 — 앱이 꺼져 있어도 울리도록 AlarmManager 에 걸어 둔 예약을
 * SharedPreferences 에 남겨 두고, 재부팅·앱 업데이트 뒤에 다시 건다.
 *
 * <p>항목 하나 = {at(ms), code, date(YYYY-MM-DD), time(HH:MM), title, body}</p>
 */
final class AlarmStore {

    private static final String PREF = "kt_band_alarms";
    private static final String KEY = "list";

    private AlarmStore() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 예약 시각·제목·본문을 넣고 그 항목의 알람 코드를 돌려준다. 시각을 못 읽으면 0 */
    static int schedule(Context c, String date, String time, String title, String body) {
        long at = parseAt(date, time);
        if (at <= 0) return 0;
        int code = (int) (at / 1000L % 2000000000L);
        JSONObject item = new JSONObject();
        try {
            item.put("at", at);
            item.put("code", code);
            item.put("date", date == null ? "" : date);
            item.put("time", time == null ? "" : time);
            item.put("title", title == null ? "" : title);
            item.put("body", body == null ? "" : body);
        } catch (Exception ignored) {
        }
        JSONArray list = read(c);
        JSONArray out = new JSONArray();
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            // 같은 시각·같은 제목은 한 번만
            if (o.optLong("at") == at && o.optString("title").equals(item.optString("title"))) continue;
            out.put(o);
        }
        out.put(item);
        write(c, out);
        AlarmScheduler.set(c, at, code, title, body);
        return code;
    }

    /** 이미 지난 예약은 목록에서 지운다 */
    static void prune(Context c) {
        JSONArray list = read(c);
        JSONArray out = new JSONArray();
        long now = System.currentTimeMillis() - 60L * 60L * 1000L;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o != null && o.optLong("at") >= now) out.put(o);
        }
        write(c, out);
    }

    /** 재부팅·앱 업데이트 뒤 — 남아 있는 예약을 모두 다시 건다 */
    static void rescheduleAll(Context c) {
        prune(c);
        JSONArray list = read(c);
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            long at = o.optLong("at");
            if (at <= System.currentTimeMillis()) continue;
            AlarmScheduler.set(c, at, o.optInt("code"), o.optString("title"), o.optString("body"));
        }
    }

    private static JSONArray read(Context c) {
        try {
            String raw = prefs(c).getString(KEY, "[]");
            return new JSONArray(raw == null ? "[]" : raw);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static void write(Context c, JSONArray list) {
        try {
            prefs(c).edit().putString(KEY, list.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    /** 'YYYY-MM-DD' + 'HH:MM' → epoch ms (기기 시간대). */
    static long parseAt(String date, String time) {
        try {
            String d = date == null ? "" : date.trim();
            String t = time == null ? "" : time.trim();
            if (d.isEmpty()) return 0;
            String[] dp = d.split("-");
            if (dp.length < 3) return 0;
            int year = Integer.parseInt(dp[0]);
            int month = Integer.parseInt(dp[1]);
            int day = Integer.parseInt(dp[2]);
            int hour = 9, minute = 0;
            if (!t.isEmpty()) {
                String[] tp = t.split(":");
                if (tp.length >= 2) {
                    hour = Integer.parseInt(tp[0]);
                    minute = Integer.parseInt(tp[1]);
                }
            }
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.YEAR, year);
            cal.set(Calendar.MONTH, month - 1);
            cal.set(Calendar.DAY_OF_MONTH, day);
            cal.set(Calendar.HOUR_OF_DAY, hour);
            cal.set(Calendar.MINUTE, minute);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            return cal.getTimeInMillis();
        } catch (Exception e) {
            return 0;
        }
    }

    static String stamp(long at) {
        return new SimpleDateFormat("M월 d일 HH:mm", Locale.KOREA).format(new Date(at));
    }
}
