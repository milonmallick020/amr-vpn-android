package com.amr.vpn;

import com.wireguard.config.BadConfigException;
import com.wireguard.config.Config;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Fixed, non-secret connection details for the user's Mumbai WireGuard server.
 * If the VM's external IP or server key changes, update this file and rebuild.
 */
public final class ServerConfig {
    public static final String SERVER_NAME = "Mumbai, India";
    public static final String SERVER_ENDPOINT = "34.14.198.118:51820";
    public static final String SERVER_PUBLIC_KEY = "CdJbQE1C/XHbkiY4y1PfiPdBKiwJZqLeLGCa6Y/NQTo=";

    public static final String CLIENT_ADDRESS = "10.66.66.2/32";
    public static final String DNS_SERVERS = "1.1.1.1, 1.0.0.1";
    public static final int MTU = 1280;
    public static final int KEEPALIVE_SECONDS = 25;

    private ServerConfig() { }

    public static Config build(String clientPrivateKey) throws IOException, BadConfigException {
        String text = "[Interface]\n"
                + "PrivateKey = " + clientPrivateKey + "\n"
                + "Address = " + CLIENT_ADDRESS + "\n"
                + "DNS = " + DNS_SERVERS + "\n"
                + "MTU = " + MTU + "\n\n"
                + "[Peer]\n"
                + "PublicKey = " + SERVER_PUBLIC_KEY + "\n"
                + "Endpoint = " + SERVER_ENDPOINT + "\n"
                + "AllowedIPs = 0.0.0.0/0, ::/0\n"
                + "PersistentKeepalive = " + KEEPALIVE_SECONDS + "\n";
        return Config.parse(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }
}
