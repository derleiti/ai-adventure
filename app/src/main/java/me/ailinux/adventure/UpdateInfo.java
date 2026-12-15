package me.ailinux.adventure;

import org.json.JSONObject;
import java.io.IOException;

/** Release metadata is data, never an arbitrary download destination. */
final class UpdateInfo {
    static final String APK = "ai-adventure.apk", METADATA = "update.json";
    static final String REPO = "derleiti/ai-adventure";
    static final long MAX_APK = 128L * 1024 * 1024;
    final String version, tag, sha256;
    final long code, size;
    private UpdateInfo(String version,String tag,long code,long size,String sha256) {
        this.version=version; this.tag=tag; this.code=code; this.size=size; this.sha256=sha256;
    }
    static boolean validTag(String tag) { return tag.matches("v[0-9]+\\.[0-9]+\\.[0-9]+"); }
    static UpdateInfo parse(String tag,JSONObject data) throws Exception {
        String version = data.getString("versionName");
        long code = data.getLong("versionCode"), size = data.getLong("size");
        String hash = data.getString("sha256");
        if (!validTag(tag) || !tag.equals("v"+version) || code <= 0 || code > Integer.MAX_VALUE
                || size <= 0 || size > MAX_APK || !hash.matches("[a-f0-9]{64}")
                || !"me.ailinux.adventure".equals(data.getString("packageName"))
                || !APK.equals(data.getString("asset")))
            throw new IOException("Invalid release metadata");
        return new UpdateInfo(version,tag,code,size,hash);
    }
    boolean newer(long installed) { return code > installed; }
    static String assetUrl(String tag,String name) throws IOException {
        if (!validTag(tag) || !(APK.equals(name) || METADATA.equals(name))) throw new IOException("Invalid release asset");
        return "https://github.com/"+REPO+"/releases/download/"+tag+"/"+name;
    }
    static boolean allowedHost(String host) {
        return "github.com".equals(host) || "api.github.com".equals(host)
            || "release-assets.githubusercontent.com".equals(host)
            || "objects.githubusercontent.com".equals(host)
            || "github-releases.githubusercontent.com".equals(host);
    }
}
