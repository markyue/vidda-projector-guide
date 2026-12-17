package tv.c3s.guide.home;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 自制聚合搜索（tvOS 风格界面）。
 *
 * 界面遵循 Apple Human Interface Guidelines（tvOS / Search fields / Focus and selection /
 * Typography / Color / Materials）：
 *  - 搜索栏在顶部，带放大镜、占位文字与清除指示；屏幕键盘在搜索栏下方；结果位于键盘下方；
 *  - 提供“猜你想搜”联想词，减少遥控器输入；
 *  - 焦点用“放大 + 亮起”的动效表示，不仅依赖颜色；
 *  - 使用 tvOS 暗色语义色、SF 风格字号层级（系统 sans-serif 近似）、大圆角与半透明材质；
 *  - 结果以海报卡片形式呈现。
 *
 * 检索/联想走聚好看搜索接口，结果按片方分流：
 * 1002 爱奇艺 → 聚好看原厂 ContentDetailActivity 直启播放；
 * 1011 腾讯   → 解析详情 cid 后发 tenvideo3 深链，跳云视听极光；
 * 1007 优酷   → 暂未接入（提示用酷喵）。
 */
public final class SearchActivity extends Activity {
    private static final String URL_FIRST = "http://search-launcher.hismarttv.com/searchApi/mamSearch/firstResult";
    private static final String URL_SUGGEST = "http://search-launcher.hismarttv.com/api/v1.0/searchApi/suggestionWord";
    private static final String URL_HOTWORD = "http://search-launcher.hismarttv.com/searchApi/mamSearch/hotword";
    private static final String URL_DETAIL = "http://detail-launcher.hismarttv.com/detailApi/v1.0/vodMediaDetail/";

    // Apple 暗色系统语义色（iOS/tvOS Dark Mode）
    private static final int INK = 0xff1c1c1e;            // focused 亮起时的深色文字
    private static final int LABEL = 0xffffffff;           // systemLabel
    private static final int SECONDARY_LABEL = 0x99ebebf5; // systemSecondaryLabel (60%)
    private static final int KEY_FILL = 0x1fffffff;        // 半透明材质：白 12%
    private static final int KEY_FOCUS = 0xfff5f5f7;       // focused：亮白
    private static final int CHIP_FILL = 0x24ffffff;       // 白 14% 胶囊
    private static final int ACCENT = 0xff0a84ff;          // systemBlue (dark)
    private static final int FIELD_FILL = 0x26ffffff;      // 搜索栏半透明填充
    private static final int PLACEHOLDER = 0x8cffffff;     // white 55%

    private static final String HINT_DEFAULT = "输入片名首字母（如 qyn）· 按 ↑ 选联想词 · 按 ↓ 进结果";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ExecutorService posterPool = Executors.newFixedThreadPool(4);
    private final HashMap<String, Bitmap> posterCache = new HashMap<>();
    private float scale = 1f;

    private TextView queryView, clearGlyph, statusView, resultsTitle;
    private LinearLayout sugRow, resRow, kbHost;
    private HorizontalScrollView sugScroll, resScroll;
    private View lastKey;
    private View firstKey;
    private final View[][] keyGrid = new View[3][12];
    private final List<View> actionKeys = new ArrayList<>();
    private final List<View> chipViews = new ArrayList<>();

    private JSONObject sessionParams;
    private String secret;

    private String query = "";
    private String barHint = HINT_DEFAULT;
    private final List<Sug> suggestions = new ArrayList<>();
    private final List<String> hotWords = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private int suggestSeq = 0, searchSeq = 0;
    private Runnable pendingSuggest;
    private boolean focusFirstResultWhenReady = false;

    private static final class Sug {
        final String word;
        Sug(String word) { this.word = word; }
    }

    private static final class Hit {
        long id;
        String title = "", vendor = "", poster = "", score = "";
        boolean fee;
    }


    // ------------------------------------------------------------------ utils

    private int px(float v) { return (int) (v * scale + 0.5f); }

    private GradientDrawable shape(int color, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(Math.max(0f, radiusPx));
        return d;
    }

    private TextView tv(String text, float sizePx, int color, int weight) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(sizePx));
        v.setTextColor(color);
        v.setIncludeFontPadding(false);
        if (weight == 2) v.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        else if (weight == 1) v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        else v.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        return v;
    }

    /** Apple 风格的放大镜（SF Symbol "magnifyingglass" 近似）。 */
    private final class MagnifierView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        MagnifierView() {
            super(SearchActivity.this);
            paint.setColor(0xff8e8e93);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            paint.setStrokeWidth(w * 0.085f);
            float cx = w * 0.42f, cy = h * 0.42f, r = w * 0.255f;
            canvas.drawCircle(cx, cy, r, paint);
            float dx = r * 0.7071f;
            canvas.drawLine(cx + dx, cy + dx, w * 0.85f, h * 0.85f, paint);
        }
    }

    // --------------------------------------------------------------------- UI

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        scale = Math.min(getResources().getDisplayMetrics().widthPixels / 1920f,
                getResources().getDisplayMetrics().heightPixels / 1080f);
        if (scale <= 0f) scale = 1f;

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        // 深色渐变背景：接近纯黑，顶部略带亮度（tvOS 常见影院感底色）
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff111114, 0xff000000});
        page.setBackground(bg);
        page.setClipChildren(false);
        page.setClipToPadding(false);
        page.setPadding(px(80), px(46), px(80), px(30));

        // ---- 搜索栏（Search Field）：放大镜 + 占位/输入文字 + 清除按钮
        LinearLayout field = new LinearLayout(this);
        field.setOrientation(LinearLayout.HORIZONTAL);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setBackground(shape(FIELD_FILL, px(46)));
        field.setPadding(px(30), 0, px(28), 0);
        field.setClipChildren(false);
        MagnifierView magnifier = new MagnifierView();
        field.addView(magnifier, new LinearLayout.LayoutParams(px(42), px(42)));
        queryView = tv("", px(44), LABEL, 1);
        queryView.setSingleLine(true);
        queryView.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        qlp.leftMargin = px(20);
        field.addView(queryView, qlp);
        clearGlyph = tv("✕", px(26), 0x99ffffff, 1);
        clearGlyph.setGravity(Gravity.CENTER);
        field.addView(clearGlyph, new LinearLayout.LayoutParams(px(40), px(40)));
        page.addView(field, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(92)));

        // ---- 联想词 / 提示栏：横滑胶囊
        sugScroll = new HorizontalScrollView(this);
        sugScroll.setHorizontalScrollBarEnabled(false);
        sugScroll.setFillViewport(true);
        sugScroll.setClipChildren(false);
        sugScroll.setClipToPadding(false);
        sugScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sugRow = new LinearLayout(this);
        sugRow.setOrientation(LinearLayout.HORIZONTAL);
        sugRow.setGravity(Gravity.CENTER_VERTICAL);
        sugRow.setClipChildren(false);
        sugRow.setClipToPadding(false);
        sugScroll.addView(sugRow, new HorizontalScrollView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(68));
        slp.topMargin = px(16);
        page.addView(sugScroll, slp);

        // ---- 屏幕键盘：3 行 × 12 列字母/数字 + 操作行
        kbHost = new LinearLayout(this);
        kbHost.setOrientation(LinearLayout.VERTICAL);
        kbHost.setClipChildren(false);
        kbHost.setClipToPadding(false);
        String[] rows = {"ABCDEFGHIJKL", "MNOPQRSTUVWX", "YZ0123456789"};
        for (int r = 0; r < rows.length; r++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setClipChildren(false);
            line.setClipToPadding(false);
            for (int i = 0; i < rows[r].length(); i++) {
                View key = makeKey(String.valueOf(rows[r].charAt(i)), false, px(68), px(32), r, i);
                line.addView(key);
                keyGrid[r][i] = key;
            }
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(78));
            kbHost.addView(line, llp);
        }
        LinearLayout actionLine = new LinearLayout(this);
        actionLine.setOrientation(LinearLayout.HORIZONTAL);
        actionLine.setClipChildren(false);
        actionLine.setClipToPadding(false);
        String[] actions = {"删除", "清空", "搜索"};
        for (int ai = 0; ai < actions.length; ai++) {
            String label = actions[ai];
            View key = makeKey(label, "搜索".equals(label), px(62), px(28), 3, ai);
            actionLine.addView(key);
            actionKeys.add(key);
        }
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(68));
        alp.topMargin = px(10);
        kbHost.addView(actionLine, alp);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.topMargin = px(12);
        page.addView(kbHost, klp);

        // ---- 结果区标题行
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        resultsTitle = tv("搜索结果", px(34), LABEL, 2);
        header.addView(resultsTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        statusView = tv("", px(24), SECONDARY_LABEL, 0);
        statusView.setSingleLine(true);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        stlp.leftMargin = px(18);
        header.addView(statusView, stlp);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(44));
        hlp.topMargin = px(14);
        page.addView(header, hlp);

        // ---- 结果区：海报卡片横滑
        resScroll = new HorizontalScrollView(this);
        resScroll.setHorizontalScrollBarEnabled(false);
        resScroll.setClipChildren(false);
        resScroll.setClipToPadding(false);
        resScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        resRow = new LinearLayout(this);
        resRow.setOrientation(LinearLayout.HORIZONTAL);
        resRow.setClipChildren(false);
        resRow.setClipToPadding(false);
        resRow.setPadding(px(2), px(10), px(2), px(6));
        resScroll.addView(resRow, new HorizontalScrollView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(420));
        rlp.topMargin = px(6);
        page.addView(resScroll, rlp);

        setContentView(page);
        loadSession();
        refreshQuery();
        renderSuggestions();
        firstKey = keyGrid[0][0];
        firstKey.requestFocus();
        if (FeatureToggles.hotWords(this)) fetchHotWords();
    }

    /**
     * @param primary true=强调色（搜索）；false=半透明填充
     * @param navRow 0/1/2 字母行，3 操作行
     */
    private View makeKey(final String label, final boolean primary, final int heightPx, final int textPx, final int navRow, final int colIndex) {
        final TextView key = new TextView(this);
        key.setText(label);
        key.setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx);
        key.setIncludeFontPadding(false);
        key.setGravity(Gravity.CENTER);
        key.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        key.setTextColor(primary ? LABEL : LABEL);
        key.setBackground(shape(primary ? ACCENT : KEY_FILL, px(18)));
        key.setFocusable(true);
        key.setClickable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, heightPx, 1f);
        int m = px(5);
        lp.setMargins(m, m, m, m);
        key.setLayoutParams(lp);
        key.setOnFocusChangeListener((v, focused) -> {
            if (focused) lastKey = v;
            key.animate().scaleX(focused ? 1.10f : 1f).scaleY(focused ? 1.10f : 1f).setDuration(140).start();
            key.setBackground(shape(focused ? KEY_FOCUS : (primary ? ACCENT : KEY_FILL), px(18)));
            key.setTextColor(focused ? INK : LABEL);
        });
        key.setOnClickListener(v -> onKeyTap(label));
        key.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (navRow <= 2) {
                // 字母/数字 3 行 × 12 列：行内左右循环；上下越界时跨到对侧或进入联想词/结果区
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && colIndex == 0) {
                    keyGrid[navRow][11].requestFocus();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && colIndex == 11) {
                    keyGrid[navRow][0].requestFocus();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_UP && navRow == 0) {
                    if (!chipViews.isEmpty()) chipViews.get(0).requestFocus();
                    else keyGrid[2][colIndex].requestFocus();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && navRow == 2) {
                    // 最下一行字母向下 → 操作行（删除/清空/搜索），再向下 → 结果区
                    int ai = colIndex < 4 ? 0 : (colIndex < 8 ? 1 : 2);
                    actionKeys.get(ai).requestFocus();
                    return true;
                }
                return false;
            }
            // 操作行（删除/清空/搜索）：左右循环
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && colIndex == 0) {
                actionKeys.get(actionKeys.size() - 1).requestFocus();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && colIndex == actionKeys.size() - 1) {
                actionKeys.get(0).requestFocus();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                View card = firstResultCard();
                if (card != null) card.requestFocus();
                else keyGrid[0][Math.min(11, colIndex * 4)].requestFocus();
                return true;
            }
            return false;
        });
        return key;
    }

    private View firstResultCard() {
        return resRow.getChildCount() > 0 ? resRow.getChildAt(0) : null;
    }

    private void onKeyTap(String label) {
        if ("删除".equals(label)) {
            if (query.length() > 0) query = query.substring(0, query.length() - 1);
            afterInput();
        } else if ("清空".equals(label)) {
            query = "";
            afterInput();
        } else if ("搜索".equals(label)) {
            searchFromQuery();
        } else {
            if (query.length() >= 24) return;
            query += label;
            afterInput();
        }
    }

    private void refreshQuery() {
        if (query.isEmpty()) {
            queryView.setText("搜索电影和节目");
            queryView.setTextColor(PLACEHOLDER);
            queryView.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            clearGlyph.setVisibility(View.INVISIBLE);
        } else {
            queryView.setText(query + "▌");
            queryView.setTextColor(LABEL);
            queryView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            clearGlyph.setVisibility(View.VISIBLE);
        }
    }

    private void afterInput() {
        refreshQuery();
        clearResults();
        if (query.isEmpty()) {
            suggestSeq++;
            if (pendingSuggest != null) ui.removeCallbacks(pendingSuggest);
            suggestions.clear();
            barHint = HINT_DEFAULT;
            renderSuggestions();
            return;
        }
        suggestions.clear();
        barHint = "正在联想…";
        renderSuggestions();
        statusView.setText("");
        if (pendingSuggest != null) ui.removeCallbacks(pendingSuggest);
        pendingSuggest = () -> fetchSuggestions(query);
        ui.postDelayed(pendingSuggest, 200);
    }

    // ------------------------------------------------------------ suggestions

    private void fetchSuggestions(final String keyword) {
        final int seq = ++suggestSeq;
        io.execute(() -> {
            try {
                JSONObject raw = request(URL_SUGGEST, suggestParams(keyword));
                final List<Sug> list = new ArrayList<>();
                JSONArray words = raw.optJSONArray("wordList");
                if (words != null) {
                    for (int i = 0; i < words.length() && list.size() < 5; i++) {
                        JSONObject o = words.optJSONObject(i);
                        if (o == null) continue;
                        String w = o.optString("wordName", "").trim();
                        if (!w.isEmpty()) list.add(new Sug(w));
                    }
                }
                ui.post(() -> {
                    if (seq != suggestSeq) return;
                    suggestions.clear();
                    suggestions.addAll(list);
                    barHint = list.isEmpty() ? "没有联想词，可按「搜索」直接查这个关键词" : HINT_DEFAULT;
                    renderSuggestions();
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (seq != suggestSeq) return;
                    suggestions.clear();
                    barHint = "联想失败：" + shortError(e);
                    renderSuggestions();
                });
            }
        });
    }

    private JSONObject suggestParams(String keyword) throws Exception {
        JSONObject p = new JSONObject();
        p.put("keyWord", keyword);
        p.put("page", "1");
        p.put("pageSize", "50");
        p.put("modelId", "0");
        p.put("searchPlatform", "tv");
        p.put("searchVersion", "5");
        p.put("index", "0");
        p.put("searchEntrance", "10");
        p.put("sequence", String.valueOf(System.currentTimeMillis()));
        p.put("supportAbility", "{\"showSportComp\":\"1\",\"audio\":\"1\"}");
        return p;
    }

    private void fetchHotWords() {
        io.execute(() -> {
            try {
                JSONObject raw = request(URL_HOTWORD, hotParams());
                final List<String> list = new ArrayList<>();
                JSONArray arr = raw.optJSONArray("hotWordList");
                if (arr != null) {
                    for (int i = 0; i < arr.length() && list.size() < 6; i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        String w = o.optString("wordName", "").trim();
                        if (!w.isEmpty() && !list.contains(w)) list.add(w);
                    }
                }
                ui.post(() -> {
                    if (list.isEmpty()) return;
                    hotWords.clear();
                    hotWords.addAll(list);
                    if (query.isEmpty() && suggestions.isEmpty()) renderSuggestions();
                });
            } catch (Exception ignored) { }
        });
    }

    private JSONObject hotParams() throws Exception {
        JSONObject p = new JSONObject();
        p.put("appType", "1");
        p.put("page", "1");
        p.put("pageSize", "10");
        p.put("inputType", "1");
        p.put("searchVersion", "1.3");
        p.put("sequence", String.valueOf(System.currentTimeMillis()));
        p.put("keyWord", "");
        p.put("index", "0");
        return p;
    }

    private void renderSuggestions() {
        sugRow.removeAllViews();
        chipViews.clear();
        final boolean fromSuggestions = !suggestions.isEmpty();
        final List<String> words = new ArrayList<>();
        if (fromSuggestions) {
            for (Sug s : suggestions) words.add(s.word);
        } else if (query.isEmpty() && !hotWords.isEmpty() && FeatureToggles.hotWords(SearchActivity.this)) {
            words.addAll(hotWords);
        }
        if (words.isEmpty()) {
            TextView hint = tv(barHint, px(24), SECONDARY_LABEL, 0);
            hint.setSingleLine(true);
            sugRow.addView(hint);
            return;
        }
        TextView label = tv(fromSuggestions ? "猜你想搜" : "热搜", px(24), SECONDARY_LABEL, 1);
        LinearLayout.LayoutParams lbp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lbp.rightMargin = px(14);
        sugRow.addView(label, lbp);
        for (int ci = 0; ci < words.size(); ci++) {
            final String word = words.get(ci);
            final int chipIndex = ci;
            TextView chip = tv(word, px(28), LABEL, 1);
            chip.setSingleLine(true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(px(24), 0, px(24), 0);
            chip.setBackground(shape(CHIP_FILL, px(24)));
            chip.setFocusable(true);
            chip.setClickable(true);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(48));
            clp.setMargins(px(5), 0, px(5), 0);
            chip.setLayoutParams(clp);
            chip.setOnFocusChangeListener((v, focused) -> {
                chip.animate().scaleX(focused ? 1.07f : 1f).scaleY(focused ? 1.07f : 1f).setDuration(140).start();
                chip.setBackground(shape(focused ? KEY_FOCUS : CHIP_FILL, px(24)));
                chip.setTextColor(focused ? INK : LABEL);
            });
            chip.setOnClickListener(v -> onTermClick(word));
            chip.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && chipIndex == 0 && !chipViews.isEmpty()) {
                    chipViews.get(chipViews.size() - 1).requestFocus();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && chipIndex == chipViews.size() - 1 && !chipViews.isEmpty()) {
                    chipViews.get(0).requestFocus();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    if (lastKey != null) { lastKey.requestFocus(); return true; }
                }
                return false;
            });
            sugRow.addView(chip);
            chipViews.add(chip);
        }
    }

    private void onTermClick(String word) {
        query = word;
        refreshQuery();
        focusFirstResultWhenReady = true;
        doSearch(word);
    }

    // ----------------------------------------------------------------- search

    private void searchFromQuery() {
        String q = query.trim();
        if (q.isEmpty()) return;
        String kw = q;
        if (!containsHan(q) && !suggestions.isEmpty()) kw = suggestions.get(0).word;
        focusFirstResultWhenReady = false;
        doSearch(kw);
    }

    private static boolean containsHan(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.UnicodeScript.of(s.charAt(i)) == Character.UnicodeScript.HAN) return true;
        }
        return false;
    }

    private void clearResults() {
        searchSeq++;
        focusFirstResultWhenReady = false;
        hits.clear();
        resRow.removeAllViews();
        resultsTitle.setText("搜索结果");
    }

    private void doSearch(final String keyword) {
        final int seq = ++searchSeq;
        if (pendingSuggest != null) ui.removeCallbacks(pendingSuggest);
        hits.clear();
        resRow.removeAllViews();
        resultsTitle.setText("搜索结果");
        statusView.setText("正在搜索 “" + keyword + "” …");
        resRow.post(() -> resScroll.scrollTo(0, 0));
        io.execute(() -> {
            try {
                JSONObject raw = request(URL_FIRST, searchParams(keyword));
                final List<Hit> list = parseHits(raw);
                ui.post(() -> {
                    if (seq != searchSeq) return;
                    hits.clear();
                    hits.addAll(list);
                    renderResults();
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (seq != searchSeq) return;
                    focusFirstResultWhenReady = false;
                    statusView.setText("搜索失败：" + shortError(e));
                });
            }
        });
    }

    private JSONObject searchParams(String keyword) throws Exception {
        JSONObject p = new JSONObject();
        p.put("keyWord", keyword);
        p.put("page", "1");
        p.put("pageSize", "30");
        p.put("inputType", "1");
        p.put("typeWriting", "3");
        p.put("appType", "1");
        p.put("actionType", "1");
        p.put("isSuperApp", "1");
        p.put("index", "0");
        p.put("searchVersion", "1.3");
        p.put("sequence", String.valueOf(System.currentTimeMillis()));
        return p;
    }

    private List<Hit> parseHits(JSONObject raw) {
        List<Hit> out = new ArrayList<>();
        JSONArray groups = raw.optJSONArray("searchResultList");
        if (groups == null) return out;
        java.util.HashSet<Long> seen = new java.util.HashSet<>();
        for (int g = 0; g < groups.length() && out.size() < 20; g++) {
            JSONObject group = groups.optJSONObject(g);
            if (group == null) continue;
            JSONArray data = group.optJSONArray("data");
            if (data == null) continue;
            for (int i = 0; i < data.length() && out.size() < 20; i++) {
                JSONObject item = data.optJSONObject(i);
                if (item == null) continue;
                long id = item.optLong("mediaId", 0);
                if (id <= 0 || !seen.add(id)) continue;
                Hit h = new Hit();
                h.id = id;
                h.title = stripTags(item.optString("mediaTitle", ""));
                h.vendor = item.optString("venderId", "");
                h.fee = item.optInt("isFee", 0) == 1;
                h.score = item.optString("score", "");
                h.poster = item.optString("verticalPoster", item.optString("poster", ""));
                out.add(h);
            }
        }
        return out;
    }

    private static String stripTags(String s) {
        if (s == null) return "";
        return s.replace("<start>", "").replace("</start>", "");
    }

    private static String vendorName(String id) {
        switch (id) {
            case "1002": return "爱奇艺";
            case "1007": return "优酷";
            case "1011": return "腾讯视频";
            case "1013": return "芒果TV";
            case "1015": return "华数";
            case "1001": return "搜狐";
            case "1025": return "酷然";
            default: return id.isEmpty() ? "其他" : ("片源 " + id);
        }
    }

    private void renderResults() {
        resRow.removeAllViews();
        if (hits.isEmpty()) {
            statusView.setText("没有找到影视结果，换个关键词试试");
            if (focusFirstResultWhenReady) {
                focusFirstResultWhenReady = false;
                if (lastKey != null) lastKey.requestFocus();
            }
            return;
        }
        for (final Hit h : hits) {
            resRow.addView(makeResultCard(h));
        }
        statusView.setText("找到 " + hits.size() + " 条结果");
        resRow.post(() -> resScroll.scrollTo(0, 0));
        if (focusFirstResultWhenReady) {
            focusFirstResultWhenReady = false;
            final View first = firstResultCard();
            if (first != null) resRow.post(first::requestFocus);
        }
    }

    /** 海报卡片：2:3 海报 + 片名 + 片源/会员信息；focused 时放大、提亮并浮起。 */
    private View makeResultCard(final Hit h) {
        final LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setFocusable(true);
        card.setClickable(true);
        card.setClipChildren(false);
        card.setClipToPadding(false);
        card.setPadding(px(8), px(8), px(8), px(10));
        card.setBackground(shape(0x00000000, px(20)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(184), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(px(10), px(8), px(10), px(8));
        card.setLayoutParams(lp);

        final ImageView poster = new ImageView(this);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        poster.setBackground(shape(0xff2c2c2e, px(14)));
        poster.setClipToOutline(true);
        poster.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), px(14));
            }
        });
        card.addView(poster, new LinearLayout.LayoutParams(px(168), px(252)));

        final TextView title = tv(h.title, px(24), LABEL, 1);
        title.setSingleLine(false);
        title.setMinLines(2);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setLineSpacing(px(2), 1f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = px(10);
        card.addView(title, tlp);

        String metaText = vendorName(h.vendor) + (h.fee ? " · 会员" : " · 免费") + ("1007".equals(h.vendor) ? " · 暂未接入" : "");
        final TextView meta = tv(metaText, px(20), SECONDARY_LABEL, 0);
        meta.setSingleLine(true);
        meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = px(4);
        card.addView(meta, mlp);

        loadPoster(poster, h.poster);
        card.setTag(h);
        card.setOnClickListener(v -> openHit(h));
        card.setOnFocusChangeListener((v, focused) -> {
            card.animate().scaleX(focused ? 1.07f : 1f).scaleY(focused ? 1.07f : 1f).setDuration(200).start();
            card.setBackground(shape(focused ? 0x1fffffff : 0x00000000, px(20)));
            title.setTextColor(focused ? LABEL : 0xffebebf5);
            meta.setTextColor(focused ? 0xccf5f5f7 : SECONDARY_LABEL);
        });
        card.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                if (lastKey != null) { lastKey.requestFocus(); return true; }
            }
            return false;
        });
        return card;
    }

    private void loadPoster(final ImageView image, final String url) {
        if (url == null || url.isEmpty()) {
            image.setTag(null);
            return;
        }
        image.setTag(url);
        Bitmap cached = posterCache.get(url);
        if (cached != null) {
            image.setImageBitmap(cached);
            return;
        }
        posterPool.execute(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(10000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "okhttp/3.12.0");
                int code = conn.getResponseCode();
                if (code >= 200 && code < 300) {
                    InputStream in = conn.getInputStream();
                    ByteArrayOutputStream imageBytes = new ByteArrayOutputStream();
                    byte[] chunk = new byte[8192];
                    int read;
                    while ((read = in.read(chunk)) > 0) imageBytes.write(chunk, 0, read);
                    in.close();
                    byte[] data = imageBytes.toByteArray();
                    // 卡片只显示 168x252，按目标尺寸降采样并用 RGB_565，避免把原图 ARGB 全解进内存
                    BitmapFactory.Options bounds = new BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
                    int sample = 1;
                    while (bounds.outWidth / sample > 360 || bounds.outHeight / sample > 520) sample *= 2;
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = sample;
                    opts.inPreferredConfig = Bitmap.Config.RGB_565;
                    final Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, opts);
                    if (bitmap != null) {
                        ui.post(() -> {
                            if (url.equals(image.getTag())) {
                                if (posterCache.size() > 100) posterCache.clear();
                                posterCache.put(url, bitmap);
                                image.setImageBitmap(bitmap);
                            }
                        });
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    // ------------------------------------------------------------ open vendor

    private void openHit(final Hit h) {
        if ("1002".equals(h.vendor) || "1015".equals(h.vendor)) {
            openInJuhaokan(h);
        } else if ("1011".equals(h.vendor)) {
            statusView.setText("正在解析腾讯片源 “" + h.title + "” …");
            io.execute(() -> {
                try {
                    JSONObject detail = request(URL_DETAIL + h.id + "_0_1", detailParams(h.id));
                    String cid = null;
                    JSONArray videos = detail.optJSONArray("videos");
                    if (videos != null) {
                        for (int vi = 0; vi < videos.length() && cid == null; vi++) {
                            JSONObject v = videos.optJSONObject(vi);
                            if (v == null) continue;
                            JSONArray ways = v.optJSONArray("play_ways");
                            if (ways == null) continue;
                            for (int wi = 0; wi < ways.length(); wi++) {
                                JSONObject w = ways.optJSONObject(wi);
                                if (w == null) continue;
                                if (!"1011".equals(w.optString("id", ""))) continue;
                                String paramStr = w.optString("video_play_param", "");
                                if (paramStr.isEmpty()) continue;
                                try {
                                    JSONObject param = new JSONObject(paramStr);
                                    String c = param.optString("cid", "");
                                    if (!c.isEmpty()) { cid = c; break; }
                                } catch (Exception ignored) { }
                            }
                        }
                    }
                    final String found = cid;
                    ui.post(() -> {
                        if (found == null || found.isEmpty()) {
                            statusView.setText("腾讯片源参数里没有找到 cid");
                        } else {
                            launchTencent(found, h.title);
                        }
                    });
                } catch (Exception e) {
                    ui.post(() -> statusView.setText("解析腾讯片源失败：" + shortError(e)));
                }
            });
        } else if ("1013".equals(h.vendor)) {
            openJuhaokanDirect(h);
        } else {
            openViaJumpParam(h);
        }
    }

    private JSONObject detailParams(long id) throws Exception {
        JSONObject p = new JSONObject();
        p.put("mediaId", String.valueOf(id));
        p.put("pageId", "1");
        p.put("venderId", "0");
        p.put("slim", "1");
        p.put("clip", "0");
        p.put("newDetail", "1");
        p.put("focusClip", "0");
        return p;
    }

    /**
     * 优酷/芒果等第三方片源：从聚好看详情的 jumpParam 读取原厂给的第三方跳转资源
     * （packageName / action / uri），直接按它拉起对应 TV App。
     */
    private void openViaJumpParam(final Hit h) {
        statusView.setText("正在解析 " + vendorName(h.vendor) + " 片源 “" + h.title + "” …");
        io.execute(() -> {
            try {
                JSONObject detail = request(URL_DETAIL + h.id + "_0_1", detailParams(h.id));
                String jump = detail.optString("jumpParam", "");
                if (jump.isEmpty()) {
                    ui.post(() -> statusView.setText(vendorName(h.vendor) + " 片源没有第三方跳转资源，暂未接入（“" + h.title + "”）"));
                    return;
                }
                JSONObject jp = new JSONObject(jump);
                JSONArray arr = jp.optJSONArray("startupUrl");
                String pkg = "", action = "", uri = "";
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        String k = o.optString("key", "");
                        String v = o.optString("value", "");
                        if ("packageName".equals(k)) pkg = v;
                        else if ("action".equals(k)) action = v;
                        else if ("uri".equals(k)) uri = v;
                    }
                }
                final String fPkg = pkg, fAction = action, fUri = uri;
                ui.post(() -> launchExternal(fPkg, fAction, fUri, h));
            } catch (Exception e) {
                ui.post(() -> statusView.setText("解析 " + vendorName(h.vendor) + " 片源失败：" + shortError(e)));
            }
        });
    }

    /**
     * 芒果（1013）：实测聚好看内置播放器可直接播放其片源（有水印、播放控件与选集入口），
     * 用 showDetail=0 直启起播，不再走外部跳转。
     */
    private void openJuhaokanDirect(Hit h) {
        try {
            JSONObject core = new JSONObject();
            core.put("id", h.id);
            core.put("title", h.title);
            core.put("productCode", "1");
            core.put("typeCode", "1001");
            core.put("videoId", 0);
            JSONObject root = new JSONObject();
            root.put("coreData", core);
            Intent i = new Intent("com.ju.vod.action.ContentDetail");
            i.setClassName("com.jamdeo.tv.vod", "com.jamdeo.tv.vod.detail.ContentDetailActivity");
            i.setData(Uri.parse("vod://detail?programSeriesId=" + h.id));
            i.putExtra("JU_ACTIVITY_STRING_PARAMETER", root.toString());
            i.putExtra("showDetail", 0);
            i.putExtra("com.jamdeo.UiInterpreter.EXTRA_DETAIL_VIEW_TRIGGER", 1);
            i.addFlags(0x18000000);
            startActivity(i);
            statusView.setText("已调用聚好看直启播放（芒果片源）：" + h.title);
        } catch (Exception e) {
            statusView.setText("未能调用聚好看：" + e.getMessage());
        }
    }

    private void launchExternal(String pkg, String action, String uri, Hit h) {
        if (uri.isEmpty()) {
            statusView.setText(vendorName(h.vendor) + " 片源跳转参数为空，暂未接入");
            return;
        }
        try {
            Intent i = new Intent();
            i.setAction(action.isEmpty() ? Intent.ACTION_VIEW : action);
            i.setData(Uri.parse(uri));
            if (!pkg.isEmpty()) i.setPackage(pkg);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            statusView.setText("已按聚好看跳转资源打开：" + h.title + "（" + (pkg.isEmpty() ? "第三方 App" : pkg) + "）");
        } catch (Exception e) {
            statusView.setText("未能打开 " + vendorName(h.vendor) + " App：" + e.getMessage());
        }
    }

    private void launchTencent(String cid, String title) {
        try {
            Intent i = new Intent("com.tencent.qqlivetv.open");
            i.setData(Uri.parse("tenvideo3://?action=1&cover_id=" + Uri.encode(cid)));
            i.setPackage("com.ktcp.csvideo");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            statusView.setText("已打开云视听极光：" + title + "（默认焦点在「全屏」，按确定开始播放）");
        } catch (Exception e) {
            statusView.setText("未能打开云视听极光：" + e.getMessage());
        }
    }

    /**
     * 聚好看内部片源（爱奇艺/华数）：直接打开聚好看原厂详情页，简介、主演、选集、全屏播放全部由原厂界面呈现。
     * 不再叠加自制选集层。
     */
    private void openInJuhaokan(Hit h) {
        try {
            JSONObject core = new JSONObject();
            core.put("id", h.id);
            core.put("title", h.title);
            core.put("productCode", "1");
            core.put("typeCode", "1001");
            core.put("videoId", 0);
            JSONObject root = new JSONObject();
            root.put("coreData", core);
            Intent i = new Intent("com.ju.vod.action.ContentDetail");
            i.setClassName("com.jamdeo.tv.vod", "com.jamdeo.tv.vod.detail.ContentDetailActivity");
            i.setData(Uri.parse("vod://detail?programSeriesId=" + h.id));
            i.putExtra("JU_ACTIVITY_STRING_PARAMETER", root.toString());
            i.addFlags(0x18000000);
            startActivity(i);
            statusView.setText("已打开聚好看原厂详情页：" + h.title + "（简介、选集、全屏播放由聚好看提供）");
        } catch (Exception e) {
            statusView.setText("未能调用聚好看：" + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- network

    /** 会话来源：assets（用户自建 APK 时可选嵌入）→ 外部私有目录 → 内部私有目录；公开版不内置任何凭据。 */
    static boolean sessionAvailable(android.content.Context c) {
        try {
            String[] assets = c.getAssets().list("");
            if (assets != null) for (String a : assets) if ("jhk_session.json".equals(a)) return true;
        } catch (Exception ignored) { }
        try {
            File ext = c.getExternalFilesDir(null);
            if (ext != null && new File(ext, "jhk_session.json").isFile()) return true;
        } catch (Exception ignored) { }
        try { if (new File(c.getFilesDir(), "jhk_session.json").isFile()) return true; } catch (Exception ignored) { }
        return false;
    }

    private void loadSession() {
        try {
            JSONObject o = null;
            Exception lastError = null;
            // 1) assets/jhk_session.json（可选，自建时放入；公开仓库不含此文件）
            try (InputStream in = getAssets().open("jhk_session.json")) {
                o = new JSONObject(readText(in));
            } catch (Exception e) { lastError = e; }
            // 2) /sdcard/Android/data/tv.c3s.guide.home/files/jhk_session.json（adb push 即可，无需 root）
            if (o == null) {
                try {
                    File ext = getExternalFilesDir(null);
                    if (ext != null) {
                        File f = new File(ext, "jhk_session.json");
                        if (f.isFile()) try (InputStream in = new FileInputStream(f)) { o = new JSONObject(readText(in)); } catch (Exception e) { lastError = e; }
                    }
                } catch (Exception e) { lastError = e; }
            }
            // 3) 应用内部私有目录（仅调试/自行写入时可用）
            if (o == null) {
                File f = new File(getFilesDir(), "jhk_session.json");
                if (f.isFile()) try (InputStream in = new FileInputStream(f)) { o = new JSONObject(readText(in)); } catch (Exception e) { lastError = e; }
            }
            if (o == null) {
                sessionParams = null; secret = null;
                statusView.setText("搜索未配置聚好看会话：请把 jhk_session.json 放到 Android/data/tv.c3s.guide.home/files/（详见 docs/Search.md）");
                return;
            }
            sessionParams = o.getJSONObject("params");
            secret = o.getString("secret");
            statusView.setText("");
        } catch (Exception e) {
            statusView.setText("加载搜索凭据失败：" + shortError(e));
        }
    }

    private static String readText(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String shortError(Exception e) {
        String m = e.getMessage();
        if (m == null) m = e.getClass().getSimpleName();
        return m.length() > 120 ? m.substring(0, 120) + "…" : m;
    }

    private JSONObject request(String base, JSONObject extra) throws Exception {
        if (sessionParams == null || secret == null) throw new IllegalStateException("搜索凭据未加载");
        TreeMap<String, String> params = new TreeMap<>();
        Iterator<String> keys = sessionParams.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            if (k.startsWith("_")) continue;
            Object v = sessionParams.opt(k);
            if (v == null || v == JSONObject.NULL) continue;
            params.put(k, String.valueOf(v));
        }
        long now = System.currentTimeMillis();
        params.put("timeStamp", String.valueOf(now / 1000));
        params.put("timeStampMS", String.valueOf(now));
        Iterator<String> ex = extra.keys();
        while (ex.hasNext()) {
            String k = ex.next();
            params.put(k, extra.optString(k, ""));
        }
        StringBuilder canonical = new StringBuilder();
        for (Map.Entry<String, String> en : params.entrySet()) {
            if (en.getValue() == null || en.getValue().isEmpty()) continue;
            if (canonical.length() > 0) canonical.append('&');
            canonical.append(en.getKey()).append('=').append(en.getValue());
        }
        MessageDigest md = MessageDigest.getInstance("MD5");
        md.update(canonical.toString().getBytes(StandardCharsets.UTF_8));
        md.update(secret.getBytes(StandardCharsets.UTF_8));
        String sign = android.util.Base64.encodeToString(md.digest(), android.util.Base64.NO_WRAP);

        StringBuilder url = new StringBuilder(base).append('?');
        boolean first = true;
        for (Map.Entry<String, String> en : params.entrySet()) {
            if (!first) url.append('&');
            first = false;
            url.append(URLEncoder.encode(en.getKey(), "UTF-8")).append('=').append(URLEncoder.encode(en.getValue(), "UTF-8"));
        }
        String currentUrl = url.toString();
        int code = 0;
        String body = "";
        for (int hop = 0; hop < 4; hop++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(currentUrl).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "okhttp/3.12.0");
            conn.setRequestProperty("X-Sign-For", sign);
            code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) break;
                currentUrl = new URL(new URL(currentUrl), loc).toString();
                body = "";
                continue;
            }
            InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            body = "";
            if (is != null) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
                is.close();
                body = new String(bo.toByteArray(), StandardCharsets.UTF_8);
            }
            conn.disconnect();
            break;
        }
        if (code < 200 || code >= 300) throw new IllegalStateException("HTTP " + code + " " + (body.length() > 100 ? body.substring(0, 100) : body));
        JSONObject result = new JSONObject(body);
        if (result.has("resultCode") && result.optInt("resultCode", 0) != 0) throw new IllegalStateException("接口拒绝：" + body.substring(0, Math.min(120, body.length())));
        return result;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (pendingSuggest != null) ui.removeCallbacks(pendingSuggest);
        io.shutdownNow();
        posterPool.shutdownNow();
    }
}
