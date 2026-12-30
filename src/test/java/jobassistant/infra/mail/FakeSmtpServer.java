package jobassistant.infra.mail;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;

/** A mail server on a loopback port that takes one password, and records every line it is sent. */
final class FakeSmtpServer implements AutoCloseable {

    static final String PASSWORD = "app password";

    private static final char[] STORE_PASSWORD = "changeit".toCharArray();

    private final ServerSocket server;
    private final SSLContext tls;
    private final boolean offersStartTls;
    private final List<String> lines = new ArrayList<>();

    /** @param implicitTls encrypted from the first byte; otherwise it may offer STARTTLS */
    FakeSmtpServer(SSLContext tls, boolean implicitTls, boolean offersStartTls) throws IOException {
        this.tls = tls;
        this.offersStartTls = offersStartTls;
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        this.server = implicitTls ? tls.getServerSocketFactory().createServerSocket(0, 5, loopback)
                : new ServerSocket(0, 5, loopback);
        Thread thread = new Thread(this::serve, "fake-smtp");
        thread.setDaemon(true);
        thread.start();
    }

    /** A new key for a server with this name, and a context that uses it and trusts it. */
    static SSLContext tlsFor(Path folder, String name) throws Exception {
        Path store = folder.resolve(name + ".p12");
        Process keytool = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                "-genkeypair", "-alias", "mail", "-keyalg", "EC", "-dname", "CN=" + name, "-ext", "san=dns:" + name,
                "-storetype", "PKCS12", "-keystore", store.toString(), "-storepass", new String(STORE_PASSWORD))
                .redirectErrorStream(true).redirectOutput(folder.resolve("keytool.txt").toFile()).start();
        if (keytool.waitFor() != 0) {
            throw new IllegalStateException(Files.readString(folder.resolve("keytool.txt")));
        }
        KeyStore keys = KeyStore.getInstance(store.toFile(), STORE_PASSWORD);
        KeyManagerFactory own = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        own.init(keys, STORE_PASSWORD);
        KeyStore trusted = KeyStore.getInstance("PKCS12");
        trusted.load(null, null);
        trusted.setCertificateEntry("mail", keys.getCertificate("mail"));
        TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(trusted);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(own.getKeyManagers(), trust.getTrustManagers(), null);
        return context;
    }

    int port() {
        return server.getLocalPort();
    }

    synchronized List<String> lines() {
        return List.copyOf(lines);
    }

    private void serve() {
        while (!server.isClosed()) {
            try (Socket socket = server.accept()) {
                talk(socket);
            } catch (IOException e) {
                // The client went away, or the test is over.
            }
        }
    }

    private void talk(Socket plain) throws IOException {
        Socket socket = plain;
        OutputStream out = socket.getOutputStream();
        BufferedReader in = reader(socket.getInputStream());
        boolean data = false;
        say(out, "220 mail");
        for (String line = in.readLine(); line != null; line = in.readLine()) {
            synchronized (this) {
                lines.add(line);
            }
            if (data) {
                if (line.equals(".")) {
                    data = false;
                    say(out, "250 taken");
                }
            } else if (line.startsWith("EHLO")) {
                say(out, offersStartTls && socket == plain ? "250-mail\r\n250-STARTTLS\r\n250 AUTH PLAIN"
                        : "250-mail\r\n250 AUTH PLAIN");
            } else if (line.equals("STARTTLS")) {
                say(out, "220 go");
                SSLSocket secure = (SSLSocket) tls.getSocketFactory().createSocket(plain, null, false);
                secure.setUseClientMode(false);
                socket = secure;
                out = socket.getOutputStream();
                in = reader(socket.getInputStream());
            } else if (line.startsWith("AUTH PLAIN")) {
                String[] parts = line.split(" ");
                String login = new String(java.util.Base64.getDecoder().decode(parts[parts.length - 1]),
                        StandardCharsets.UTF_8);
                say(out, login.endsWith("\0alex\0" + PASSWORD) ? "235 welcome" : "535 no");
            } else if (line.equals("DATA")) {
                data = true;
                say(out, "354 go");
            } else {
                say(out, line.equals("QUIT") ? "221 bye" : "250 ok");
            }
        }
    }

    private static BufferedReader reader(InputStream in) {
        return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 1);
    }

    private static void say(OutputStream out, String reply) throws IOException {
        out.write((reply + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    @Override
    public void close() throws IOException {
        server.close();
    }
}
