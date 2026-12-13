package com.fathzer.sync4j.web.plugin;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import com.fathzer.sync4j.config.Library;
import com.fathzer.sync4j.web.security.Authenticator;
import com.fathzer.sync4j.web.sync.SyncListener;

/**
 * A plugin of a synchronization server.
 * <br>A plugin is notified of the synchronizations (see {@link SyncListener}), can register its own routes and can publish messages to the users.
 */
public interface SyncPlugin extends SyncListener, AutoCloseable {
    /**
     * Gets the id of the plugin.
     * @return the id, it is the key of the plugin configuration in the configuration file
     */
    String id();

    /**
     * Initializes the plugin.
     * <br>It is called once, before the server starts.
     * @param context the context
     * @throws IOException if the plugin can't be initialized (for instance, because its configuration is invalid). The server does not start.
     */
    default void init(PluginContext context) throws IOException {
        // Does nothing by default
    }

    /**
     * Checks that the plugin can do its job for a library.
     * <br>It is called when a user selects the library in the web page, and each time the user asks to check it again, so the result should not be cached for long.
     * It is called by the thread that handles the request: it should return quickly (use time limits when it calls another server).
     * @param library the library
     * @return the problems found, that are displayed to the user (an empty list if there is none, as by default)
     * @throws IOException if the check can't be done (for instance, because a server is not available). The message is displayed to the user as a problem.
     */
    default List<Message> check(Library library) throws IOException {
        return List.of();
    }

    /**
     * Gets a JavaScript module that fills a zone of the card of the library in the web page, to let the user give settings to the plugin (for instance a check box).
     * <br>It is the URL, relative to the root of the page, of a static file that the server serves (see {@link com.fathzer.sync4j.web.SyncServer.Builder#staticResources(String)}),
     * for instance <code>my-plugin/form.js</code>. The page loads it when the user selects a library and calls its <code>mount(container, {library, settings, save})</code>
     * function: <code>container</code> is the (empty) element of the zone, <code>library</code> the id of the library, <code>settings</code> what the plugin saved for this library
     * (an empty object if it saved nothing) and <code>save(data)</code> saves an object (it returns a promise).
     * <code>mount</code> can return a function, that is called when
     * the zone is removed (another library is selected). The module is code of the application, it can do anything the page can do.
     * <br>The saved settings are kept between the synchronizations (and the restarts of the server), and the plugin gets them with {@link PluginContext#settings(String)},
     * for instance in {@link #afterSync}.
     * <br>The settings are meant to be small: their JSON text is limited to 65536 characters (per plugin and library), a bigger one is not saved and the promise fails.
     * @return the URL of the module, null if the plugin has no form (as by default)
     */
    default String formModule() {
        return null;
    }

    /**
     * Gets the translations of the texts of the plugin (see {@link Message}).
     * <br>It is called when the page asks for its translations, with the language chosen for the user (for instance <code>fr</code>).
     * The keys are shared with the ones of the page and of the other plugins: start them with the id of the plugin.
     * The English translations are required: they complete the ones of the other languages (a key that is not translated in French is displayed in English).
     * {@link com.fathzer.sync4j.web.i18n.Translations#load} reads them from <code>.properties</code> files.
     * @param language the language, in lowercase (<code>fr</code>)
     * @return the translations by key (empty by default)
     */
    default Map<String, String> translations(String language) {
        return Map.of();
    }

    /**
     * Gets the authenticator that checks the credentials of the users, if this plugin provides one (for instance, a plugin that makes the users of a service the users of the page).
     * <br>It is called once, before {@link #init(PluginContext)}, when the server is built. It is used only if the builder of the server has no authenticator
     * (see {@link com.fathzer.sync4j.web.SyncServer.Builder#authenticator(Authenticator)}). It is an error if several plugins provide one.
     * @return an authenticator, null if the plugin does not provide one (as by default)
     */
    default Authenticator authenticator() {
        return null;
    }

    /**
     * Gets a folder of the resources of the plugin that contains static files that replace the files of the default web page (its icons, for instance, see
     * {@link com.fathzer.sync4j.web.SyncServer.Builder#staticResources(String)}).
     * <br>It is called once, when the server is built. The files of the application and of the administrator (see {@link com.fathzer.sync4j.web.SyncServer.Builder})
     * replace the ones of the plugins, and the plugins are searched in the order they are registered.
     * <br>The folder is searched with the class loader of the plugin: it can be in the jar of a plugin loaded from a plugins directory.
     * @return a folder of the resources of the plugin (for instance <code>/my-plugin/www</code>), null if the plugin has no file (as by default)
     */
    default String staticResources() {
        return null;
    }

    /**
     * Releases the resources of the plugin, it is called when the server stops.
     */
    @Override
    default void close() {
        // Does nothing by default
    }
}
