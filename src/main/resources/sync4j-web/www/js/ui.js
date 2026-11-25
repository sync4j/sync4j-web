// The title and the logo of the page are given by the server (it does not need the user to be logged in: they are displayed with the login form)
(() => {
    const ui = fetch('/api/ui')
        .then(response => response.ok ? response.json() : null)
        .catch(error => {
            console.error('Failed to load the title and the logo of the page:', error);
            return null;
        });

    // Displays the logo of the application, if it has one, in the images of the class app-logo that are in root (the whole page by default)
    const applyLogo = async (root = document) => {
        const logo = (await ui)?.logo;
        if (logo) {
            root.querySelectorAll('img.app-logo').forEach(image => {
                // Hidden until it is loaded: a wrong path does not display a broken image
                image.onload = () => image.hidden = false;
                image.src = logo;
            });
        }
    };

    globalThis.appUi = { ui, applyLogo };
    document.addEventListener('DOMContentLoaded', () => applyLogo());
})();
