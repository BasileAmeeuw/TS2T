package com.jdc.speechtotext.model;

import javax.swing.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Manages Vosk speech recognition models for multiple languages.
 * Models are bundled as zips inside the JAR and extracted to a hidden
 * cache directory (%LOCALAPPDATA%/TS2T/ on Windows, ~/.ts2t/ elsewhere)
 * so that the user only sees a single JAR file.
 */
public class ModelManager {

    private static final Map<String, String> MODEL_NAMES = new LinkedHashMap<>();
    private static final Map<String, String> MODEL_URLS = new LinkedHashMap<>();
    static {
        MODEL_NAMES.put("fr", "vosk-model-small-fr-0.22");
        MODEL_NAMES.put("en", "vosk-model-small-en-us-0.15");
        MODEL_NAMES.put("nl", "vosk-model-small-nl-0.22");
        MODEL_URLS.put("fr", "https://alphacephei.com/vosk/models/vosk-model-small-fr-0.22.zip");
        MODEL_URLS.put("en", "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip");
        MODEL_URLS.put("nl", "https://alphacephei.com/vosk/models/vosk-model-small-nl-0.22.zip");
    }

    private static final Map<String, String> modelPaths = new HashMap<>();

    public static String getModelPath(String langCode) {
        return modelPaths.get(langCode);
    }

    /** @deprecated use getModelPath(String) */
    public static String getModelPath() {
        return modelPaths.get("fr");
    }

    public static Set<String> getSupportedLanguages() {
        return MODEL_NAMES.keySet();
    }

    /**
     * Returns the hidden cache directory for TS2T models.
     * Windows: %LOCALAPPDATA%/TS2T/models
     * Others:  ~/.ts2t/models
     */
    private static File getCacheDir() {
        String base;
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null && !localAppData.isEmpty()) {
            base = localAppData + File.separator + "TS2T";
        } else {
            base = System.getProperty("user.home") + File.separator + ".ts2t";
        }
        return new File(base, "models");
    }

    /**
     * Ensures models for all supported languages are available.
     */
    public static boolean ensureModel(JFrame parent,
                                      Consumer<String> statusCallback,
                                      IntConsumer progressCallback) {
        boolean allOk = true;
        for (String lang : MODEL_NAMES.keySet()) {
            if (!ensureModelForLang(lang, parent, statusCallback, progressCallback)) {
                allOk = false;
            }
        }
        return allOk;
    }

    private static boolean ensureModelForLang(String langCode, JFrame parent,
                                              Consumer<String> statusCallback,
                                              IntConsumer progressCallback) {
        String modelDirName = MODEL_NAMES.get(langCode);
        if (modelDirName == null) return false;

        statusCallback.accept("V\u00e9rification mod\u00e8le " + langCode.toUpperCase() + "...");

        File cacheDir = getCacheDir();

        // 1. Check if already extracted in cache
        String cachedPath = cacheDir.getAbsolutePath() + File.separator + modelDirName;
        if (isValidModelDir(cachedPath)) {
            modelPaths.put(langCode, cachedPath);
            statusCallback.accept("Mod\u00e8le " + langCode.toUpperCase() + " trouv\u00e9 (cache)");
            return true;
        }

        // 2. Extract from JAR resources (bundled model) into cache
        String jarZip = "/models/" + modelDirName + ".zip";
        InputStream jarStream = ModelManager.class.getResourceAsStream(jarZip);
        if (jarStream != null) {
            statusCallback.accept("Extraction mod\u00e8le " + langCode.toUpperCase() + " depuis le JAR...");
            try {
                if (!cacheDir.exists()) cacheDir.mkdirs();
                File tempZip = new File(cacheDir, modelDirName + ".zip");
                copyStream(jarStream, tempZip);
                jarStream.close();
                unzip(tempZip, cacheDir);
                tempZip.delete();

                if (isValidModelDir(cachedPath)) {
                    modelPaths.put(langCode, cachedPath);
                    statusCallback.accept("Mod\u00e8le " + langCode.toUpperCase() + " extrait");
                    return true;
                }
                File found = findValidModelIn(cacheDir);
                if (found != null) {
                    modelPaths.put(langCode, found.getAbsolutePath());
                    statusCallback.accept("Mod\u00e8le " + langCode.toUpperCase() + " extrait");
                    return true;
                }
            } catch (Exception e) {
                statusCallback.accept("Erreur extraction " + langCode.toUpperCase() + ": " + e.getMessage());
            }
        }

        // 3. Offer to download (fallback if JAR does not contain models)
        String modelUrl = MODEL_URLS.get(langCode);
        if (modelUrl != null) {
            int choice = JOptionPane.showConfirmDialog(parent,
                    "Le mod\u00e8le Vosk (" + langCode.toUpperCase() + ") n'a pas \u00e9t\u00e9 trouv\u00e9.\n"
                            + "Voulez-vous le t\u00e9l\u00e9charger maintenant ?\n\n"
                            + "Le mod\u00e8le sera mis en cache dans :\n"
                            + cacheDir.getAbsolutePath(),
                    "T\u00e9l\u00e9chargement du mod\u00e8le " + langCode.toUpperCase(),
                    JOptionPane.YES_NO_OPTION);

            if (choice == JOptionPane.YES_OPTION) {
                return downloadModel(langCode, modelUrl, modelDirName, statusCallback, progressCallback);
            }
        }

        statusCallback.accept("Mod\u00e8le " + langCode.toUpperCase() + " non disponible");
        return false;
    }

    private static boolean isValidModelDir(String path) {
        File dir = new File(path);
        return dir.isDirectory()
                && (new File(dir, "am").isDirectory()
                || new File(dir, "graph").isDirectory()
                || new File(dir, "conf").isDirectory());
    }

    private static File findValidModelIn(File parent) {
        File[] children = parent.listFiles(File::isDirectory);
        if (children != null) {
            for (File child : children) {
                if (isValidModelDir(child.getAbsolutePath())) {
                    return child;
                }
            }
        }
        return null;
    }

    private static void copyStream(InputStream is, File dest) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(dest)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) != -1) {
                fos.write(buf, 0, n);
            }
        }
    }

    private static boolean downloadModel(String langCode, String modelUrl, String modelDirName,
                                         Consumer<String> statusCallback,
                                         IntConsumer progressCallback) {
        try {
            File cacheDir = getCacheDir();
            if (!cacheDir.exists() && !cacheDir.mkdirs()) {
                statusCallback.accept("Impossible de cr\u00e9er le dossier cache");
                return false;
            }

            File zipFile = new File(cacheDir, "model.zip");
            statusCallback.accept("T\u00e9l\u00e9chargement mod\u00e8le " + langCode.toUpperCase() + "...");

            URL url = new URL(modelUrl);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(15_000);
            conn.setReadTimeout(30_000);
            long totalSize = conn.getContentLengthLong();

            try (InputStream is = conn.getInputStream();
                 FileOutputStream fos = new FileOutputStream(zipFile)) {
                byte[] buffer = new byte[8192];
                long downloaded = 0;
                int bytesRead;
                while ((bytesRead = is.read(buffer)) != -1) {
                    fos.write(buffer, 0, bytesRead);
                    downloaded += bytesRead;
                    int pct = totalSize > 0 ? (int) (downloaded * 100 / totalSize) : 0;
                    progressCallback.accept(pct);
                    statusCallback.accept("T\u00e9l\u00e9chargement : " + pct + " % ("
                            + (downloaded / 1024 / 1024) + " Mo)");
                }
            }

            statusCallback.accept("Extraction du mod\u00e8le...");
            progressCallback.accept(-1);
            unzip(zipFile, cacheDir);
            if (!zipFile.delete()) {
                zipFile.deleteOnExit();
            }

            String extractedPath = cacheDir.getAbsolutePath() + File.separator + modelDirName;
            if (isValidModelDir(extractedPath)) {
                modelPaths.put(langCode, extractedPath);
                statusCallback.accept("Mod\u00e8le " + langCode.toUpperCase() + " pr\u00eat");
                return true;
            }

            File found = findValidModelIn(cacheDir);
            if (found != null) {
                modelPaths.put(langCode, found.getAbsolutePath());
                statusCallback.accept("Mod\u00e8le " + langCode.toUpperCase() + " pr\u00eat");
                return true;
            }

            statusCallback.accept("Erreur : mod\u00e8le " + langCode.toUpperCase() + " extrait introuvable");
            return false;

        } catch (Exception e) {
            statusCallback.accept("Erreur de t\u00e9l\u00e9chargement : " + e.getMessage());
            progressCallback.accept(-1);
            return false;
        }
    }

    private static void unzip(File zipFile, File destDir) throws IOException {
        byte[] buffer = new byte[8192];
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFile))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                File newFile = new File(destDir, entry.getName());

                // Prevent Zip-Slip
                String destDirPath = destDir.getCanonicalPath();
                if (!newFile.getCanonicalPath().startsWith(destDirPath + File.separator)) {
                    throw new IOException("Zip entry outside target dir: " + entry.getName());
                }

                if (entry.isDirectory()) {
                    if (!newFile.isDirectory() && !newFile.mkdirs()) {
                        throw new IOException("Cannot create dir: " + newFile);
                    }
                } else {
                    File parent = newFile.getParentFile();
                    if (!parent.isDirectory() && !parent.mkdirs()) {
                        throw new IOException("Cannot create dir: " + parent);
                    }
                    try (FileOutputStream fos = new FileOutputStream(newFile)) {
                        int len;
                        while ((len = zis.read(buffer)) > 0) {
                            fos.write(buffer, 0, len);
                        }
                    }
                }
                zis.closeEntry();
            }
        }
    }
}
