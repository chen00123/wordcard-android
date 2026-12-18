package com.example.wordcard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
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
    private SharedPreferences prefs;
    private TextToSpeech tts;
    private LinearLayout content;
    private String tab = "today";
    private Session session;
    private AppState state;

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
        int again = 0, good = 0, known = 0;
        Session(String type) { this.type = type; }
    }
    static class AppState {
        ArrayList<Deck> decks = new ArrayList<Deck>();
        String activeDeckId = "core";
        HashMap<String, Prog> progress = new HashMap<String, Prog>();
        HashMap<String, int[]> stats = new HashMap<String, int[]>();
        int dailyNew = 10;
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
        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override public void onInit(int status) {
                if (status == TextToSpeech.SUCCESS) tts.setLanguage(Locale.US);
            }
        });

        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dip(16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("词卡");
        title.setTextSize(20);
        root.addView(title);
        TextView hint = new TextView(this);
        hint.setText("本地版 · 背词 + 间隔复习");
        hint.setTextSize(12);
        root.addView(hint);

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        String[] keys = {"today", "study", "review", "deck", "stats"};
        String[] labels = {"今日", "背新词", "复习", "词库", "统计"};
        for (int i = 0; i < keys.length; i++) {
            final String k = keys[i];
            Button b = new Button(this);
            b.setText(labels[i]);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (!k.equals("study") && !k.equals("review")) session = null;
                    tab = k;
                    render();
                }
            });
            nav.addView(b);
        }
        root.addView(nav);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        root.addView(content);
        sv.addView(root);
        setContentView(sv);
        save();
        render();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }

    private int dip(int dp) { return (int) (dp * getResources().getDisplayMetrics().density); }
    private void add(View v) { content.addView(v); }
    private void space(int dp) { View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(1, dip(dp))); add(v); }
    private TextView text(String s) { TextView t = new TextView(this); t.setText(s); return t; }
    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this); b.setText(s); b.setOnClickListener(l); return b;
    }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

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
        JSONObject set = new JSONObject(); set.put("dailyNew", s.dailyNew); o.put("settings", set);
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
        if (set != null) s.dailyNew = set.optInt("dailyNew", 10);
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
        if ("today".equals(tab)) renderToday();
        else if ("study".equals(tab) || "review".equals(tab)) renderSession();
        else if ("deck".equals(tab)) renderDeck();
        else renderStats();
    }

    private void renderToday() {
        int[] c = counts(), t = todayStat();
        TextView s = text("待学新词 " + c[1] + "    待复习 " + c[0] + "    已学 " + c[2] + " / " + c[3]);
        s.setTextSize(16); add(s);
        space(10);
        add(text("今日：新词 " + t[0] + " / " + state.dailyNew + "    复习 " + t[1]));
        space(16);
        add(button("开始背新词", new View.OnClickListener() {
            @Override public void onClick(View v) { start("study"); }
        }));
        add(button("开始复习" + (c[0] > 0 ? "（" + c[0] + "）" : ""), new View.OnClickListener() {
            @Override public void onClick(View v) { start("review"); }
        }));
        space(16);
        add(text("背词：认识 → 1 天、6 天、按记忆因子递增；不认识 → 10 分钟后重现。"));
        add(text("复习：忘记 / 模糊 / 记住了三档评分，按 SM-2 算法更新下次到期时间。"));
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

    private void grade(int g) {
        if (session == null || !session.revealed) return;
        Word w = session.queue.get(session.pos);
        Prog p = state.progress.get(w.id);
        int[] t = todayStat();
        if ("study".equals(session.type)) {
            if (g == 5) {
                Prog np = new Prog(); np.reps = 1; np.interval = 1; np.due = System.currentTimeMillis() + DAY;
                state.progress.put(w.id, np); session.known++;
            } else {
                Prog np = new Prog(); np.lapses = 1; np.due = System.currentTimeMillis();
                state.progress.put(w.id, np); session.again++;
            }
            t[0]++;
        } else {
            if (p == null) { p = new Prog(); p.due = System.currentTimeMillis(); }
            schedule(p, g); state.progress.put(w.id, p); t[1]++;
            if (g == 1) session.again++; else if (g == 3) session.good++; else session.known++;
        }
        save();
        session.pos++;
        session.revealed = false;
        render();
    }

    private void renderSession() {
        if (session == null) {
            add(text("点击下面按钮开始" + ("study".equals(tab) ? "背新词" : "复习") + "。"));
            space(12);
            add(button("开始", new View.OnClickListener() {
                @Override public void onClick(View v) { start(tab); }
            }));
            return;
        }
        if (session.pos >= session.queue.size()) {
            add(text("本轮完成"));
            add(text("共 " + session.queue.size() + " 词　记住 " + session.known + "　一般 " + session.good + "　需再练 " + session.again));
            space(12);
            add(button("再来一轮", new View.OnClickListener() {
                @Override public void onClick(View v) { start(session.type); }
            }));
            add(button("返回今日", new View.OnClickListener() {
                @Override public void onClick(View v) { session = null; tab = "today"; render(); }
            }));
            return;
        }
        final Word w = session.queue.get(session.pos);
        Prog p = state.progress.get(w.id);
        add(text((session.pos + 1) + " / " + session.queue.size()
                + "    " + (p == null ? "新词" : "已学 " + p.reps + " 次 · 间隔 " + fmtDay(p.interval))));
        TextView word = text(w.word); word.setTextSize(30); add(word);
        add(text(w.phonetic == null ? "" : w.phonetic));
        add(button("发音", new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (tts != null) tts.speak(w.word, TextToSpeech.QUEUE_FLUSH, null, "word");
            }
        }));
        space(10);
        if (!session.revealed) {
            add(button("显示释义", new View.OnClickListener() {
                @Override public void onClick(View v) { session.revealed = true; render(); }
            }));
        } else {
            add(text(w.meaning));
            if (w.example != null && !w.example.isEmpty()) add(text(w.example));
            space(10);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            if ("study".equals(session.type)) {
                Button b1 = button("不认识", new View.OnClickListener() { @Override public void onClick(View v) { grade(1); } });
                Button b2 = button("认识", new View.OnClickListener() { @Override public void onClick(View v) { grade(5); } });
                b1.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                b2.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(b1); row.addView(b2);
            } else {
                String[] labels = {"忘记", "模糊", "记住了"};
                final int[] qs = {1, 3, 5};
                for (int i = 0; i < 3; i++) {
                    final int q = qs[i];
                    Button b = button(labels[i], new View.OnClickListener() { @Override public void onClick(View v) { grade(q); } });
                    b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    row.addView(b);
                }
            }
            add(row);
        }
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
        add(sp);
        add(text("共 " + d.words.size() + " 词"));
        space(8);

        LinearLayout row1 = new LinearLayout(this); row1.setOrientation(LinearLayout.HORIZONTAL);
        Button bn = button("新建", new View.OnClickListener() {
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
        Button br = button("重命名", new View.OnClickListener() {
            @Override public void onClick(View v) {
                showInput("新名称", d.name, new InputCallback() {
                    @Override public void onInput(String s) { if (!s.trim().isEmpty()) { d.name = s.trim(); save(); renderDeck(); } }
                });
            }
        });
        Button bd = button("删除", new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (state.decks.size() == 1) { toast("至少保留一个词库"); return; }
                new AlertDialog.Builder(MainActivity.this).setTitle("删除词库")
                        .setMessage("删除「" + d.name + "」及其所有单词？不可撤销。")
                        .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface diag, int which) {
                                state.decks.remove(d); state.activeDeckId = state.decks.get(0).id; save(); renderDeck();
                            }
                        }).setNegativeButton("取消", null).show();
            }
        });
        Button be = button("导出", new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_TEXT, toJsonForDeck(d).toString());
                    startActivity(Intent.createChooser(send, "导出词库"));
                } catch (Exception e) { toast("导出失败：" + e.getMessage()); }
            }
        });
        Button[] bs = {bn, br, bd, be};
        for (Button b : bs) {
            b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row1.addView(b);
        }
        add(row1);
        space(16);

        add(text("添加单词"));
        final EditText ew = new EditText(this); ew.setHint("单词"); add(ew);
        final EditText ep = new EditText(this); ep.setHint("音标（可选）"); add(ep);
        final EditText em = new EditText(this); em.setHint("释义"); add(em);
        final EditText ee = new EditText(this); ee.setHint("例句（可选）"); add(ee);
        add(button("添加", new View.OnClickListener() {
            @Override public void onClick(View v) {
                String w = ew.getText().toString().trim(), m = em.getText().toString().trim();
                if (w.isEmpty() || m.isEmpty()) { toast("单词和释义不能为空"); return; }
                d.words.add(new Word(uid(), w, ep.getText().toString().trim(), m, ee.getText().toString().trim()));
                save(); renderDeck();
            }
        }));
        space(16);

        add(text("批量导入（每行一词：单词,音标,释义,例句）"));
        final EditText bulk = new EditText(this); bulk.setLines(4); add(bulk);
        add(button("导入文本", new View.OnClickListener() {
            @Override public void onClick(View v) {
                ArrayList<Word> ws = parseBulk(bulk.getText().toString());
                d.words.addAll(ws); save(); renderDeck(); toast("已导入 " + ws.size() + " 词");
            }
        }));
        space(12);

        add(text("单词列表"));
        int max = Math.min(120, d.words.size());
        for (int i = 0; i < max; i++) {
            final Word w = d.words.get(i);
            LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL);
            TextView tv = text(w.word + "  " + w.meaning);
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button del = button("删除", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    d.words.remove(w); state.progress.remove(w.id); save(); renderDeck();
                }
            });
            r.addView(tv); r.addView(del); add(r);
        }
        if (d.words.size() > max) add(text("仅显示前 " + max + " 词"));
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
            String[] a = s.split("[\\t|,]+");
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
        add(text("当前词库：" + d.name + "　平均复习间隔：" + fmtDay((int) Math.round(avg))));
        add(text("新词 " + fresh + "　学习中 " + learning + "　熟悉 " + familiar + "　已掌握 " + mastered));
        space(10);
        content.addView(new CurveView(this, avg));
        space(10);
        add(button("导出全部数据", new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_TEXT, toJson(state).toString());
                    startActivity(Intent.createChooser(send, "导出全部数据"));
                } catch (Exception e) { toast("导出失败：" + e.getMessage()); }
            }
        }));
        add(button("清空本地数据", new View.OnClickListener() {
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
            int left = dip(28), bottom = h - dip(22), top = dip(10);
            paint.setColor(Color.LTGRAY); paint.setStyle(Paint.Style.STROKE);
            canvas.drawLine(left, bottom, w - dip(8), bottom, paint);
            canvas.drawLine(left, top, left, bottom, paint);
            int[] days = {0, 1, 2, 4, 7, 15, 30};
            paint.setColor(Color.BLUE); paint.setStrokeWidth(dip(2));
            float prevX = -1, prevY = -1;
            for (int i = 0; i < days.length; i++) {
                double ret = Math.exp(-days[i] / avg) * 100;
                float x = left + (float) i * (w - left - dip(16)) / (days.length - 1);
                float y = (float) (bottom - ret / 100.0 * (bottom - top));
                if (i > 0) canvas.drawLine(prevX, prevY, x, y, paint);
                canvas.drawCircle(x, y, dip(3), paint);
                paint.setColor(Color.GRAY); paint.setStyle(Paint.Style.FILL);
                canvas.drawText(days[i] + "d", x - dip(8), h - dip(6), paint);
                paint.setColor(Color.BLUE); paint.setStyle(Paint.Style.STROKE);
                prevX = x; prevY = y;
            }
        }
    }
}
