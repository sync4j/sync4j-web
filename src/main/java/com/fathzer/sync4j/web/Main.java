package com.fathzer.sync4j.web;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fathzer.sync4j.config.ProviderRegistry;
import com.fathzer.sync4j.web.config.ConfigLoader;
import com.fathzer.sync4j.web.config.SyncWebConfig;
import com.fathzer.sync4j.web.security.JwtLoginManager;

/**
 * The main class of an application that is made of sync4j-web and plugins: it reads the configuration and starts the server.
 * <br>Nothing else has to be written: the plugins and the providers are discovered (see {@link com.fathzer.sync4j.config.PluginDiscovery}), a plugin is activated
 * by its section of the configuration, and a plugin can provide the authenticator of the users, the title of the page (its translations) and
 * static files such as the icons (see {@link com.fathzer.sync4j.web.plugin.SyncPlugin}).
 * <p>
 * Settings (system properties, to be given <b>before</b> <code>-jar</code>, or the main class):
 * </p>
 * <ul>
 * <li><code>configPath</code>: the configuration file (<code>config.json</code> by default)</li>
 * <li><code>staticFiles</code>: a directory with files that replace the files of the web page</li>
 * <li><code>pluginsDirectory</code>: a directory whose jar files and sub folders are searched for plugins and providers, in addition to the classpath</li>
 * <li><code>logo</code>: the path of the logo of the page, among its files (see {@link SyncServer.Builder#logo(String)})</li>
 * <li><code>server.port</code>: the port of the server (8080 by default)</li>
 * </ul>
 * <p>
 * The statuses of the synchronizations are saved in <code>syncStatuses.json</code>, in the working directory.
 * <br>The <code>--generate-secret</code> argument prints a secret for the configuration (see {@link JwtLoginManager#buildSecret()}) and stops.
 * </p>
 */
public final class Main {
    private static final Logger log = LoggerFactory.getLogger(Main.class);

    /** The system property that contains the path of the configuration file. */
    public static final String CONFIG_PATH_PROPERTY = "configPath";
    /** The default path of the configuration file. */
    public static final String DEFAULT_CONFIG_PATH = "config.json";
    /** The system property that contains the directory of the static files that replace the files of the default web page. */
    public static final String STATIC_FILES_PROPERTY = "staticFiles";
    /** The system property that contains a directory whose jar files and sub folders are searched for plugins and providers (in addition to the classpath). */
    public static final String PLUGINS_DIRECTORY_PROPERTY = "pluginsDirectory";
    /** The name of the file where the statuses of the synchronizations are saved. */
    public static final String STATUS_FILE = "syncStatuses.json";
    /** The argument that prints a new secret. */
    public static final String GENERATE_SECRET_OPTION = "--generate-secret";
    /** The beginning of the message of the error that is reported when the secret is not valid. */
    private static final String INVALID_SECRET_MESSAGE = "The secret is not valid";

    private Main() {
        // Main class
    }

    /**
     * Starts the server.
     * @param args the arguments, {@value #GENERATE_SECRET_OPTION} to print a new secret instead of starting the server
     * @throws IOException if the configuration is invalid or a library is not available
     */
    // Deliberate choice: standard output is the interface of --generate-secret, and a secret must not go to the logs.
    @SuppressWarnings("java:S106")
    public static void main(String[] args) throws IOException {
        if (args.length > 0 && GENERATE_SECRET_OPTION.equals(args[0])) {
            System.out.println("Secret: " + JwtLoginManager.buildSecret());
            return;
        }

        final String configPath = System.getProperty(CONFIG_PATH_PROPERTY, DEFAULT_CONFIG_PATH);
        log.info("Loading config from {}", configPath);
        final String staticFiles = System.getProperty(STATIC_FILES_PROPERTY);
        final String pluginsDirectory = System.getProperty(PLUGINS_DIRECTORY_PROPERTY);
        final SyncServer server = create(Paths.get(configPath), Paths.get(STATUS_FILE), staticFiles == null ? null : Paths.get(staticFiles),
                pluginsDirectory == null ? null : Paths.get(pluginsDirectory));
        server.start();

        // Graceful shutdown
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
    }

    /**
     * Creates the server (it is not started).
     * @param configFile the configuration file
     * @param statusFile the file where the statuses of the synchronizations are saved
     * @param staticFiles a directory with files that replace the ones of the default web page (null if there is none)
     * @param pluginsDirectory a directory whose jar files and sub folders are searched for plugins and providers, in addition to the classpath (null if there is none)
     * @return the server
     * @throws IOException if the configuration is invalid or a library is not available
     */
    public static SyncServer create(Path configFile, Path statusFile, Path staticFiles, Path pluginsDirectory) throws IOException {
        final ProviderRegistry providers = ProviderRegistry.withDefaults(pluginsDirectory);
        final SyncWebConfig config = ConfigLoader.load(configFile, providers);
        try {
            return SyncServer.builder(config).statusFile(statusFile).staticFiles(staticFiles).pluginsDirectory(pluginsDirectory).build();
        } catch (IllegalArgumentException e) {
            if (e.getMessage() != null && e.getMessage().startsWith(INVALID_SECRET_MESSAGE)) {
                throw new IllegalArgumentException(e.getMessage() + ". Run the application with the " + GENERATE_SECRET_OPTION + " option to get a valid secret.", e);
            }
            throw e;
        }
    }
}
