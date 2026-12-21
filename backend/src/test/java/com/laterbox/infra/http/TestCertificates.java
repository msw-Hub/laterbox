package com.laterbox.infra.http;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * HTTPS 테스트용 자체 서명 인증서. 실행할 때마다 JDK keytool로 임시 폴더에 새로 만들고, 저장소에는 키 파일을 두지 않는다.
 * 새 라이브러리(okhttp-tls)를 더하지 않으려고 JDK 도구를 쓴다.
 */
final class TestCertificates {

    final SSLContext serverContext;          // 테스트 서버가 쓸 인증서
    final SSLContext clientContext;          // 이 인증서만 믿는 클라이언트
    final X509TrustManager clientTrustManager;

    private TestCertificates(SSLContext serverContext, SSLContext clientContext, X509TrustManager clientTrustManager) {
        this.serverContext = serverContext;
        this.clientContext = clientContext;
        this.clientTrustManager = clientTrustManager;
    }

    /** 이 호스트 이름(SAN)으로 인증서를 만든다. */
    static TestCertificates forHost(String hostname) throws Exception {
        // 1. 임시 폴더에 키 저장소를 만든다. 비밀번호는 실행할 때마다 새로 만든 값이다
        File dir = Files.createTempDirectory("laterbox-tls").toFile();
        File store = new File(dir, "server.p12");
        char[] password = UUID.randomUUID().toString().toCharArray();
        // 성공하든 실패하든 끝에서 임시 파일을 지운다(finally)
        SSLContext server;
        SSLContext client;
        X509TrustManager trustManager;
        try {
            String keytool = System.getProperty("java.home") + File.separator + "bin" + File.separator + "keytool";
            Process process = new ProcessBuilder(keytool, "-genkeypair", "-alias", "server", "-keyalg", "EC",
                    "-groupname", "secp256r1", "-dname", "CN=" + hostname, "-ext", "SAN=dns:" + hostname,
                    "-validity", "2", "-storetype", "PKCS12", "-keystore", store.getAbsolutePath(),
                    "-storepass", new String(password), "-keypass", new String(password))
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!process.waitFor(60, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IllegalStateException("테스트 인증서 만들기가 60초 안에 끝나지 않음");
            }
            if (process.exitValue() != 0) {
                throw new IllegalStateException("테스트 인증서를 만들지 못함");
            }

            // 2. 서버 쪽: 개인키와 인증서
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            try (InputStream in = new FileInputStream(store)) {
                keyStore.load(in, password);
            }
            KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            kmf.init(keyStore, password);
            server = SSLContext.getInstance("TLS");
            server.init(kmf.getKeyManagers(), null, null);

            // 3. 클라이언트 쪽: 이 인증서 하나만 믿는다
            Certificate certificate = keyStore.getCertificate("server");
            KeyStore trustStore = KeyStore.getInstance(KeyStore.getDefaultType());
            trustStore.load(null, null);
            trustStore.setCertificateEntry("server", certificate);
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(trustStore);
            trustManager = (X509TrustManager) tmf.getTrustManagers()[0];
            client = SSLContext.getInstance("TLS");
            client.init(null, new TrustManager[]{trustManager}, null);
        } finally {
            store.delete();
            dir.delete();
        }
        return new TestCertificates(server, client, trustManager);
    }
}
