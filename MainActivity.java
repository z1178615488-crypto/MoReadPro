package com.moread.app;

import android.app.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.graphics.drawable.GradientDrawable;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.Html;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

public class MainActivity extends Activity {

    private static final int PICK = 100;

    private SharedPreferences prefs;
    private File directory;
    private File current;

    private LinearLayout root;
    private LinearLayout shelf;
    private ScrollView scroll;
    private TextView text;
    private TextView progress;
    private TextView readerTitle;
    private ImageView image;

    private PdfRenderer pdf;
    private ParcelFileDescriptor descriptor;

    private final List<String> chapters =
            new ArrayList<>();

    private final ExecutorService worker =
            Executors.newSingleThreadExecutor();

    private int page = 0;
    private int fontSize = 21;
    private int theme = 1;
    private int generation = 0;

    private boolean reading = false;
    private boolean ready = false;
    private boolean keepScreen = false;

    private final String[] backgrounds = {
            "#FFFFFF",
            "#F8F0DB",
            "#DCEBD5",
            "#191B20"
    };

    private final String[] foregrounds = {
            "#262A32",
            "#51452F",
            "#334638",
            "#D4D8E2"
    };

    @Override
    protected void onCreate(Bundle state) {

        super.onCreate(state);

        prefs = getSharedPreferences(
                "MoReadPro",
                MODE_PRIVATE
        );

        directory = new File(
                getFilesDir(),
                "books"
        );

        directory.mkdirs();

        fontSize = prefs.getInt("font", 21);
        theme = prefs.getInt("theme", 1);
        keepScreen = prefs.getBoolean(
                "keepScreen", false
        );

        showShelf();
    }

    private int dp(int value) {

        return Math.round(
                value * getResources()
                        .getDisplayMetrics().density
        );
    }

    private int color(String value) {
        return Color.parseColor(value);
    }

    private LinearLayout box(int direction) {

        LinearLayout layout =
                new LinearLayout(this);

        layout.setOrientation(direction);

        return layout;
    }

    private LinearLayout.LayoutParams weight() {

        return new LinearLayout.LayoutParams(
                0, -2, 1
        );
    }

    private LinearLayout.LayoutParams expand() {

        return new LinearLayout.LayoutParams(
                -1, 0, 1
        );
    }

    private TextView label(String value, int size) {

        TextView view = new TextView(this);

        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color("#282E3A"));

        return view;
    }

    private GradientDrawable rounded(
            String value, int radius
    ) {

        GradientDrawable background =
                new GradientDrawable();

        background.setColor(color(value));

        background.setCornerRadius(dp(radius));

        return background;
    }

    private Button button(
            String title,
            View.OnClickListener listener
    ) {

        Button view = new Button(this);

        view.setText(title);
        view.setTextSize(14);
        view.setAllCaps(false);
        view.setMinimumWidth(0);
        view.setMinWidth(0);

        view.setPadding(
                dp(12), dp(8),
                dp(12), dp(8)
        );

        view.setTextColor(color("#3F60CC"));

        view.setBackground(
                rounded("#E6ECFF", 12)
        );

        view.setOnClickListener(listener);

        return view;
    }

    private void toast(String message) {

        Toast.makeText(
                this,
                message,
                Toast.LENGTH_SHORT
        ).show();
    }

    private void setScreen(LinearLayout layout) {

        root = layout;

        root.setFitsSystemWindows(true);

        setContentView(root);
    }

    private String extension(File file) {

        String name = file.getName();

        return name.substring(
                name.lastIndexOf('.') + 1
        ).toLowerCase(Locale.ROOT);
    }

    private String title(File file) {

        return prefs.getString(
                file.getName() + "_title",
                file.getName()
        );
    }

    // ==========================
    // 我的书架
    // ==========================

    private void showShelf() {

        savePosition();

        generation++;

        reading = false;
        ready = false;

        closePdf();

        chapters.clear();

        current = null;

        getWindow().clearFlags(
                WindowManager.LayoutParams
                        .FLAG_KEEP_SCREEN_ON
        );

        LinearLayout screen =
                box(LinearLayout.VERTICAL);

        screen.setBackgroundColor(
                color("#F4F6FB")
        );

        screen.setPadding(
                dp(19), dp(22),
                dp(19), dp(12)
        );

        setScreen(screen);

        LinearLayout top =
                box(LinearLayout.HORIZONTAL);

        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView logo = label("墨阅 Pro", 29);

        logo.setTypeface(
                Typeface.DEFAULT,
                Typeface.BOLD
        );

        logo.setTextColor(color("#3457C8"));

        top.addView(logo, weight());

        Button add = button(
                "＋ 导入",
                v -> pickBooks()
        );

        add.setTextColor(Color.WHITE);

        add.setBackground(
                rounded("#4569E8", 14)
        );

        top.addView(add);

        root.addView(top);

        TextView subtitle = label(
                "一本书，一个世界。",
                15
        );

        subtitle.setTextColor(
                color("#8994AA")
        );

        subtitle.setPadding(
                0, dp(8), 0, dp(18)
        );

        root.addView(subtitle);

        EditText search = new EditText(this);

        search.setHint("搜索我的书籍");

        search.setSingleLine(true);

        search.setTextSize(16);

        search.setTextColor(color("#303747"));

        search.setHintTextColor(
                color("#939DB0")
        );

        search.setBackground(
                rounded("#FFFFFF", 15)
        );

        search.setPadding(
                dp(18), dp(13),
                dp(18), dp(13)
        );

        root.addView(search);

        TextView heading = label(
                "我的书架", 20
        );

        heading.setTypeface(
                Typeface.DEFAULT,
                Typeface.BOLD
        );

        heading.setPadding(
                0, dp(22), 0, dp(12)
        );

        root.addView(heading);

        ScrollView container =
                new ScrollView(this);

        shelf = box(LinearLayout.VERTICAL);

        container.addView(shelf);

        root.addView(container, expand());

        TextView footer = label(
                "长按书籍可移除 · 本地离线阅读",
                13
        );

        footer.setGravity(Gravity.CENTER);

        footer.setTextColor(color("#929BAD"));

        footer.setPadding(
                0, dp(10), 0, dp(5)
        );

        root.addView(footer);

        search.addTextChangedListener(
                new TextWatcher() {

                    @Override
                    public void beforeTextChanged(
                            CharSequence s,
                            int start,
                            int count,
                            int after
                    ) {
                    }

                    @Override
                    public void onTextChanged(
                            CharSequence s,
                            int start,
                            int before,
                            int count
                    ) {

                        refreshShelf(
                                s.toString()
                        );
                    }

                    @Override
                    public void afterTextChanged(
                            Editable s
                    ) {
                    }
                }
        );

        refreshShelf("");
    }

    private void refreshShelf(String keyword) {

        shelf.removeAllViews();

        File[] files = directory.listFiles(
                file -> file.isFile()
                        && !file.getName()
                        .endsWith(".part")
        );

        if (files == null) {
            files = new File[0];
        }

        Arrays.sort(
                files,
                (a, b) -> Long.compare(
                        prefs.getLong(
                                b.getName() + "_time", 0
                        ),
                        prefs.getLong(
                                a.getName() + "_time", 0
                        )
                )
        );

        int count = 0;

        for (File file : files) {

            String name = title(file);

            if (!name.toLowerCase(Locale.ROOT)
                    .contains(
                            keyword.toLowerCase(
                                    Locale.ROOT
                            ).trim()
                    )) {
                continue;
            }

            count++;

            LinearLayout card =
                    box(LinearLayout.HORIZONTAL);

            card.setGravity(
                    Gravity.CENTER_VERTICAL
            );

            card.setBackground(
                    rounded("#FFFFFF", 18)
            );

            card.setPadding(
                    dp(14), dp(15),
                    dp(14), dp(15)
            );

            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(
                            -1, -2
                    );

            params.bottomMargin = dp(13);

            card.setLayoutParams(params);

            String[] colors = {
                    "#4169B8",
                    "#528979",
                    "#BD865D",
                    "#8664B2",
                    "#AC5F72",
                    "#407B96"
            };

            int index = Math.floorMod(
                    name.hashCode(),
                    colors.length
            );

            TextView cover = label(
                    extension(file)
                            .toUpperCase(Locale.ROOT),
                    16
            );

            cover.setGravity(Gravity.CENTER);

            cover.setTextColor(Color.WHITE);

            cover.setTypeface(
                    Typeface.DEFAULT,
                    Typeface.BOLD
            );

            cover.setBackground(
                    rounded(colors[index], 9)
            );

            card.addView(
                    cover,
                    new LinearLayout.LayoutParams(
                            dp(68), dp(94)
                    )
            );

            LinearLayout info =
                    box(LinearLayout.VERTICAL);

            info.setPadding(
                    dp(16), 0, 0, 0
            );

            TextView nameView = label(name, 18);

            nameView.setMaxLines(2);

            nameView.setTypeface(
                    Typeface.DEFAULT,
                    Typeface.BOLD
            );

            nameView.setEllipsize(
                    TextUtils.TruncateAt.END
            );

            info.addView(nameView);

            int percent = prefs.getInt(
                    file.getName() + "_progress", 0
            );

            TextView status = label(
                    percent > 0
                            ? "已阅读 " + percent + "%"
                            : "尚未阅读",
                    14
            );

            status.setTextColor(
                    color("#8290A6")
            );

            status.setPadding(
                    0, dp(10), 0, dp(5)
            );

            info.addView(status);

            ProgressBar bar = new ProgressBar(
                    this,
                    null,
                    android.R.attr
                            .progressBarStyleHorizontal
            );

            bar.setMax(100);
            bar.setProgress(percent);

            info.addView(bar);

            card.addView(info, weight());

            card.setOnClickListener(
                    v -> openBook(file)
            );

            card.setOnLongClickListener(v -> {

                new AlertDialog.Builder(this)
                        .setTitle("移除书籍")
                        .setMessage(
                                "确定移除《"
                                + name
                                + "》吗？\n"
                                + "不会删除原始文件。"
                        )
                        .setPositiveButton(
                                "移除",
                                (dialog, which) -> {

                                    if (file.delete()) {

                                        String id =
                                                file.getName();

                                        prefs.edit()
                                                .remove(id + "_title")
                                                .remove(id + "_page")
                                                .remove(id + "_scroll")
                                                .remove(id + "_time")
                                                .remove(id + "_progress")
                                                .remove(id + "_marks")
                                                .apply();

                                        showShelf();

                                    } else {

                                        toast("删除失败");
                                    }
                                }
                        )
                        .setNegativeButton(
                                "取消", null
                        )
                        .show();

                return true;
            });

            shelf.addView(card);
        }

        if (count == 0) {

            TextView empty = label(
                    keyword.isEmpty()
                    ? "书架还是空的\n\n"
                    + "点击右上角「＋ 导入」\n"
                    + "添加你的第一本电子书\n\n"
                    + "TXT · EPUB · PDF · MD"
                    : "没有找到相关书籍",
                    17
            );

            empty.setGravity(Gravity.CENTER);

            empty.setTextColor(
                    color("#8994AA")
            );

            empty.setPadding(
                    0, dp(90), 0, 0
            );

            shelf.addView(empty);
        }
    }

    // ==========================
    // 导入书籍
    // ==========================

    private void pickBooks() {

        Intent intent = new Intent(
                Intent.ACTION_OPEN_DOCUMENT
        );

        intent.addCategory(
                Intent.CATEGORY_OPENABLE
        );

        intent.setType("*/*");

        intent.putExtra(
                Intent.EXTRA_ALLOW_MULTIPLE,
                true
        );

        try {

            startActivityForResult(
                    intent, PICK
            );

        } catch (ActivityNotFoundException e) {

            toast("找不到系统文件管理器");
        }
    }

    @Override
    protected void onActivityResult(
            int request,
            int result,
            Intent data
    ) {

        super.onActivityResult(
                request, result, data
        );

        if (request != PICK
                || result != RESULT_OK
                || data == null) {
            return;
        }

        List<Uri> list = new ArrayList<>();

        if (data.getClipData() != null) {

            ClipData clip = data.getClipData();

            for (int i = 0;
                 i < clip.getItemCount();
                 i++) {

                list.add(
                        clip.getItemAt(i).getUri()
                );
            }

        } else if (data.getData() != null) {

            list.add(data.getData());
        }

        toast("正在导入书籍…");

        worker.execute(() -> {

            int success = 0;

            for (Uri uri : list) {

                try {

                    importFile(uri);

                    success++;

                } catch (Exception ignored) {
                }
            }

            int total = success;

            runOnUiThread(() -> {

                if (isDestroyed()) {
                    return;
                }

                toast(
                        "成功导入 " + total
                        + " 本，失败 "
                        + (list.size() - total)
                        + " 本"
                );

                if (!reading) {
                    showShelf();
                }
            });
        });
    }

    private void importFile(Uri uri)
            throws Exception {

        String name = null;

        try (Cursor cursor =
                     getContentResolver().query(
                             uri, null,
                             null, null, null
                     )) {

            if (cursor != null
                    && cursor.moveToFirst()) {

                int index = cursor.getColumnIndex(
                        OpenableColumns.DISPLAY_NAME
                );

                if (index >= 0) {

                    name = cursor.getString(index);
                }
            }
        }

        if (name == null
                || !name.contains(".")) {

            throw new IOException();
        }

        int dot = name.lastIndexOf('.');

        String ext = name.substring(dot + 1)
                .toLowerCase(Locale.ROOT);

        if (!Arrays.asList(
                "txt", "md", "epub", "pdf"
        ).contains(ext)) {

            throw new IOException();
        }

        String id = UUID.randomUUID()
                .toString() + "." + ext;

        File target = new File(directory, id);

        File temp = new File(
                directory, id + ".part"
        );

        long limit = (
                ext.equals("txt")
                        || ext.equals("md")
        ) ? 16L * 1024 * 1024
          : 200L * 1024 * 1024;

        try {

            try (
                    InputStream input =
                            getContentResolver()
                                    .openInputStream(uri);

                    OutputStream output =
                            new FileOutputStream(temp)
            ) {

                if (input == null) {
                    throw new IOException();
                }

                byte[] buffer = new byte[16384];

                int length;
                long total = 0;

                while ((length =
                        input.read(buffer)) != -1) {

                    total += length;

                    if (total > limit) {
                        throw new IOException();
                    }

                    output.write(
                            buffer, 0, length
                    );
                }

                if (total == 0) {
                    throw new IOException();
                }
            }

            if (!temp.renameTo(target)) {
                throw new IOException();
            }

            prefs.edit()
                    .putString(
                            id + "_title",
                            name.substring(0, dot)
                    )
                    .putLong(
                            id + "_time",
                            System.currentTimeMillis()
                    )
                    .apply();

        } finally {

            if (temp.exists()) {
                temp.delete();
            }
        }
    }

    // ==========================
    // 阅读界面
    // ==========================

    private void openBook(File file) {

        current = file;

        reading = true;
        ready = false;

        chapters.clear();

        int token = ++generation;

        page = prefs.getInt(
                file.getName() + "_page", 0
        );

        prefs.edit()
                .putLong(
                        file.getName() + "_time",
                        System.currentTimeMillis()
                )
                .apply();

        LinearLayout screen =
                box(LinearLayout.VERTICAL);

        screen.setPadding(
                dp(10), dp(10),
                dp(10), dp(10)
        );

        setScreen(screen);

        LinearLayout top =
                box(LinearLayout.HORIZONTAL);

        top.setGravity(Gravity.CENTER_VERTICAL);

        top.addView(
                button("返回", v -> showShelf())
        );

        readerTitle = label(title(file), 16);

        readerTitle.setSingleLine(true);

        readerTitle.setEllipsize(
                TextUtils.TruncateAt.END
        );

        readerTitle.setGravity(Gravity.CENTER);

        top.addView(readerTitle, weight());

        top.addView(
                button("书签", v -> bookmarks())
        );

        top.addView(
                button("设置", v -> settings())
        );

        root.addView(top);

        scroll = new ScrollView(this);

        scroll.setFillViewport(true);

        root.addView(scroll, expand());

        text = label(
                "正在加载电子书…", fontSize
        );

        text.setLineSpacing(dp(8), 1.12f);

        text.setPadding(
                dp(16), dp(24),
                dp(16), dp(35)
        );

        text.setTextIsSelectable(true);

        image = new ImageView(this);

        image.setAdjustViewBounds(true);

        image.setScaleType(
                ImageView.ScaleType.FIT_CENTER
        );

        boolean isPdf =
                extension(file).equals("pdf");

        scroll.addView(
                isPdf ? image : text,
                new ScrollView.LayoutParams(
                        -1, -2
                )
        );

        LinearLayout bottom =
                box(LinearLayout.HORIZONTAL);

        bottom.setGravity(Gravity.CENTER_VERTICAL);

        bottom.addView(
                button("上一页", v -> turn(-1))
        );

        progress = label("加载中", 14);

        progress.setGravity(Gravity.CENTER);

        progress.setOnClickListener(
                v -> jump()
        );

        bottom.addView(progress, weight());

        bottom.addView(
                button("下一页", v -> turn(1))
        );

        root.addView(bottom);

        applyTheme();

        updateScreenFlag();

        if (isPdf) {

            try {

                descriptor =
                        ParcelFileDescriptor.open(
                                file,
                                ParcelFileDescriptor
                                        .MODE_READ_ONLY
                        );

                pdf = new PdfRenderer(descriptor);

                if (pdf.getPageCount() == 0) {
                    throw new IOException();
                }

                page = Math.max(
                        0,
                        Math.min(
                                page,
                                pdf.getPageCount() - 1
                        )
                );

                ready = true;

                display(
                        prefs.getInt(
                                file.getName()
                                        + "_scroll", 0
                        )
                );

            } catch (Exception e) {

                ready = false;

                toast("PDF 无法打开或已加密");

                showShelf();
            }

            return;
        }

        worker.execute(() -> {

            try {

                List<String> result;

                if (extension(file)
                        .equals("epub")) {

                    result = readEpub(file);

                } else {

                    result = readText(file);
                }

                runOnUiThread(() -> {

                    if (token != generation
                            || isDestroyed()) {
                        return;
                    }

                    chapters.addAll(result);

                    page = Math.max(
                            0,
                            Math.min(
                                    page,
                                    chapters.size() - 1
                            )
                    );

                    ready = true;

                    display(
                            prefs.getInt(
                                    file.getName()
                                            + "_scroll", 0
                            )
                    );
                });

            } catch (Exception e) {

                runOnUiThread(() -> {

                    if (token == generation
                            && !isDestroyed()) {

                        toast(
                                "打开失败，文件可能损坏、"
                                + "过大或格式不兼容"
                        );

                        showShelf();
                    }
                });
            }
        });
    }

    // ==========================
    // TXT 阅读
    // ==========================

    private byte[] readBytes(
            InputStream input,
            int limit
    ) throws IOException {

        ByteArrayOutputStream output =
                new ByteArrayOutputStream();

        byte[] buffer = new byte[8192];

        int length;

        while ((length =
                input.read(buffer)) != -1) {

            if (output.size() + length > limit) {
                throw new IOException();
            }

            output.write(buffer, 0, length);
        }

        return output.toByteArray();
    }

    private List<String> readText(File file)
            throws Exception {

        byte[] bytes;

        try (InputStream input =
                     new FileInputStream(file)) {

            bytes = readBytes(
                    input,
                    16 * 1024 * 1024
            );
        }

        String content;

        if (bytes.length >= 2
                && ((bytes[0] == -1
                && bytes[1] == -2)
                || (bytes[0] == -2
                && bytes[1] == -1))) {

            content = new String(
                    bytes,
                    StandardCharsets.UTF_16
            );

        } else {

            try {

                content = StandardCharsets.UTF_8
                        .newDecoder()
                        .decode(
                                ByteBuffer.wrap(bytes)
                        )
                        .toString();

            } catch (CharacterCodingException e) {

                content = new String(
                        bytes,
                        Charset.forName("GB18030")
                );
            }
        }

        content = content.replace(
                "\uFEFF", ""
        );

        List<String> result =
                new ArrayList<>();

        splitText(content, result);

        if (result.isEmpty()) {
            result.add("暂无文字内容");
        }

        return result;
    }

    private void splitText(
            String content,
            List<String> result
    ) {

        int start = 0;

        while (start < content.length()) {

            int end = Math.min(
                    start + 6000,
                    content.length()
            );

            if (end < content.length()) {

                int newline =
                        content.lastIndexOf(
                                '\n', end
                        );

                if (newline > start + 3000) {

                    end = newline + 1;
                }

                if (Character.isHighSurrogate(
                        content.charAt(end - 1)
                )) {
                    end--;
                }
            }

            result.add(
                    content.substring(start, end)
            );

            start = end;
        }
    }

    // ==========================
    // EPUB 阅读
    // ==========================

    private XmlPullParser parser(byte[] data)
            throws Exception {

        XmlPullParser xml =
                Xml.newPullParser();

        xml.setFeature(
                XmlPullParser.FEATURE_PROCESS_DOCDECL,
                false
        );

        xml.setInput(
                new ByteArrayInputStream(data),
                null
        );

        return xml;
    }

    private byte[] zipRead(
            ZipFile zip,
            String path,
            int limit
    ) throws Exception {

        ZipEntry entry = zip.getEntry(path);

        if (entry == null
                || entry.isDirectory()) {

            throw new IOException();
        }

        try (InputStream input =
                     zip.getInputStream(entry)) {

            return readBytes(input, limit);
        }
    }

    private List<String> readEpub(File file)
            throws Exception {

        List<String> result =
                new ArrayList<>();

        try (ZipFile zip = new ZipFile(file)) {

            XmlPullParser xml = parser(
                    zipRead(
                            zip,
                            "META-INF/container.xml",
            
