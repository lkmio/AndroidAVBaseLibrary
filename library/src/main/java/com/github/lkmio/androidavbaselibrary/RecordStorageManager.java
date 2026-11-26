package com.github.lkmio.androidavbaselibrary;

import android.os.StatFs;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class RecordStorageManager {
    private static final String TAG = "RecordStorageManager";

    public RecordStorageManager() {
    }

    /**
     * Backward-compatible overload: cleans oldest .mp4 files in recordDir.
     */
    public boolean ensureFreeSpace(String recordDir, long minFreeSpaceBytes) {
        return ensureFreeSpace(recordDir, minFreeSpaceBytes, null, null);
    }

    /**
     * Ensure there is at least minFreeSpaceBytes free space in the dedicated record directory.
     * Only deletes completed .mp4 files matching optional prefixFilter (e.g., "GB_") and never
     * deletes activeFilePath (the segment currently being recorded).
     *
     * @return true if there is enough space (or space was freed successfully), false otherwise.
     */
    public boolean ensureFreeSpace(String recordDir, long minFreeSpaceBytes,
                                   String prefixFilter, String activeFilePath) {
        if (recordDir == null || recordDir.isEmpty()) {
            Log.e(TAG, "Invalid record directory");
            return false;
        }
        File dir = new File(recordDir);
        if (!dir.exists() && !dir.mkdirs()) {
            Log.e(TAG, "Failed to create record directory: " + recordDir);
            return false;
        }

        long freeSpace = getFreeSpaceBytes(recordDir);
        if (freeSpace >= minFreeSpaceBytes) {
            return true;
        }

        Log.i(TAG, "Insufficient space (" + freeSpace + " < " + minFreeSpaceBytes + "). Trying to delete old records.");

        long targetFreeSpaceBytes = (long) (minFreeSpaceBytes * 1.5);
        String canonicalActive = canonicalPathOrNull(activeFilePath);

        List<File> mp4Files = new ArrayList<>();
        collectManagedMp4Files(dir, mp4Files, prefixFilter, canonicalActive);

        // Sort by last modified time ascending (oldest first)
        Collections.sort(mp4Files, (f1, f2) -> Long.compare(f1.lastModified(), f2.lastModified()));

        for (File file : mp4Files) {
            if (file.delete()) {
                Log.i(TAG, "Deleted old record file: " + file.getAbsolutePath());
                freeSpace = getFreeSpaceBytes(recordDir);
                if (freeSpace >= targetFreeSpaceBytes) {
                    cleanEmptyDirectories(dir);
                    return true;
                }
            } else {
                Log.w(TAG, "Failed to delete record file: " + file.getAbsolutePath());
            }
        }

        cleanEmptyDirectories(dir);

        freeSpace = getFreeSpaceBytes(recordDir);
        if (freeSpace < minFreeSpaceBytes) {
            Log.e(TAG, "Still insufficient space after deleting managed record files. Free: " + freeSpace);
            return false;
        }
        return true;
    }

    private long getFreeSpaceBytes(String recordDir) {
        try {
            StatFs statFs = new StatFs(recordDir);
            return statFs.getAvailableBytes();
        } catch (Exception e) {
            Log.e(TAG, "Failed to get free space for: " + recordDir, e);
            return 0;
        }
    }

    private String canonicalPathOrNull(String path) {
        if (path == null || path.isEmpty()) return null;
        try {
            return new File(path).getCanonicalPath();
        } catch (IOException e) {
            return new File(path).getAbsolutePath();
        }
    }

    private void collectManagedMp4Files(File dir, List<File> files,
                                        String prefixFilter, String canonicalActive) {
        File[] list = dir.listFiles();
        if (list == null) {
            return;
        }
        for (File f : list) {
            if (f.isDirectory()) {
                collectManagedMp4Files(f, files, prefixFilter, canonicalActive);
            } else if (f.isFile()) {
                String name = f.getName();
                if (!name.toLowerCase().endsWith(".mp4")) {
                    continue;
                }
                if (prefixFilter != null && !prefixFilter.isEmpty() && !name.startsWith(prefixFilter)) {
                    continue;
                }
                // Skip currently recording file
                if (canonicalActive != null) {
                    String canon = canonicalPathOrNull(f.getAbsolutePath());
                    if (canonicalActive.equals(canon)) {
                        continue;
                    }
                }
                files.add(f);
            }
        }
    }

    private void cleanEmptyDirectories(File dir) {
        File[] list = dir.listFiles();
        if (list == null) {
            return;
        }
        for (File f : list) {
            if (f.isDirectory()) {
                cleanEmptyDirectories(f);
                File[] subList = f.listFiles();
                if (subList != null && subList.length == 0) {
                    if (f.delete()) {
                        Log.i(TAG, "Deleted empty directory: " + f.getAbsolutePath());
                    }
                }
            }
        }
    }
}
