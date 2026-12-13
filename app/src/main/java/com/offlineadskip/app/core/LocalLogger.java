package com.offlineadskip.app.core;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/** 本地运行日志：内存环形缓存 + 应用私有目录文件，带体积上限。 */
public class LocalLogger {

    private static final int MEMORY_LIMIT = 120;
    private static final long FILE_LIMIT = 256L * 1024L;
    private static final int KEEP_LINES = 800;

    private final File logFile;
    private final AppPreferences preferences;
    private final SimpleDateFormat formatter =
            new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA);
    private final Deque<String> memory = new ArrayDeque<String>();

    public LocalLogger(Context context) {
        File directory = new File(context.getApplicationContext().getFilesDir(), "logs");
        if (!directory.exists()) {
            directory.mkdirs();
        }
        logFile = new File(directory, "skip.log");
        preferences = new AppPreferences(context);
    }

    public synchronized void i(String message) {
        append("I", message);
    }

    public synchronized void w(String message) {
        append("W", message);
    }

    public synchronized void d(String message) {
        if (!preferences.isDebugLogEnabled()) {
            return;
        }
        append("D", message);
    }

    public synchronized String recent() {
        StringBuilder builder = new StringBuilder();
        for (String line : memory) {
            builder.append(line).append('\n');
        }
        return builder.toString();
    }

    public synchronized void clear() {
        memory.clear();
        if (logFile.exists()) {
            logFile.delete();
        }
    }

    private void append(String level, String message) {
        String line = formatter.format(new Date()) + " " + level + " " + message;
        memory.addLast(line);
        while (memory.size() > MEMORY_LIMIT) {
            memory.removeFirst();
        }
        try {
            if (logFile.length() > FILE_LIMIT) {
                rotate();
            }
            PrintWriter writer = new PrintWriter(new FileOutputStream(logFile, true));
            try {
                writer.println(line);
            } finally {
                writer.close();
            }
        } catch (Exception ignored) {
            // 日志失败不能影响跳过主流程
        }
    }

    private void rotate() {
        try {
            List<String> lines = new ArrayList<String>();
            BufferedReader reader = new BufferedReader(new FileReader(logFile));
            try {
                String line;
                while ((line = reader.readLine()) != null) {
                    lines.add(line);
                }
            } finally {
                reader.close();
            }
            int start = Math.max(0, lines.size() - KEEP_LINES);
            FileWriter writer = new FileWriter(logFile, false);
            try {
                for (int i = start; i < lines.size(); i++) {
                    writer.write(lines.get(i));
                    writer.write('\n');
                }
            } finally {
                writer.close();
            }
        } catch (Exception ignored) {
            // 轮转失败时继续追加，最多只是文件稍大
        }
    }

    /** 仅供诊断：返回日志文件绝对路径。 */
    public String filePath() {
        return logFile.getAbsolutePath();
    }

}
