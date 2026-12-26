package com.betermux.features;

import android.util.Log;
import com.termux.shared.termux.TermuxConstants;
import org.json.JSONArray;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class SshProfileStore {

    private static final String TAG = "SshProfileStore";
    private static final String FILE_NAME = ".termux/ssh-profiles.json";
    private static boolean sLastLoadFailed = false;

    public static boolean isLastLoadFailed() {
        return sLastLoadFailed;
    }

    private static void setOwnerOnlyPermissions(File f) {
        f.setReadable(false, false);
        f.setReadable(true, true);
        f.setWritable(false, false);
        f.setWritable(true, true);
        f.setExecutable(false, false);
    }

    private static File profilesFile() {
        return new File(TermuxConstants.TERMUX_HOME_DIR_PATH, FILE_NAME);
    }

    public static List<SshProfile> load() {
        return load(profilesFile());
    }

    static List<SshProfile> load(File f) {
        List<SshProfile> list = new ArrayList<>();
        sLastLoadFailed = false;
        if (!f.exists()) return list;
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            JSONArray arr = new JSONArray(sb.toString());
            for (int i = 0; i < arr.length(); i++) {
                list.add(SshProfile.fromJson(arr.getJSONObject(i)));
            }
        } catch (Exception e) {
            sLastLoadFailed = true;
            Log.e(TAG, "Failed to load SSH profiles from " + f.getAbsolutePath(), e);
        }
        return list;
    }

    public static boolean save(List<SshProfile> profiles) {
        return save(profiles, profilesFile());
    }

    static boolean save(List<SshProfile> profiles, File f) {
        if (sLastLoadFailed) {
            Log.e(TAG, "Refusing to overwrite SSH profiles at " + f.getAbsolutePath()
                    + " because the previous load failed");
            return false;
        }
        try {
            File parent = f.getParentFile();
            if (parent != null) parent.mkdirs();
            JSONArray arr = new JSONArray();
            for (SshProfile p : profiles) arr.put(p.toJson());
            String content = arr.toString(2);
            File tmp = new File(parent, f.getName() + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                setOwnerOnlyPermissions(tmp);
                try (OutputStreamWriter writer = new OutputStreamWriter(fos, StandardCharsets.UTF_8)) {
                    writer.write(content);
                }
            }
            setOwnerOnlyPermissions(tmp);
            if (!tmp.renameTo(f)) {
                try (FileOutputStream fos = new FileOutputStream(f)) {
                    setOwnerOnlyPermissions(f);
                    try (OutputStreamWriter writer = new OutputStreamWriter(fos, StandardCharsets.UTF_8)) {
                        writer.write(content);
                    }
                }
                tmp.delete();
            }
            setOwnerOnlyPermissions(f);
            sLastLoadFailed = false;
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Failed to save SSH profiles to " + f.getAbsolutePath(), e);
            return false;
        }
    }
}
