import { authenticatedFetch } from './http.js';

/**
 * The zone of the card of the library where the plugins display their form (see SyncPlugin.formModule in the server).
 * <br>A plugin gives a JavaScript module, whose mount(container, {library, settings, save}) function fills the zone of the plugin. The settings that the
 * plugin saved for the library are given back to it each time the library is selected, and the server gives them to the plugin at the end of a synchronization.
 * <br>The modules are code of the application: they are not sandboxed.
 */
export class PluginForms {
    /**
     * @param container the element that contains the zones of the plugins
     * @param ui a promise of the answer of /api/ui (it has the plugins that have a form), null if it is not available
     */
    constructor(container, ui) {
        this.container = container;
        this.ui = ui;
        this.cleanups = [];
        // Tells that a library is no longer the one that is displayed, when its forms are still loading
        this.version = 0;
    }

    // Displays the forms of the plugins for a library
    async show(libraryId) {
        this.clear();
        const version = this.version;
        const plugins = (await this.ui)?.pluginForms ?? [];
        for (const plugin of plugins) {
            if (version !== this.version) {
                return;
            }
            const zone = document.createElement('div');
            zone.className = 'plugin-form';
            zone.dataset.plugin = plugin.plugin;
            try {
                const [module, settings] = await Promise.all([import(new URL(plugin.module, document.baseURI).href), this.load(libraryId, plugin.plugin)]);
                if (version !== this.version) {
                    return;
                }
                this.container.appendChild(zone);
                const cleanup = await module.mount(zone, { library: libraryId, settings, save: data => this.save(libraryId, plugin.plugin, data) });
                if (typeof cleanup === 'function') {
                    this.cleanups.push(cleanup);
                }
            } catch (error) {
                // A form that does not work must not prevent the user from synchronizing
                console.error(`The form of the plugin ${plugin.plugin} can't be displayed:`, error);
                zone.remove();
            }
        }
    }

    // Removes the forms (for instance, another library is selected)
    clear() {
        this.version++;
        this.cleanups.splice(0).forEach(cleanup => {
            try {
                cleanup();
            } catch (error) {
                console.error('A form failed to clean up:', error);
            }
        });
        this.container.replaceChildren();
    }

    url(libraryId, pluginId) {
        return `/api/libraries/settings/${encodeURIComponent(libraryId)}/${encodeURIComponent(pluginId)}`;
    }

    async load(libraryId, pluginId) {
        const response = await authenticatedFetch(this.url(libraryId, pluginId));
        if (!response.ok) {
            throw new Error(`HTTP ${response.status}`);
        }
        return response.json();
    }

    async save(libraryId, pluginId, data) {
        const response = await authenticatedFetch(this.url(libraryId, pluginId), {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(data)
        });
        if (!response.ok) {
            const error = await response.json().catch(() => null);
            throw new Error(i18n.text(error?.error) || `HTTP ${response.status}`);
        }
    }
}
