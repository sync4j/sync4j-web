package com.fathzer.sync4j.web;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fathzer.sync4j.web.plugin.SyncPluginFactory;
import com.fathzer.sync4j.web.security.JwtLoginManager;

class MainTest {
    /** A plugin that is not in the classpath of the application: it provides the authenticator and the icons (the application has nothing else to write). */
    private static final String PLUGIN_FACTORY = "package jarplugin;\n"
            + "public class AuthenticatingPluginFactory implements com.fathzer.sync4j.web.plugin.SyncPluginFactory {\n"
            + "  public String id() { return \"authenticating\"; }\n"
            + "  public com.fathzer.sync4j.web.plugin.SyncPlugin create(com.fasterxml.jackson.databind.JsonNode config) {\n"
            + "    return new com.fathzer.sync4j.web.plugin.SyncPlugin() {\n"
            + "      public String id() { return \"authenticating\"; }\n"
            + "      public com.fathzer.sync4j.web.security.Authenticator authenticator() {\n"
            + "        return (user, password) -> {\n"
            + "          if (\"alice\".equals(user) && \"secret\".equals(password)) { return user; }\n"
            + "          throw new com.fathzer.sync4j.web.security.AuthenticationFailedException(401, \"Bad credentials\", null);\n"
            + "        };\n"
            + "      }\n"
            + "      public String staticResources() { return \"/jar-www\"; }\n"
            + "    };\n"
            + "  }\n"
            + "}\n";

    @TempDir
    Path tmp;
    private HttpClient client;
    private SyncServer server;

    @BeforeEach
    void setUp() {
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        client.close();
        if (server != null) {
            server.stop();
        }
    }

    private Path pluginsDirectory() throws IOException {
        final Path directory = Files.createDirectories(tmp.resolve("plugins"));
        TestJars.build(directory.resolve("authenticating.jar"), Map.of("jarplugin.AuthenticatingPluginFactory", PLUGIN_FACTORY),
                Map.of(SyncPluginFactory.class.getName(), List.of("jarplugin.AuthenticatingPluginFactory")),
                // These files are only in the jar of the plugin
                Map.of("jar-www/icons/icon-192.png", "icon of the jar", "jar-www/plugin.js", "script of the jar"));
        return directory;
    }

    private Path configFile(String secret) throws IOException {
        final Path source = Files.createDirectory(tmp.resolve("source"));
        final Path destination = Files.createDirectory(tmp.resolve("destination"));
        Files.writeString(source.resolve("a.txt"), "a");
        final String json = "{\"secret\":\"" + secret + "\",\"plugins\":{\"authenticating\":{}},"
                + "\"synchronization\":{\"libraries\":[{\"id\":\"photos\",\"source\":{\"provider\":\"local\",\"path\":\"" + source + "\"},"
                + "\"destination\":{\"provider\":\"local\",\"path\":\"" + destination + "\"}}]}}";
        return Files.writeString(tmp.resolve("config.json"), json);
    }

    private HttpResponse<String> send(String method, String path, String body) throws IOException, InterruptedException {
        final HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + server.port() + path)).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json").method(method, body == null ? BodyPublishers.noBody() : BodyPublishers.ofString(body));
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void testTheApplicationIsMadeOfTheServerAndItsPlugins() throws Exception {
        // The application has no code: the plugin that the directory contains provides the users and the icons
        server = Main.create(configFile(JwtLoginManager.buildSecret()), tmp.resolve("statuses.json"), null, pluginsDirectory());
        server.start(0);

        assertEquals(200, send("POST", "/api/login", "{\"user\":\"alice\",\"password\":\"secret\"}").statusCode());
        assertEquals(401, send("POST", "/api/login", "{\"user\":\"alice\",\"password\":\"wrong\"}").statusCode());
        assertEquals("icon of the jar", send("GET", "/icons/icon-192.png", null).body());
        assertEquals("script of the jar", send("GET", "/plugin.js", null).body());
        assertSame(Thread.currentThread().getContextClassLoader(), MainTest.class.getClassLoader(), "The class loader of the thread is restored");
        assertEquals(200, send("GET", "/icons/icon-512.png", null).statusCode(), "The other files are the default ones");
    }

    @Test
    void testTheStaticFilesOfTheAdministratorReplaceTheOnesOfThePlugins() throws Exception {
        final Path custom = Files.createDirectory(tmp.resolve("custom"));
        Files.createDirectory(custom.resolve("icons"));
        Files.writeString(custom.resolve("icons/icon-192.png"), "administrator icon");
        server = Main.create(configFile(JwtLoginManager.buildSecret()), tmp.resolve("statuses.json"), custom, pluginsDirectory());
        server.start(0);

        assertEquals("administrator icon", send("GET", "/icons/icon-192.png", null).body());
    }

    @Test
    void testAnInvalidSecretTellsHowToGenerateOne() throws Exception {
        final Path config = configFile("password");
        final Path plugins = pluginsDirectory();
        final Path statuses = tmp.resolve("statuses.json");

        final IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Main.create(config, statuses, null, plugins));

        assertTrue(e.getMessage().contains("The secret is not valid"), e.getMessage());
        assertTrue(e.getMessage().contains(Main.GENERATE_SECRET_OPTION), e.getMessage());
    }

    @Test
    void testGenerateSecret() throws IOException {
        final PrintStream out = System.out;
        final ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
        try {
            Main.main(new String[] { Main.GENERATE_SECRET_OPTION });
        } finally {
            System.setOut(out);
        }

        final String line = captured.toString(StandardCharsets.UTF_8).trim();
        assertTrue(line.startsWith("Secret: "), line);
        assertDoesNotThrow(() -> new JwtLoginManager((user, password) -> user, line.substring("Secret: ".length()), true));
    }
}
