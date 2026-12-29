package com.mrtgames.core.network;

import javax.net.ssl.*;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.util.Objects;

/** Общая настройка TLS для матча, каталога, рейтинга и диагностики. */
public final class RelayConnection {
    private static final String HOST = "217.196.103.47";
    private RelayConnection() {}

    public static SSLSocket open() throws IOException, GeneralSecurityException {
        var trust = KeyStore.getInstance("PKCS12");
        trust.load(null, null);
        try (var pem = Objects.requireNonNull(RelayConnection.class.getResourceAsStream("/galaxy-relay.pem"))) {
            trust.setCertificateEntry("relay", CertificateFactory.getInstance("X.509").generateCertificate(pem));
        }
        var manager = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        manager.init(trust);
        var context = SSLContext.getInstance("TLS");
        context.init(null, manager.getTrustManagers(), null);
        var socket = (SSLSocket) context.getSocketFactory().createSocket();
        try {
            var params = socket.getSSLParameters();
            params.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(params);
            socket.connect(new InetSocketAddress(HOST, 443), 6000);
            socket.setSoTimeout(6000);
            socket.setTcpNoDelay(true);
            socket.startHandshake();
            return socket;
        } catch (IOException e) {
            socket.close();
            throw e;
        }
    }
}
