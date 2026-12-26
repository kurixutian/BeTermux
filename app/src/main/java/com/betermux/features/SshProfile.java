package com.betermux.features;

import org.json.JSONException;
import org.json.JSONObject;
import java.util.UUID;

public class SshProfile {
    public String id;
    public String nickname;
    public String host;
    public int port;
    public String username;
    public String keyPath; // empty = password auth (user types it)

    // Port forwarding / tunnel
    public boolean tunnelEnabled;
    public String tunnelType;       // "local" (-L) or "remote" (-R)
    public int tunnelLocalPort;
    public String tunnelRemoteHost;
    public int tunnelRemotePort;

    public SshProfile() {
        id = UUID.randomUUID().toString();
        port = 22;
        keyPath = "";
        tunnelType = "local";
        tunnelLocalPort = 8080;
        tunnelRemoteHost = "localhost";
        tunnelRemotePort = 8080;
    }

    public static String shellQuote(String value) {
        String safe = value != null ? value : "";
        return "'" + safe.replace("'", "'\\''") + "'";
    }

    public static void validateToken(String value, String fieldName, boolean allowEmpty) {
        if (value == null || value.isEmpty()) {
            if (!allowEmpty) {
                throw new IllegalArgumentException(fieldName + " is required");
            }
            return;
        }
        if (value.startsWith("-")) {
            throw new IllegalArgumentException(fieldName + " must not start with '-'");
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\r' || c == '\n' || c == '\0' || Character.isWhitespace(c)) {
                throw new IllegalArgumentException(fieldName + " contains invalid characters");
            }
        }
    }

    private static void validatePort(int portValue, String fieldName, boolean allowZero) {
        if (allowZero && portValue == 0) {
            return;
        }
        if (portValue < 1 || portValue > 65535) {
            throw new IllegalArgumentException(fieldName + " must be between 1 and 65535");
        }
    }

    private static void validateKeyPath(String path) {
        if (path == null || path.isEmpty()) {
            return;
        }
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c == '\r' || c == '\n' || c == '\0') {
                throw new IllegalArgumentException("Key path contains invalid characters");
            }
        }
    }

    public void validate() {
        validateToken(host, "Host", false);
        validatePort(port, "Port", true);
        validateToken(username, "Username", true);
        validateKeyPath(keyPath);
        if (tunnelEnabled) {
            validatePort(tunnelLocalPort, "Tunnel local port", false);
            validatePort(tunnelRemotePort, "Tunnel remote port", false);
            validateToken(tunnelRemoteHost, "Tunnel remote host", false);
        }
    }

    public String buildCommand() {
        validate();
        StringBuilder cmd = new StringBuilder("ssh");
        cmd.append(" -o StrictHostKeyChecking=accept-new");
        if (tunnelEnabled) {
            String flag = "remote".equals(tunnelType) ? "-R" : "-L";
            String spec = tunnelLocalPort + ":" + tunnelRemoteHost + ":" + tunnelRemotePort;
            cmd.append(" ").append(flag).append(" ").append(shellQuote(spec));
        }
        if (port != 0 && port != 22) {
            cmd.append(" -p ").append(port);
        }
        if (keyPath != null && !keyPath.isEmpty()) {
            cmd.append(" -i ").append(shellQuote(keyPath));
        }
        String target = (username != null && !username.isEmpty())
            ? (username + "@" + host)
            : host;
        cmd.append(" -- ").append(shellQuote(target));
        return cmd.toString();
    }

    public String displayLabel() {
        String base = username + "@" + host;
        return port != 22 ? base + ":" + port : base;
    }

    public String tunnelLabel() {
        if (!tunnelEnabled) return null;
        String arrow = "remote".equals(tunnelType) ? "R" : "L";
        return "-" + arrow + " " + tunnelLocalPort + ":" + tunnelRemoteHost + ":" + tunnelRemotePort;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("nickname", nickname != null ? nickname : "");
        o.put("host", host != null ? host : "");
        o.put("port", port);
        o.put("username", username != null ? username : "");
        o.put("keyPath", keyPath != null ? keyPath : "");
        o.put("tunnelEnabled", tunnelEnabled);
        o.put("tunnelType", tunnelType != null ? tunnelType : "local");
        o.put("tunnelLocalPort", tunnelLocalPort);
        o.put("tunnelRemoteHost", tunnelRemoteHost != null ? tunnelRemoteHost : "localhost");
        o.put("tunnelRemotePort", tunnelRemotePort);
        return o;
    }

    public static SshProfile fromJson(JSONObject o) throws JSONException {
        SshProfile p = new SshProfile();
        p.id = o.optString("id", UUID.randomUUID().toString());
        p.nickname = o.optString("nickname", "");
        p.host = o.optString("host", "");
        p.port = o.optInt("port", 22);
        p.username = o.optString("username", "");
        p.keyPath = o.optString("keyPath", "");
        p.tunnelEnabled = o.optBoolean("tunnelEnabled", false);
        p.tunnelType = o.optString("tunnelType", "local");
        p.tunnelLocalPort = o.optInt("tunnelLocalPort", 8080);
        p.tunnelRemoteHost = o.optString("tunnelRemoteHost", "localhost");
        p.tunnelRemotePort = o.optInt("tunnelRemotePort", 8080);
        return p;
    }
}
