package com.gathin.tvhome;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.view.View;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * MUIS times as a HomeWidget: one daily data.gov.sg month fetch on a background thread,
 * disk cache, local estimate when a date is missing. Never blank. Countdown ticks every minute.
 */
final class PrayerWidget implements HomeWidget {

    private static final Executor IO = Executors.newSingleThreadExecutor();
    private static final int TIMEOUT_MS = 10_000;
    private static final int MAX_BODY = 120_000;

    private final Context context;
    private final Widgets widgets;
    private final View card;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final File file;
    private boolean homeVisible;
    private boolean fetching;
    private boolean mediaPlaying;
    private boolean hasData;
    private Prayer.Day today;
    private Prayer.Day tomorrow;
    private final Runnable tick = this::onTick;
    private final Runnable fetchTick = this::refresh;

    PrayerWidget(Context context, Widgets widgets) {
        this.context = context.getApplicationContext();
        this.widgets = widgets;
        this.file = new File(this.context.getFilesDir(), Prayer.FILE);
        View inflated;
        try {
            inflated = PrayerCard.inflate(context, true);
        } catch (RuntimeException e) {
            inflated = WeatherCard.goneStub(context);
        }
        card = inflated;
        apply(dayFromCache(System.currentTimeMillis()));
    }

    @Override
    public String id() {
        return "prayer";
    }

    @Override
    public View view() {
        return card;
    }

    @Override
    public long refreshMs() {
        return Prayer.REFRESH_MS;
    }

    @Override
    public boolean hasContent() {
        return hasData && !mediaPlaying;
    }

    @Override
    public void setHomeVisible(boolean visible) {
        homeVisible = visible;
        handler.removeCallbacks(tick);
        handler.removeCallbacks(fetchTick);
        if (visible) {
            onTick();
            refresh();
        }
    }

    @Override
    public void setMediaPlaying(boolean playing) {
        mediaPlaying = playing;
        if (widgets != null) widgets.applySlot();
    }

    private void onTick() {
        long now = System.currentTimeMillis();
        apply(dayFromCache(now));
        if (homeVisible) {
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, Prayer.MINUTE_MS);
        }
    }

    private void refresh() {
        if (!homeVisible || fetching) return;
        fetching = true;
        IO.execute(() -> {
            try {
                fetchMonth();
            } catch (RuntimeException ignored) {
            }
            handler.post(() -> {
                fetching = false;
                apply(dayFromCache(System.currentTimeMillis()));
                if (homeVisible) {
                    handler.removeCallbacks(fetchTick);
                    handler.postDelayed(fetchTick, Prayer.REFRESH_MS);
                }
            });
        });
    }

    private void fetchMonth() {
        long now = System.currentTimeMillis();
        Prayer.Cache cache = Prayer.load(file);
        if (Prayer.fresh(cache, now)) return;
        String start = cache != null ? cache.start : null;
        if (start == null) {
            List<Prayer.Day> first = Prayer.parse(get(Prayer.startUrl()));
            if (!first.isEmpty()) start = first.get(0).date;
        }
        if (start == null) start = "2024-01-01";
        Calendar c = Calendar.getInstance(Prayer.SGT);
        c.setTimeInMillis(now);
        int year = c.get(Calendar.YEAR), month = c.get(Calendar.MONTH) + 1;
        String body = get(Prayer.monthUrl(start, year, month));
        List<Prayer.Day> monthDays = Prayer.parse(body);
        String prefix = String.format(java.util.Locale.ROOT, "%04d-%02d", year, month);
        if (body != null && (monthDays.isEmpty() || !monthDays.get(0).date.startsWith(prefix))) {
            List<Prayer.Day> first = Prayer.parse(get(Prayer.startUrl()));
            if (!first.isEmpty()) {
                start = first.get(0).date;
                body = get(Prayer.monthUrl(start, year, month));
                monthDays = Prayer.parse(body);
            }
        }
        List<Prayer.Day> keep = new ArrayList<>();
        if (cache != null) {
            for (Prayer.Day d : cache.days) {
                if (monthDays.isEmpty() || !d.date.startsWith(prefix)) keep.add(d);
            }
        }
        keep.addAll(monthDays);
        try {
            Prayer.save(file, new Prayer.Cache(start, now, keep));
        } catch (Exception ignored) {
        }
    }

    private Prayer.Day dayFromCache(long now) {
        Prayer.Cache cache = Prayer.load(file);
        List<Prayer.Day> days = cache != null ? cache.days : new ArrayList<Prayer.Day>();
        String todayDate = Prayer.todayDate(now);
        today = Prayer.dayFor(days, todayDate);
        tomorrow = Prayer.dayFor(days, Prayer.plusDays(todayDate, 1));
        return today;
    }

    private void apply(Prayer.Day day) {
        try {
            boolean h24 = DateFormat.is24HourFormat(context);
            Prayer.Next next = Prayer.next(today, tomorrow, Prayer.nowMinutes(System.currentTimeMillis()));
            PrayerCard.bind(card, day, next, true, h24);
            hasData = card.getVisibility() == View.VISIBLE;
        } catch (RuntimeException e) {
            hasData = false;
        }
        if (widgets != null) widgets.applySlot();
    }

    private static String get(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) URI.create(url).toURL().openConnection();
            c.setConnectTimeout(TIMEOUT_MS);
            c.setReadTimeout(TIMEOUT_MS);
            c.setUseCaches(true);
            c.setRequestProperty("User-Agent", "CleanYourTV-Glass/prayer (daily MUIS cache)");
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[2048];
                int n, total = 0;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    if (total > MAX_BODY) return null;
                    out.write(buf, 0, n);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
