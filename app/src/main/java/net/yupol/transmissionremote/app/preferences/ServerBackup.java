package net.yupol.transmissionremote.app.preferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.yupol.transmissionremote.app.TransmissionRemote;
import net.yupol.transmissionremote.app.server.Server;

import java.util.ArrayList;
import java.util.List;

/**
 * Serializes the list of configured servers to a JSON backup file and restores it.
 */
public final class ServerBackup {

    private static final String KEY_FORMAT = "format";
    private static final String FORMAT_NAME = "transmission-remote-servers";
    private static final String KEY_VERSION = "version";
    private static final int VERSION = 1;
    private static final String KEY_SERVERS = "servers";
    private static final String KEY_ACTIVE_SERVER_ID = "activeServerId";

    private ServerBackup() {}

    @NonNull
    public static String export(@NonNull List<Server> servers, @Nullable Server activeServer) {
        JsonObject root = new JsonObject();
        root.addProperty(KEY_FORMAT, FORMAT_NAME);
        root.addProperty(KEY_VERSION, VERSION);
        JsonArray array = new JsonArray();
        for (Server server : servers) {
            if (server == null) continue;
            array.add(JsonParser.parseString(server.toJson()));
        }
        root.add(KEY_SERVERS, array);
        if (activeServer != null) {
            root.addProperty(KEY_ACTIVE_SERVER_ID, activeServer.getId());
        }
        return root.toString();
    }

    /**
     * Adds servers from the backup. A server that already exists (same id) is replaced
     * with the version from the backup.
     *
     * @return number of restored servers
     * @throws IllegalArgumentException if the content is not a valid backup
     */
    public static int restore(@NonNull TransmissionRemote app, @NonNull String content) {
        List<Server> servers = new ArrayList<>();
        String activeServerId = null;
        try {
            JsonObject root = JsonParser.parseString(content).getAsJsonObject();
            if (!root.has(KEY_SERVERS) || !root.get(KEY_SERVERS).isJsonArray()) {
                throw new IllegalArgumentException("No servers in backup");
            }
            for (JsonElement element : root.getAsJsonArray(KEY_SERVERS)) {
                Server server = Server.fromJson(element.toString());
                if (server != null && server.getId() != null) servers.add(server);
            }
            if (root.has(KEY_ACTIVE_SERVER_ID) && !root.get(KEY_ACTIVE_SERVER_ID).isJsonNull()) {
                activeServerId = root.get(KEY_ACTIVE_SERVER_ID).getAsString();
            }
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid backup file", e);
        }
        if (servers.isEmpty()) {
            throw new IllegalArgumentException("No servers in backup");
        }

        for (Server server : servers) {
            Server existing = app.getServerById(server.getId());
            if (existing != null) app.removeServer(existing);
            app.addServer(server);
        }

        Server active = activeServerId != null ? app.getServerById(activeServerId) : null;
        if (active == null && app.getActiveServer() == null) active = servers.get(0);
        if (active != null) app.setActiveServer(active);

        return servers.size();
    }
}
