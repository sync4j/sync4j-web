// The form of a test plugin: a text field whose value is saved, and restored when the library is selected again
export function mount(container, { library, settings, save }) {
    container.innerHTML = '<label>Note <input id="pluginNote"></label> <span id="pluginSaved"></span>';
    const input = container.querySelector('#pluginNote');
    input.value = settings.note ?? '';
    input.addEventListener('input', () => save({ note: input.value, library }).then(() => {
        container.querySelector('#pluginSaved').textContent = 'saved';
    }));
    // Tells the test that the zone was cleaned up
    return () => {
        globalThis.pluginFormCleanups = (globalThis.pluginFormCleanups ?? 0) + 1;
    };
}
