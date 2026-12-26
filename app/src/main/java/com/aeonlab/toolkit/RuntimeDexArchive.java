package com.aeonlab.toolkit;

import java.io.File;

/** Adapted from lucky-cry 4fe09f59: patch classes precede the base APK. */
final class RuntimeDexArchive {
    String resolve(File cache, File root, ClassLoader loader, String apkPath) throws java.io.IOException {
        java.util.List<File> files = collectRuntimeDexFiles(loader, root);
        if (files.isEmpty()) return apkPath;
        File base = new File(apkPath);
        files.add(base);
        File dir = new File(cache, "runtime_dex_index");
        if (!dir.isDirectory() && !dir.mkdirs()) return apkPath;
        File archive = new File(dir, runtimeContentStamp(files) + ".zip");
        if (archive.isFile() && archive.length() > 0) return archive.getPath();
        File tmp = File.createTempFile("index", ".tmp", dir);
        try {
            try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(
                    new java.io.BufferedOutputStream(new java.io.FileOutputStream(tmp)))) {
                out.setLevel(1);
                int count = 0;
                for (File file : files) {
                    int added = file.getName().endsWith(".dex") ? appendRawDex(file, out, count) : appendDexFromZip(file, out, count);
                    if (added == 0) return apkPath;
                    count += added;
                }
            }
            if (!tmp.renameTo(archive)) return apkPath;
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) {
                if (!archive.equals(f) && f.getName().endsWith(".zip") && System.currentTimeMillis() - f.lastModified() > 604800000L) f.delete();
            }
            return archive.getPath();
        } finally {
            tmp.delete();
        }
    }
    private java.util.List<File> collectRuntimeDexFiles(ClassLoader classLoader, File root) throws java.io.IOException {
        java.util.List<File> result = new java.util.ArrayList<>();
        if (classLoader == null) return result;
        java.util.Set<String> seen = new java.util.HashSet<>();
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\"([^\"]+\\.(?:apk|dex))\"")
                .matcher(String.valueOf(classLoader));
        while (matcher.find()) {
            File file = new File(matcher.group(1));
            String dirPath = file.getParent();
            if (dirPath == null) continue;
            File dir = new File(dirPath).getCanonicalFile();
            if (!dir.getPath().startsWith(root.getCanonicalPath() + "/tinker/")) continue;
            if (!dir.isDirectory()) continue;
            File[] children = dir.listFiles();
            if (children == null) continue;
            java.util.Arrays.sort(children, java.util.Comparator.comparingInt((File f) -> f.getName().length()).thenComparing(File::getName));
            for (File child : children) {
                if (!dir.equals(child.getCanonicalFile().getParentFile())) continue;
                String name = child.getName();
                if (!child.isFile()) continue;
                if (!(name.endsWith(".apk") || name.endsWith(".dex"))) continue;
                if (!name.startsWith("tinker_class") && !name.startsWith("classes")) continue;
                if (seen.add(child.getAbsolutePath())) result.add(child);
            }
        }
        return result;
    }

    private String runtimeContentStamp(java.util.List<File> dexFiles) {
        try {
            long h = 17L;
            for (File f : dexFiles) {
                h = h * 31L + f.getAbsolutePath().hashCode();
                h = h * 31L + f.length();
                h = h * 31L + f.lastModified();
            }
            return Long.toHexString(h);
        } catch (Throwable t) {
            return "0";
        }
    }

    private int appendDexFromZip(File zipFile, java.util.zip.ZipOutputStream out, int startIndex)
            throws java.io.IOException {
        if (!zipFile.isFile()) return 0;
        int added = 0;
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(zipFile)) {
            java.util.Enumeration<? extends java.util.zip.ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                java.util.zip.ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!name.endsWith(".dex") || entry.isDirectory()) continue;
                if (!name.startsWith("classes") && !name.matches(".*/classes[0-9]*\\.dex")) continue;
                try (java.io.InputStream input = zip.getInputStream(entry)) {
                    writeDexEntry(out, startIndex + added, input);
                    added++;
                }
            }
        }
        return added;
    }

    private int appendRawDex(File dexFile, java.util.zip.ZipOutputStream out, int startIndex)
            throws java.io.IOException {
        try (java.io.InputStream input = new java.io.FileInputStream(dexFile)) {
            writeDexEntry(out, startIndex, input);
            return 1;
        }
    }

    private void writeDexEntry(java.util.zip.ZipOutputStream out, int index, java.io.InputStream input)
            throws java.io.IOException {
        String name = index == 0 ? "classes.dex" : "classes" + (index + 1) + ".dex";
        out.putNextEntry(new java.util.zip.ZipEntry(name));
        byte[] buffer = new byte[64 * 1024];
        int read;
        while ((read = input.read(buffer)) > 0) {
            out.write(buffer, 0, read);
        }
        out.closeEntry();
    }

}
