package com.example.wordcard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public class MainActivity extends Activity {
    private static final long DAY = 86400000L;
    private static final int REQ_PICK_TXT = 1001;

    private static final int C_PRIMARY = 0xFF4F6EF7;
    private static final int C_PRIMARY_DARK = 0xFF3550C4;
    private static final int C_BG = 0xFFF4F6FB;
    private static final int C_CARD = 0xFFFFFFFF;
    private static final int C_TEXT = 0xFF1F2937;
    private static final int C_TEXT2 = 0xFF6B7280;
    private static final int C_LINE = 0xFFE5E7EB;
    private static final int C_GREEN = 0xFF0FA47A;
    private static final int C_AMBER = 0xFFE0930B;
    private static final int C_RED = 0xFFE5484D;
    private static final int C_SOFT_BLUE = 0xFFEAF0FF;

    private SharedPreferences prefs;
    private MediaPlayer mediaPlayer;
    private File voiceDir;
    private LinearLayout content;
    private TextView subTitle;
    private final TextView[] navViews = new TextView[5];
    private String tab = "today";
    private Session session;
    private AppState state;
    private ArrayList<Word> pendingImport;
    private String pendingImportName;

    static class Word {
        String id, word, phonetic, meaning, example;
        Word(String id, String w, String p, String m, String e) {
            this.id = id; this.word = w; this.phonetic = p; this.meaning = m; this.example = e;
        }
    }
    static class Prog {
        double ef;
        int reps, interval, lapses;
        long due, lastReview;
        Prog() { this.ef = 2.5; this.reps = 0; this.interval = 0; this.lapses = 0; this.due = 0; this.lastReview = 0; }
    }
    static class Deck {
        String id, name;
        ArrayList<Word> words = new ArrayList<Word>();
        Deck(String id, String name) { this.id = id; this.name = name; }
    }
    static class Session {
        String type;
        ArrayList<Word> queue = new ArrayList<Word>();
        int pos = 0;
        boolean revealed = false;
        HashMap<String, Integer> grades = new HashMap<String, Integer>();
        int again = 0, good = 0, known = 0;
        Session(String type) { this.type = type; }
    }
    static class AppState {
        ArrayList<Deck> decks = new ArrayList<Deck>();
        String activeDeckId = "core";
        HashMap<String, Prog> progress = new HashMap<String, Prog>();
        HashMap<String, int[]> stats = new HashMap<String, int[]>();
        int dailyNew = 10;
        String accent = "us";
        float speechRate = 1.0f;
    }
    interface InputCallback { void onInput(String value); }

    private static final String[][] SAMPLE = {
        {"abandon", "/əˈbændən/", "v. 放弃；抛弃", "He had to abandon the plan."},
        {"benefit", "/ˈbenɪfɪt/", "n. 益处 v. 受益", "Exercise benefits health."},
        {"campaign", "/kæmˈpeɪn/", "n. 运动；战役", "They launched a campaign."},
        {"decline", "/dɪˈklaɪn/", "v./n. 下降；婉拒", "Sales declined sharply."},
        {"efficient", "/ɪˈfɪʃnt/", "adj. 高效的", "We need an efficient method."},
        {"figure", "/ˈfɪɡə/", "n. 数字；人物 v. 弄明白", "Can you figure it out?"},
        {"generate", "/ˈdʒenəreɪt/", "v. 产生；生成", "Solar panels generate power."},
        {"hesitate", "/ˈhezɪteɪt/", "v. 犹豫", "Don't hesitate to ask."},
        {"identify", "/aɪˈdentɪfaɪ/", "v. 识别；确认", "Identify the main problem."},
        {"justify", "/ˈdʒʌstɪfaɪ/", "v. 证明…正当", "How do you justify this?"},
        {"maintain", "/meɪnˈteɪn/", "v. 维持；保养", "Maintain a healthy diet."},
        {"neglect", "/nɪɡˈlekt/", "v. 忽视；疏忽", "Don't neglect your health."},
        {"obtain", "/əbˈteɪn/", "v. 获得", "You can obtain a visa here."},
        {"participate", "/pɑːˈtɪsɪpeɪt/", "v. 参加", "Participate in the discussion."},
        {"quality", "/ˈkwɒləti/", "n. 质量；品质", "Quality matters more."},
        {"reduce", "/rɪˈdjuːs/", "v. 减少", "We must reduce waste."},
        {"significant", "/sɪɡˈnɪfɪkənt/", "adj. 重要的；显著的", "A significant change."},
        {"tremendous", "/trəˈmendəs/", "adj. 巨大的；极好的", "A tremendous effort."},
        {"ultimate", "/ˈʌltɪmət/", "adj. 最终的 n. 极限", "The ultimate goal."},
        {"welfare", "/ˈwelfeə/", "n. 福利；福祉", "Social welfare."}
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("wordcard", MODE_PRIVATE);
        state = load();
        voiceDir = new File(getCacheDir(), "voice");
        if (!voiceDir.exists()) voiceDir.mkdirs();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);
        root.addView(buildHeader());

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(C_BG);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dip(16), dip(16), dip(16), dip(16));
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(buildNav());
        setContentView(root);
        save();
        render();
    }

    private View buildHeader() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{C_PRIMARY, C_PRIMARY_DARK});
        h.setBackground(gd);
        h.setPadding(dip(20), dip(22), dip(20), dip(22));
        TextView t = new TextView(this);
        t.setText("词卡");
        t.setTextColor(Color.WHITE);
        t.setTextSize(24);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        h.addView(t);
        subTitle = new TextView(this);
        subTitle.setTextColor(0xCCFFFFFF);
        subTitle.setTextSize(13);
        h.addView(subTitle);
        return h;
    }

    private View buildNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(Color.WHITE);
        nav.setPadding(dip(4), dip(8), dip(4), dip(8));
        String[] keys = {"today", "study", "review", "deck", "stats"};
        String[] labels = {"今日", "背新词", "复习", "词库", "统计"};
        for (int i = 0; i < keys.length; i++) {
            final String k = keys[i];
            TextView v = new TextView(this);
            v.setText(labels[i]);
            v.setTextSize(12);
            v.setGravity(Gravity.CENTER);
            v.setPadding(dip(4), dip(10), dip(4), dip(10));
            v.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            v.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) {
                    if (!k.equals("study") && !k.equals("review")) session = null;
                    tab = k;
                    render();
                }
            });
            navViews[i] = v;
            nav.addView(v);
        }
        return nav;
    }

    @Override
    protected void onDestroy() {
        releasePlayer();
        super.onDestroy();
    }

    private void releasePlayer() {
        if (mediaPlayer != null) {
            try { if (mediaPlayer.isPlaying()) mediaPlayer.stop(); } catch (Exception ignored) { }
            try { mediaPlayer.release(); } catch (Exception ignored) { }
            mediaPlayer = null;
        }
    }

    // ---------- 自建发音：网络获取真人音频 + 本地缓存 + MediaPlayer 播放 ----------

    // 缓存文件名：按文本 + 口音生成，避免英美音混用
    private File voiceFile(String text, String accent) {
        String name = "v_" + accent + "_" + md5(text) + ".mp3";
        return new File(voiceDir, name);
    }

    private String md5(String s) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] bytes = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return "n" + Math.abs(s.hashCode());
        }
    }

    private void speak(final String s) {
        if (s == null || s.trim().isEmpty()) return;
        final String text = s.trim();
        final String accent = state.accent;
        File cached = voiceFile(text, accent);
        if (cached.exists() && cached.length() > 100) {
            playFile(cached);
            return;
        }
        toast("正在获取发音…");
        new Thread(new Runnable() {
            @Override public void run() {
                byte[] data = fetchVoice(text, accent);
                if (data != null) {
                    File f = voiceFile(text, accent);
                    try {
                        FileOutputStream fos = new FileOutputStream(f);
                        fos.write(data);
                        fos.close();
                        final File ready = f;
                        runOnUiThread(new Runnable() {
                            @Override public void run() { playFile(ready); }
                        });
                        return;
                    } catch (Exception ignored) { }
                }
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        toast("发音获取失败，请检查网络后重试");
                    }
                });
            }
        }).start();
    }

    // 从网络获取真人发音 MP3；有道公开词典发音接口，英式 type=1 / 美式 type=2
    private byte[] fetchVoice(String text, String accent) {
        HttpURLConnection conn = null;
        try {
            String type = "uk".equals(accent) ? "1" : "2";
            String url = "https://dict.youdao.com/dictvoice?audio="
                    + URLEncoder.encode(text, "UTF-8") + "&type=" + type;
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            conn.setRequestMethod("GET");
            conn.setDoInput(true);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            InputStream is = conn.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            is.close();
            byte[] data = bos.toByteArray();
            return data.length > 100 ? data : null;
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private void playFile(File f) {
        try {
            releasePlayer();
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(f.getAbsolutePath());
            mediaPlayer.prepare();
            applyRate(mediaPlayer);
            mediaPlayer.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer mp) { releasePlayer(); }
            });
            mediaPlayer.start();
        } catch (Exception e) {
            toast("播放失败：" + e.getMessage());
            releasePlayer();
        }
    }

    private void applyRate(MediaPlayer mp) {
        if (mp == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 23) {
                PlaybackParams pp = new PlaybackParams();
                pp.setSpeed(state.speechRate);
                mp.setPlaybackParams(pp);
            }
        } catch (Exception ignored) { }
    }

    // 估算已缓存发音数量
    private int cachedVoiceCount() {
        if (voiceDir == null || !voiceDir.exists()) return 0;
        File[] fs = voiceDir.listFiles();
        return fs == null ? 0 : fs.length;
    }

    private int dip(int dp) { return (int) (dp * getResources().getDisplayMetrics().density); }

    private AppState defaults() {
        AppState s = new AppState();
        Deck d = new Deck("core", "核心词汇 20");
        for (int i = 0; i < SAMPLE.length; i++) {
            String[] a = SAMPLE[i];
            d.words.add(new Word("c" + (i + 1), a[0], a[1], a[2], a[3]));
        }
        s.decks.add(d);
        s.activeDeckId = "core";
        return s;
    }

    private AppState load() {
        try {
            String raw = prefs.getString("state", null);
            if (raw != null) return fromJson(new JSONObject(raw));
        } catch (Exception e) { }
        return defaults();
    }
    private void save() {
        try { prefs.edit().putString("state", toJson(state).toString()).apply(); }
        catch (Exception e) { toast("保存失败：" + e.getMessage()); }
    }

    private JSONObject toJson(AppState s) throws Exception {
        JSONObject o = new JSONObject();
        o.put("version", 1);
        o.put("activeDeckId", s.activeDeckId);
        JSONArray da = new JSONArray();
        for (Deck d : s.decks) {
            JSONObject dj = new JSONObject();
            dj.put("id", d.id); dj.put("name", d.name);
            JSONArray wa = new JSONArray();
            for (Word w : d.words) {
                JSONObject wj = new JSONObject();
                wj.put("id", w.id); wj.put("word", w.word); wj.put("phonetic", w.phonetic);
                wj.put("meaning", w.meaning); wj.put("example", w.example);
                wa.put(wj);
            }
            dj.put("words", wa); da.put(dj);
        }
        o.put("decks", da);
        JSONObject pj = new JSONObject();
        for (Map.Entry<String, Prog> e : s.progress.entrySet()) {
            Prog p = e.getValue(); JSONObject x = new JSONObject();
            x.put("ef", p.ef); x.put("reps", p.reps); x.put("interval", p.interval);
            x.put("lapses", p.lapses); x.put("due", p.due); x.put("lastReview", p.lastReview);
            pj.put(e.getKey(), x);
        }
        o.put("progress", pj);
        JSONObject sj = new JSONObject();
        for (Map.Entry<String, int[]> e : s.stats.entrySet()) {
            JSONArray a = new JSONArray();
            a.put(e.getValue()[0]); a.put(e.getValue()[1]); sj.put(e.getKey(), a);
        }
        o.put("stats", sj);
        JSONObject set = new JSONObject();
        set.put("dailyNew", s.dailyNew);
        set.put("accent", s.accent);
        set.put("speechRate", s.speechRate);
        o.put("settings", set);
        return o;
    }

    private AppState fromJson(JSONObject o) throws Exception {
        AppState s = new AppState();
        s.activeDeckId = o.optString("activeDeckId", "core");
        JSONArray da = o.optJSONArray("decks");
        if (da != null) {
            for (int i = 0; i < da.length(); i++) {
                JSONObject dj = da.getJSONObject(i);
                Deck d = new Deck(dj.optString("id", "d" + i), dj.optString("name", "词库"));
                JSONArray wa = dj.optJSONArray("words");
                if (wa != null) {
                    for (int j = 0; j < wa.length(); j++) {
                        JSONObject wj = wa.getJSONObject(j);
                        d.words.add(new Word(wj.optString("id", "w" + i + "_" + j),
                                wj.optString("word", ""), wj.optString("phonetic", ""),
                                wj.optString("meaning", ""), wj.optString("example", "")));
                    }
                }
                s.decks.add(d);
            }
        }
        if (s.decks.isEmpty()) return defaults();
        JSONObject pj = o.optJSONObject("progress");
        if (pj != null) {
            Iterator<String> it = pj.keys();
            while (it.hasNext()) {
                String k = it.next(); JSONObject x = pj.getJSONObject(k); Prog p = new Prog();
                p.ef = x.optDouble("ef", 2.5); p.reps = x.optInt("reps", 0);
                p.interval = x.optInt("interval", 0); p.lapses = x.optInt("lapses", 0);
                p.due = x.optLong("due", 0); p.lastReview = x.optLong("lastReview", 0);
                s.progress.put(k, p);
            }
        }
        JSONObject sj = o.optJSONObject("stats");
        if (sj != null) {
            Iterator<String> it = sj.keys();
            while (it.hasNext()) {
                String k = it.next(); JSONArray a = sj.getJSONArray(k);
                s.stats.put(k, new int[]{a.optInt(0), a.optInt(1)});
            }
        }
        JSONObject set = o.optJSONObject("settings");
        if (set != null) {
            s.dailyNew = set.optInt("dailyNew", 10);
            s.accent = set.optString("accent", "us");
            s.speechRate = (float) set.optDouble("speechRate", 1.0);
        }
        return s;
    }

    private String uid() { return "w" + System.currentTimeMillis() + new Random().nextInt(9999); }
    private String dayKey() { return new SimpleDateFormat("yyyy-M-d", Locale.getDefault()).format(new Date()); }
    private Deck activeDeck() {
        for (Deck d : state.decks) if (d.id.equals(state.activeDeckId)) return d;
        return state.decks.get(0);
    }
    private int[] todayStat() {
        int[] v = state.stats.get(dayKey());
        if (v == null) { v = new int[]{0, 0}; state.stats.put(dayKey(), v); }
        return v;
    }
    private int[] counts() {
        Deck d = activeDeck(); long now = System.currentTimeMillis();
        int due = 0, fresh = 0, learned = 0;
        for (Word w : d.words) {
            Prog p = state.progress.get(w.id);
            if (p == null) fresh++;
            else { if (p.reps > 0) learned++; if (p.due <= now) due++; }
        }
        return new int[]{due, fresh, learned, d.words.size()};
    }
    private String fmtDay(int n) {
        if (n < 1) return "不足 1 天";
        if (n < 30) return n + " 天";
        return Math.round(n / 30.0) + " 个月";
    }
    private void schedule(Prog p, int q) {
        p.ef = Math.max(1.3, p.ef + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02)));
        p.lastReview = System.currentTimeMillis();
        if (q < 3) {
            p.reps = 0; p.interval = 0; p.lapses++;
            p.due = System.currentTimeMillis() + 10 * 60000L;
        } else {
            p.reps++;
            p.interval = p.reps == 1 ? 1 : p.reps == 2 ? 6 : (int) Math.round((p.interval < 1 ? 1 : p.interval) * p.ef);
            p.due = System.currentTimeMillis() + p.interval * DAY;
        }
    }
    private void shuffle(ArrayList<Word> a) { Collections.shuffle(a, new Random()); }

    private void render() {
        content.removeAllViews();
        String[] subs = {"今日计划 · 坚持每一天", "背新词 · 卡片速记", "间隔复习 · 对抗遗忘",
                "词库管理 · 自定义内容", "学习统计 · 看得见的进步"};
        subTitle.setText(subs[tabIndex()]);
        for (int i = 0; i < navViews.length; i++) {
            boolean on = i == tabIndex();
            navViews[i].setTextColor(on ? C_PRIMARY : C_TEXT2);
            navViews[i].setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            GradientDrawable gd = new GradientDrawable();
            gd.setColor(on ? C_SOFT_BLUE : Color.TRANSPARENT);
            gd.setCornerRadius(dip(20));
            navViews[i].setBackground(gd);
        }
        if ("today".equals(tab)) renderToday();
        else if ("study".equals(tab) || "review".equals(tab)) renderSession();
        else if ("deck".equals(tab)) renderDeck();
        else renderStats();
    }

    private int tabIndex() {
        String[] keys = {"today", "study", "review", "deck", "stats"};
        for (int i = 0; i < keys.length; i++) if (keys[i].equals(tab)) return i;
        return 0;
    }

    private void statCard(LinearLayout parent, String value, String label, int color) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.WHITE);
        gd.setCornerRadius(dip(14));
        gd.setStroke(dip(1), C_LINE);
        c.setBackground(gd);
        c.setPadding(dip(6), dip(14), dip(6), dip(14));
        c.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = new TextView(this);
        v.setText(value); v.setTextSize(22); v.setTextColor(color); v.setGravity(Gravity.CENTER);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        TextView l = new TextView(this);
        l.setText(label); l.setTextSize(11); l.setTextColor(C_TEXT2); l.setGravity(Gravity.CENTER);
        c.addView(v); c.addView(l);
        parent.addView(c);
    }

    private void renderToday() {
        int[] c = counts(), t = todayStat();
        TextView greet = text("你好，今天也来记几个词吧");
        greet.setTextSize(17); greet.setTextColor(C_TEXT); greet.setTypeface(Typeface.DEFAULT_BOLD);
        add(greet);
        space(14);

        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        statCard(stats, String.valueOf(c[1]), "待学新词", C_PRIMARY);
        statCard(stats, String.valueOf(c[0]), "待复习", C_AMBER);
        statCard(stats, String.valueOf(c[2]), "已学习", C_GREEN);
        add(stats);
        space(12);

        LinearLayout card = card();
        card.addView(text("今日进度：新词 " + t[0] + " / " + state.dailyNew + "　复习 " + t[1]));
        card.addView(text("当前词库：" + activeDeck().name + "（共 " + c[3] + " 词）"));
        add(card);
        space(4);

        add(button("开始背新词", C_PRIMARY, new View.OnClickListener() {
            @Override public void onClick(View v) { start("study"); }
        }));
        add(button("开始复习" + (c[0] > 0 ? "（" + c[0] + "）" : ""), C_AMBER,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { start("review"); }
                }));
        space(10);

        LinearLayout tip = card();
        TextView th = text("复习规则"); th.setTypeface(Typeface.DEFAULT_BOLD);
        tip.addView(th);
        tip.addView(text("认识 → 1 天、6 天、按记忆因子递增；不认识 → 10 分钟后重现。"));
        tip.addView(text("复习按「忘记 / 模糊 / 记住了」评分，越熟悉间隔越长。"));
        add(tip);
        space(4);

        LinearLayout sound = card();
        TextView sh = text("🔊 发音设置"); sh.setTypeface(Typeface.DEFAULT_BOLD);
        sound.addView(sh);
        sound.addView(text("真人发音 · 首次联网获取，之后自动缓存（已缓存 " + cachedVoiceCount() + " 条）"));
        sound.addView(text("口音（点卡片上的音标 / 例句即可朗读）"));
        LinearLayout accentRow = new LinearLayout(this); accentRow.setOrientation(LinearLayout.HORIZONTAL);
        Button bus = outlineButton("美式 en-US", C_PRIMARY, new View.OnClickListener() {
            @Override public void onClick(View v) {
                state.accent = "us"; save(); toast("已切换美式发音"); speak("word");
            }
        });
        Button buk = outlineButton("英式 en-GB", C_PRIMARY, new View.OnClickListener() {
            @Override public void onClick(View v) {
                state.accent = "uk"; save(); toast("已切换英式发音"); speak("word");
            }
        });
        bus.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        buk.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        accentRow.addView(bus); spaceIn(accentRow, 8); accentRow.addView(buk);
        sound.addView(accentRow);
        spaceIn(sound, 10);
        sound.addView(text("语速"));
        LinearLayout rateRow = new LinearLayout(this); rateRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] rateLabels = {"慢速 0.7x", "正常 1.0x", "快速 1.3x"};
        final float[] rateValues = {0.7f, 1.0f, 1.3f};
        for (int i = 0; i < rateLabels.length; i++) {
            final float rv = rateValues[i];
            Button rb = outlineButton(rateLabels[i], C_PRIMARY, new View.OnClickListener() {
                @Override public void onClick(View v) { state.speechRate = rv; save(); toast("语速已设为 " + rv + "x"); }
            });
            rb.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            rateRow.addView(rb);
        }
        sound.addView(rateRow);
        spaceIn(sound, 10);
        sound.addView(text("说明：发音来自网络词典音频并缓存在本机，无需系统 TTS；已缓存的词离线也能朗读。"));
        add(sound);
    }

    private void start(String type) {
        ArrayList<Word> q = new ArrayList<Word>();
        long now = System.currentTimeMillis();
        if ("study".equals(type)) {
            int left = Math.max(0, state.dailyNew - todayStat()[0]);
            for (Word w : activeDeck().words) if (!state.progress.containsKey(w.id)) q.add(w);
            shuffle(q);
            while (q.size() > left) q.remove(q.size() - 1);
        } else {
            for (Word w : activeDeck().words) {
                Prog p = state.progress.get(w.id);
                if (p != null && p.due <= now) q.add(w);
            }
            shuffle(q);
        }
        if (q.isEmpty()) {
            toast("study".equals(type) ? "今日新词已完成，或词库没有新词" : "暂时没有到期需要复习的单词");
            return;
        }
        session = new Session(type);
        session.queue = q;
        tab = type;
        render();
    }

    private void grade(int q) {
        if (session == null || session.pos >= session.queue.size()) return;
        Word w = session.queue.get(session.pos);
        if (session.grades.containsKey(w.id)) return; // 已评分，避免重复计数
        Prog p = state.progress.get(w.id);
        int[] t = todayStat();
        if ("study".equals(session.type)) {
            if (q == 5) {
                Prog np = new Prog(); np.ef = 2.5; np.reps = 1; np.interval = 1;
                np.due = System.currentTimeMillis() + DAY; np.lastReview = System.currentTimeMillis();
                state.progress.put(w.id, np); session.known++;
            } else {
                Prog np = new Prog(); np.ef = 2.5; np.reps = 0; np.interval = 0; np.lapses = 1;
                np.due = System.currentTimeMillis(); np.lastReview = System.currentTimeMillis();
                state.progress.put(w.id, np); session.again++;
            }
            t[0]++;
        } else {
            if (p == null) { p = new Prog(); p.due = System.currentTimeMillis(); }
            schedule(p, q); state.progress.put(w.id, p); t[1]++;
            if (q == 1) session.again++; else if (q == 3) session.good++; else session.known++;
        }
        // 记录本词评分并直接显示对应中文；不自动翻页，由「上一个/下一个」控制
        session.grades.put(w.id, q);
        session.revealed = true;
        save();
        render();
    }

    private void move(int delta) {
        if (session == null) return;
        int next = session.pos + delta;
        if (next < 0) { toast("已经是第一个"); return; }
        if (next > session.queue.size()) { toast("已经是最后一个"); return; }
        session.pos = next;
        session.revealed = session.grades.containsKey(session.queue.get(Math.min(next, session.queue.size() - 1)).id);
        render();
    }

    private void renderSession() {
        if (session == null) {
            LinearLayout c = card();
            c.addView(text("选择开始背新词或复习，进入卡片学习。"));
            c.addView(button("开始", C_PRIMARY, new View.OnClickListener() {
                @Override public void onClick(View v) { start(tab); }
            }));
            add(c);
            return;
        }
        if (session.pos >= session.queue.size()) {
            LinearLayout c = card();
            TextView done = text("本轮完成！"); done.setTextSize(20); done.setTextColor(C_GREEN);
            done.setTypeface(Typeface.DEFAULT_BOLD); c.addView(done);
            c.addView(text("共 " + session.queue.size() + " 词　记住 " + session.known
                    + "　一般 " + session.good + "　需再练 " + session.again));
            add(c);
            LinearLayout doneNav = new LinearLayout(this);
            doneNav.setOrientation(LinearLayout.HORIZONTAL);
            Button backLast = outlineButton("← 上一张", C_PRIMARY, new View.OnClickListener() {
                @Override public void onClick(View v) { move(-1); }
            });
            Button backToday = button("返回今日", C_PRIMARY, new View.OnClickListener() {
                @Override public void onClick(View v) { session = null; tab = "today"; render(); }
            });
            backLast.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            backToday.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            doneNav.addView(backLast); doneNav.addView(backToday);
            add(doneNav);
            return;
        }
        final Word w = session.queue.get(session.pos);
        final boolean graded = session.grades.containsKey(w.id);
        Prog p = state.progress.get(w.id);
        LinearLayout c = card();
        TextView meta = text((session.pos + 1) + " / " + session.queue.size() + "　"
                + (p == null ? "新词" : "已学 " + p.reps + " 次 · 间隔 " + fmtDay(p.interval)));
        meta.setTextSize(12); meta.setTextColor(C_TEXT2);
        c.addView(meta);
        TextView word = text(w.word);
        word.setTextSize(34); word.setTextColor(C_TEXT); word.setTypeface(Typeface.DEFAULT_BOLD);
        word.setGravity(Gravity.CENTER); c.addView(word);
        final String wordText = w.word;
        TextView phon = text(w.phonetic == null || w.phonetic.isEmpty() ? "（暂无音标）" : w.phonetic);
        phon.setTextSize(15); phon.setTextColor(C_PRIMARY); phon.setGravity(Gravity.CENTER);
        phon.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { speak(wordText); }
        });
        c.addView(phon);
        spaceIn(c, 10);
        c.addView(outlineButton("🔊 发音（点音标也可听）", C_PRIMARY, new View.OnClickListener() {
            @Override public void onClick(View v) { speak(wordText); }
        }));
        if (graded) {
            spaceIn(c, 14);
            TextView tag = text("── 释义 ──"); tag.setTextSize(12); tag.setTextColor(C_TEXT2);
            tag.setGravity(Gravity.CENTER); c.addView(tag);
            spaceIn(c, 6);
            TextView mean = text(w.meaning); mean.setTextSize(18); mean.setTextColor(C_TEXT);
            mean.setGravity(Gravity.CENTER); c.addView(mean);
            if (w.example != null && !w.example.isEmpty()) {
                final String exText = w.example;
                TextView ex = text(w.example + "  🔊 点此朗读");
                ex.setTextSize(13); ex.setTextColor(C_PRIMARY); ex.setGravity(Gravity.CENTER);
                ex.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { speak(exText); }
                });
                c.addView(ex);
            }
        }
        add(c);
        space(12);

        // 未评分：先给出「认识 / 不认识」（认识在左）；评分后不再重复显示
        if (!graded) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            if ("study".equals(session.type)) {
                gradButton(row, "认识", C_GREEN, 5);
                gradButton(row, "不认识", C_RED, 1);
            } else {
                gradButton(row, "记住了", C_GREEN, 5);
                gradButton(row, "模糊", C_AMBER, 3);
                gradButton(row, "忘记", C_RED, 1);
            }
            add(row);
            space(10);
        }

        // 始终提供手动翻页
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        Button prev = outlineButton("← 上一个", C_PRIMARY, new View.OnClickListener() {
            @Override public void onClick(View v) { move(-1); }
        });
        Button next = outlineButton("下一个 →", C_PRIMARY, new View.OnClickListener() {
            @Override public void onClick(View v) { move(1); }
        });
        prev.setEnabled(session.pos > 0);
        next.setEnabled(true);
        prev.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        next.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        nav.addView(prev); nav.addView(next);
        add(nav);
    }

    private void gradButton(LinearLayout row, String label, int color, final int q) {
        Button b = button(label, color, new View.OnClickListener() {
            @Override public void onClick(View v) { grade(q); }
        });
        b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(b);
    }

    private void showInput(String title, String initial, final InputCallback cb) {
        final EditText et = new EditText(this);
        et.setText(initial == null ? "" : initial);
        new AlertDialog.Builder(this).setTitle(title).setView(et)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { cb.onInput(et.getText().toString()); }
                })
                .setNegativeButton("取消", null).show();
    }

    private void renderDeck() {
        final Deck d = activeDeck();
        LinearLayout top = card();
        Spinner sp = new Spinner(this);
        ArrayList<String> names = new ArrayList<String>();
        int idx = 0;
        for (int i = 0; i < state.decks.size(); i++) {
            names.add(state.decks.get(i).name);
            if (state.decks.get(i).id.equals(d.id)) idx = i;
        }
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, names);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(ad); sp.setSelection(idx);
        final boolean[] guard = {true};
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (guard[0]) { guard[0] = false; return; }
                state.activeDeckId = state.decks.get(pos).id; save(); renderDeck();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        top.addView(sp);
        top.addView(text("共 " + d.words.size() + " 词"));
        add(top);
        space(12);

        add(button("📂 从 TXT 文件导入词库", C_PRIMARY, new View.OnClickListener() {
            @Override public void onClick(View v) { pickTxtFile(); }
        }));
        space(12);

        LinearLayout ops = new LinearLayout(this); ops.setOrientation(LinearLayout.HORIZONTAL);
        Button bn = outlineButton("新建", C_PRIMARY, new View.OnClickListener() {
            @Override public void onClick(View v) {
                showInput("新词库名称", "", new InputCallback() {
                    @Override public void onInput(String s) {
                        if (s.trim().isEmpty()) return;
                        Deck nd = new Deck("d" + System.currentTimeMillis(), s.trim());
                        state.decks.add(nd); state.activeDeckId = nd.id; save(); renderDeck();
                    }
                });
            }
        });
        Button br = outlineButton("重命名", C_PRIMARY, new View.OnClickListener() {
            @Override public void onClick(View v) {
                showInput("新名称", d.name, new InputCallback() {
                    @Override public void onInput(String s) { if (!s.trim().isEmpty()) { d.name = s.trim(); save(); renderDeck(); } }
                });
            }
        });
        ops.addView(bn); spaceIn(ops, 8); ops.addView(br);
        add(ops);
        space(12);

        LinearLine();
        final EditText ew = new EditText(this); ew.setHint("单词"); add(ew);
        final EditText ep = new EditText(this); ep.setHint("音标（可选）"); add(ep);
        final EditText em = new EditText(this); em.setHint("释义"); add(em);
        final EditText ee = new EditText(this); ee.setHint("例句（可选）"); add(ee);
        add(button("添加单词", C_GREEN, new View.OnClickListener() {
            @Override public void onClick(View v) {
                String w = ew.getText().toString().trim(), m = em.getText().toString().trim();
                if (w.isEmpty() || m.isEmpty()) { toast("单词和释义不能为空"); return; }
                d.words.add(new Word(uid(), w, ep.getText().toString().trim(), m, ee.getText().toString().trim()));
                save(); renderDeck();
            }
        }));
        space(12);

        LinearLine();
        final EditText bulk = new EditText(this); bulk.setHint("每行一词：术语|音标|释义|例句"); bulk.setLines(4); add(bulk);
        add(button("导入粘贴文本", C_PRIMARY, new View.OnClickListener() {
            @Override public void onClick(View v) {
                ArrayList<Word> ws = parseBulk(bulk.getText().toString());
                if (ws.isEmpty()) { toast("未识别到有效词条"); return; }
                d.words.addAll(ws); save(); renderDeck(); toast("已导入 " + ws.size() + " 词");
            }
        }));
        space(12);
        add(button("导出词库 / 清空数据见统计页", C_TEXT2, new View.OnClickListener() {
            @Override public void onClick(View v) { tab = "stats"; render(); }
        }));
    }

    private void pickTxtFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQ_PICK_TXT);
        } catch (Exception e) {
            toast("无法打开文件选择器：" + e.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK_TXT || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        String raw;
        try { raw = readUri(uri); }
        catch (Exception e) { toast("读取文件失败：" + e.getMessage()); return; }
        final ArrayList<Word> ws = parseBulk(raw);
        if (ws.isEmpty()) { toast("未识别到词条，请检查 txt 格式"); return; }
        pendingImport = ws;
        String name = displayName(uri);
        pendingImportName = name == null ? "导入词库" : name.replaceAll("\\.txt$", "");
        new AlertDialog.Builder(this)
                .setTitle("导入 " + ws.size() + " 条到词库")
                .setMessage("文件：" + (name == null ? "未知" : name) + "\n每行格式：术语|音标|释义|例句")
                .setPositiveButton("导入当前词库", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { doImport(false); }
                })
                .setNeutralButton("新建词库并导入", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { doImport(true); }
                })
                .setNegativeButton("取消", null).show();
    }

    private void doImport(boolean createNew) {
        if (pendingImport == null) return;
        Deck target;
        if (createNew) {
            target = new Deck("d" + System.currentTimeMillis(), pendingImportName);
            state.decks.add(target);
            state.activeDeckId = target.id;
        } else {
            target = activeDeck();
        }
        target.words.addAll(pendingImport);
        pendingImport = null;
        save(); renderDeck();
        toast("已导入 " + target.words.size() + " 词到「" + target.name + "」");
    }

    private String readUri(Uri uri) throws Exception {
        InputStream is = getContentResolver().openInputStream(uri);
        if (is == null) throw new Exception("无法打开文件");
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
        is.close();
        byte[] bytes = bos.toByteArray();
        int off = 0;
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) off = 3;
        return new String(bytes, off, bytes.length - off, "UTF-8");
    }

    private String displayName(Uri uri) {
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, null, null, null, null);
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0) return c.getString(i);
            }
        } catch (Exception ignored) { }
        finally { if (c != null) c.close(); }
        return uri.getLastPathSegment();
    }

    private JSONObject toJsonForDeck(Deck d) throws Exception {
        JSONObject o = new JSONObject();
        o.put("name", d.name);
        JSONArray wa = new JSONArray();
        for (Word w : d.words) {
            JSONObject x = new JSONObject();
            x.put("word", w.word); x.put("phonetic", w.phonetic);
            x.put("meaning", w.meaning); x.put("example", w.example);
            wa.put(x);
        }
        o.put("words", wa);
        return o;
    }

    private ArrayList<Word> parseBulk(String txt) {
        ArrayList<Word> out = new ArrayList<Word>();
        if (txt == null) return out;
        String[] lines = txt.split("\\r?\\n");
        for (String line : lines) {
            String s = line.trim();
            if (s.isEmpty()) continue;
            String[] a;
            if (s.indexOf('|') >= 0) a = s.split("\\s*\\|\\s*");
            else if (s.indexOf('\t') >= 0) a = s.split("\\s*\\t\\s*");
            else a = s.split("\\s*,\\s*");
            if (a.length >= 2 && !a[0].trim().isEmpty() && !a[1].trim().isEmpty()) {
                String p = a[1].trim(), m, e;
                if (p.startsWith("/")) {
                    m = a.length >= 3 ? a[2].trim() : "";
                    e = a.length >= 4 ? a[3].trim() : "";
                } else {
                    m = p; p = "";
                    e = a.length >= 3 ? a[2].trim() : "";
                }
                out.add(new Word(uid(), a[0].trim(), p, m, e));
            }
        }
        return out;
    }

    private void renderStats() {
        Deck d = activeDeck();
        int fresh = 0, learning = 0, familiar = 0, mastered = 0;
        double sum = 0; int n = 0;
        for (Word w : d.words) {
            Prog p = state.progress.get(w.id);
            if (p == null || p.reps == 0) { fresh++; continue; }
            sum += Math.max(1, p.interval); n++;
            if (p.interval < 7) learning++;
            else if (p.interval < 30) familiar++;
            else mastered++;
        }
        double avg = n == 0 ? 1 : Math.max(1, sum / n);

        LinearLayout cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.HORIZONTAL);
        statCard(cards, String.valueOf(fresh), "新词", C_TEXT2);
        statCard(cards, String.valueOf(learning), "学习中", C_PRIMARY);
        statCard(cards, String.valueOf(familiar), "熟悉", C_AMBER);
        statCard(cards, String.valueOf(mastered), "已掌握", C_GREEN);
        add(cards);
        space(12);

        LinearLayout c = card();
        c.addView(text("当前词库：" + d.name));
        c.addView(text("平均复习间隔：" + fmtDay((int) Math.round(avg))));
        c.addView(new CurveView(this, avg));
        add(c);
        space(12);

        add(button("导出全部数据", C_PRIMARY, new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_TEXT, toJson(state).toString());
                    startActivity(Intent.createChooser(send, "导出全部数据"));
                } catch (Exception e) { toast("导出失败：" + e.getMessage()); }
            }
        }));
        add(button("清空本地数据", C_RED, new View.OnClickListener() {
            @Override public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("清空数据")
                        .setMessage("清空所有词库、进度和统计？不可撤销，建议先导出备份。")
                        .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface diag, int which) {
                                prefs.edit().clear().apply(); state = defaults(); session = null; save(); render();
                            }
                        }).setNegativeButton("取消", null).show();
            }
        }));
    }

    private void add(View v) { content.addView(v); }
    private void space(int dp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dip(dp)));
        add(v);
    }
    private void spaceIn(LinearLayout parent, int dp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dip(dp)));
        parent.addView(v);
    }
    private TextView text(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(14);
        t.setTextColor(C_TEXT);
        return t;
    }
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(C_CARD);
        gd.setCornerRadius(dip(16));
        gd.setStroke(dip(1), C_LINE);
        c.setBackground(gd);
        if (android.os.Build.VERSION.SDK_INT >= 21) c.setElevation(dip(2));
        c.setPadding(dip(16), dip(16), dip(16), dip(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dip(12));
        c.setLayoutParams(lp);
        return c;
    }
    private void LinearLine() { space(6); }
    private Button button(String s, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextColor(Color.WHITE);
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(dip(12));
        b.setBackground(gd);
        b.setPadding(dip(12), dip(10), dip(12), dip(10));
        b.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        b.setOnClickListener(l);
        return b;
    }
    private Button outlineButton(String s, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextColor(color);
        b.setTextSize(13);
        b.setAllCaps(false);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.WHITE);
        gd.setCornerRadius(dip(12));
        gd.setStroke(dip(1), color);
        b.setBackground(gd);
        b.setPadding(dip(12), dip(8), dip(12), dip(8));
        b.setOnClickListener(l);
        return b;
    }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    class CurveView extends View {
        private double avg;
        private Paint paint;
        CurveView(android.content.Context c, double avg) {
            super(c);
            this.avg = avg;
            paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setTextSize(dip(12));
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            int left = dip(28), bottom = h - dip(22), top = dip(16);
            paint.setColor(C_LINE); paint.setStyle(Paint.Style.STROKE);
            canvas.drawLine(left, bottom, w - dip(8), bottom, paint);
            canvas.drawLine(left, top, left, bottom, paint);
            int[] days = {0, 1, 2, 4, 7, 15, 30};
            paint.setColor(C_PRIMARY); paint.setStrokeWidth(dip(2));
            float prevX = -1, prevY = -1;
            for (int i = 0; i < days.length; i++) {
                double ret = Math.exp(-days[i] / avg) * 100;
                float x = left + (float) i * (w - left - dip(16)) / (days.length - 1);
                float y = (float) (bottom - ret / 100.0 * (bottom - top));
                if (i > 0) canvas.drawLine(prevX, prevY, x, y, paint);
                canvas.drawCircle(x, y, dip(3), paint);
                paint.setColor(C_TEXT2); paint.setStyle(Paint.Style.FILL);
                canvas.drawText(days[i] + "d", x - dip(8), h - dip(6), paint);
                paint.setColor(C_PRIMARY); paint.setStyle(Paint.Style.STROKE);
                prevX = x; prevY = y;
            }
        }
        @Override protected void onMeasure(int wm, int hm) {
            super.onMeasure(wm, hm);
            setMeasuredDimension(getMeasuredWidth(), dip(130));
        }
    }
}
