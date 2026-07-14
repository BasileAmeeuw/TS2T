package com.jdc.speechtotext.history;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Manages local session history for TS2T.
 * Sessions are stored as text files in %LOCALAPPDATA%/TS2T/history/ (Windows)
 * or ~/.s2t/history/ (other OS).
 */
public class SessionHistory {

    private static final SimpleDateFormat FILE_FORMAT = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss");
    private static final SimpleDateFormat DISPLAY_FORMAT = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss");

    private static File getHistoryDir() {
        String base;
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null && !localAppData.isEmpty()) {
            base = localAppData + File.separator + "TS2T";
        } else {
            base = System.getProperty("user.home") + File.separator + ".ts2t";
        }
        File dir = new File(base, "history");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static void saveSession(String text) throws IOException {
        if (text == null || text.trim().isEmpty()) return;
        File dir = getHistoryDir();
        String filename = "session_" + FILE_FORMAT.format(new Date()) + ".txt";
        File file = new File(dir, filename);
        try (PrintWriter w = new PrintWriter(new OutputStreamWriter(new FileOutputStream(file), "UTF-8"))) {
            w.print(text);
        }
    }

    public static List<SessionEntry> listSessions() {
        List<SessionEntry> sessions = new ArrayList<>();
        File dir = getHistoryDir();
        File[] files = dir.listFiles(new FilenameFilter() {
            public boolean accept(File d, String name) {
                return name.startsWith("session_") && name.endsWith(".txt");
            }
        });
        if (files == null) return sessions;

        Arrays.sort(files, new Comparator<File>() {
            public int compare(File a, File b) {
                return b.getName().compareTo(a.getName());
            }
        });

        for (File f : files) {
            String name = f.getName();
            String dateStr = name.substring(8, name.length() - 4);
            String displayDate;
            try {
                Date d = FILE_FORMAT.parse(dateStr);
                displayDate = DISPLAY_FORMAT.format(d);
            } catch (Exception e) {
                displayDate = dateStr;
            }

            String preview = "";
            try {
                BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
                String line = br.readLine();
                br.close();
                if (line != null) {
                    preview = line.length() > 80 ? line.substring(0, 80) + "..." : line;
                }
            } catch (Exception ignored) {
            }

            long sizeKb = f.length() / 1024;
            sessions.add(new SessionEntry(f, displayDate, preview, sizeKb));
        }
        return sessions;
    }

    public static String loadSession(File file) throws IOException {
        StringBuilder sb = new StringBuilder();
        BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
        String line;
        while ((line = br.readLine()) != null) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(line);
        }
        br.close();
        return sb.toString();
    }

    public static class SessionEntry {
        public final File file;
        public final String date;
        public final String preview;
        public final long sizeKb;

        public SessionEntry(File file, String date, String preview, long sizeKb) {
            this.file = file;
            this.date = date;
            this.preview = preview;
            this.sizeKb = sizeKb;
        }

        public String toString() {
            return date + " (" + sizeKb + " Ko) - " + preview;
        }
    }
}
