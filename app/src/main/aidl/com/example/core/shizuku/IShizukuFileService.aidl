package com.example.core.shizuku;

import android.os.ParcelFileDescriptor;

interface IShizukuFileService {
    void destroy() = 16777114;
    int getUid() = 1;
    List<String> listEntries(String path, boolean showHidden) = 2;
    boolean exists(String path) = 3;
    boolean isDirectory(String path) = 4;
    long length(String path) = 5;
    long lastModified(String path) = 6;
    boolean mkdirs(String path) = 7;
    boolean createNewFile(String path) = 8;
    boolean renameTo(String fromPath, String toPath) = 9;
    boolean deleteRecursively(String path) = 10;
    ParcelFileDescriptor openFileRead(String path) = 11;
    ParcelFileDescriptor openFileWrite(String path, boolean append) = 12;
}
